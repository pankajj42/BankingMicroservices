package com.banking.ledger.service;

import com.banking.common.event.WebhookReceivedEvent;
import com.banking.common.exception.BusinessException;
import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.client.dto.AccountDto;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.dto.request.CreateTransactionRequest;
import com.banking.ledger.dto.webhook.DepositCallbackPayload;
import com.banking.ledger.dto.webhook.TransferCallbackPayload;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WebhookProcessingService {

    private final ObjectMapper objectMapper;
    private final TransactionRepository transactionRepository;
    private final AccountServiceClient accountServiceClient;
    private final TransactionStateMachine transactionStateMachine;
    private final TransactionNotificationProducer transactionNotificationProducer;
    private final CallbackService callbackService;
    private final AppProperties appProperties;

    /**
     * ✅ FIXED: Separated transaction boundaries from HTTP calls
     *
     * Original pattern (ANTI-PATTERN):
     *   @Transactional
     *   public void process() {
     *       accountServiceClient.debit(...);  // <= HTTP call holding DB connection!
     *   }
     *
     * New pattern (CORRECT):
     *   1. Load transaction in TX, exit TX
     *   2. Make HTTP call (no DB connection held)
     *   3. Update transaction in separate TX
     */
    public void process(WebhookReceivedEvent event) {
        switch (event.getEventType()) {
            case "DEPOSIT_SUCCESS" -> processDepositSuccess(event);
            case "DEPOSIT_FAILURE" -> processDepositFailure(event);
            case "TRANSFER_SUCCESS" -> processTransferSuccess(event);
            case "TRANSFER_FAILURE" -> processTransferFailure(event);
            case "INCOMING_TRANSFER" -> processIncomingTransfer(event);
            default -> {
                // Unknown event type: ignore for forward compatibility.
            }
        }
    }

    private void processDepositSuccess(WebhookReceivedEvent event) {
        DepositCallbackPayload payload = fromJson(event.getRawPayload(), DepositCallbackPayload.class);

        // ✅ Step 1: Load transaction (short TX, read-only)
        Transaction transaction = loadAndValidateTransaction(
                payload.sessionId().toString(), TransactionType.DEPOSIT);
        if (transaction == null) return;

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Transition to PROCESSING (separate TX, exits immediately after)
        transaction = transitionToProcssing(transaction, "DEPOSIT_SUCCESS");

        // ✅ Step 2: Make HTTP call OUTSIDE transaction
        accountServiceClient.credit(transaction.getAccountId(), payload.amount(),
                appProperties.getInternalSecret());

        // ✅ Step 3: Update transaction with result (new TX)
        completeTransaction(transaction, payload.sessionId().toString());
    }

    private void processDepositFailure(WebhookReceivedEvent event) {
        DepositCallbackPayload payload = fromJson(event.getRawPayload(), DepositCallbackPayload.class);

        // ✅ Step 1: Load transaction (short TX)
        Transaction transaction = loadAndValidateTransaction(
                payload.sessionId().toString(), TransactionType.DEPOSIT);
        if (transaction == null) return;

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Step 2: Mark failed (new TX)
        failTransaction(transaction, "DEPOSIT_FAILURE", payload.sessionId().toString());
    }

    private void processTransferSuccess(WebhookReceivedEvent event) {
        TransferCallbackPayload payload = fromJson(event.getRawPayload(), TransferCallbackPayload.class);

        // ✅ Step 1: Load transaction
        Transaction transaction = loadAndValidateTransaction(
                payload.referenceId(), TransactionType.TRANSFER_EXTERNAL_OUT);
        if (transaction == null) return;

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Transition to processing
        transaction = transitionToProcssing(transaction, "TRANSFER_SUCCESS");

        // ✅ Step 2: Finance the hold (HTTP outside TX)
        accountServiceClient.finalizeHold(transaction.getAccountId(), transaction.getAmount(),
                appProperties.getInternalSecret());

        // ✅ Step 3: Update transaction
        completeTransaction(transaction, payload.referenceId());
    }

    private void processTransferFailure(WebhookReceivedEvent event) {
        TransferCallbackPayload payload = fromJson(event.getRawPayload(), TransferCallbackPayload.class);

        // ✅ Step 1: Load transaction
        Transaction transaction = loadAndValidateTransaction(
                payload.referenceId(), TransactionType.TRANSFER_EXTERNAL_OUT);
        if (transaction == null) return;

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Step 2: Release the hold - SAGA COMPENSATION (HTTP outside TX)
        accountServiceClient.releaseHold(transaction.getAccountId(), transaction.getAmount(),
                appProperties.getInternalSecret());

        // ✅ Step 3: Mark failed
        failTransaction(transaction, "TRANSFER_FAILURE", payload.referenceId());
    }

    private void processIncomingTransfer(WebhookReceivedEvent event) {
        TransferCallbackPayload payload = fromJson(event.getRawPayload(), TransferCallbackPayload.class);

        // ✅ Step 1: Load account
        UUID userId = UUID.fromString(payload.toAccountRef());
        AccountDto account = accountServiceClient.getAccountByUserId(userId,
                appProperties.getInternalSecret());

        // ✅ Step 2: Create or retrieve transaction (idempotency key)
        String idempotencyKey = "incoming-transfer:" + payload.referenceId();
        Transaction transaction = createOrGetIncomingTransaction(idempotencyKey, account, userId, payload);

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Step 3: Transition to processing
        transaction = transitionToProcssing(transaction, "INCOMING_TRANSFER");

        // ✅ Step 4: Credit account (HTTP outside TX)
        accountServiceClient.credit(account.id(), payload.amount(),
                appProperties.getInternalSecret());

        // ✅ Step 5: Complete transaction
        completeTransaction(transaction, payload.referenceId());
    }

    // ✅ Short-lived read transaction
    @Transactional(readOnly = true)
    private Transaction loadAndValidateTransaction(String reference, TransactionType type) {
        return transactionRepository
                .findByPartnerReferenceIdAndType(reference, type)
                .orElseThrow(() -> new BusinessException("Transaction not found for reference=" + reference));
    }

    // ✅ Separate TX for status transition
    @Transactional
    private Transaction transitionToProcssing(Transaction transaction, String eventName) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("event", eventName));
        return transaction;
    }

    // ✅ Separate TX for completion with logging
    @Transactional
    private void completeTransaction(Transaction transaction, String referenceId) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                Map.of("event", "webhook_success", "referenceId", referenceId));
        transactionStateMachine.appendEvent(transaction, EventType.WEBHOOK_PROCESSED,
                Map.of("referenceId", referenceId));
        dispatchPostTerminal(transaction);
    }

    // ✅ Separate TX for failure
    @Transactional
    private void failTransaction(Transaction transaction, String eventName, String referenceId) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                Map.of("event", eventName, "referenceId", referenceId));
        dispatchPostTerminal(transaction);
    }

    // ✅ Create or retrieve with proper idempotency
    @Transactional
    private Transaction createOrGetIncomingTransaction(String idempotencyKey, AccountDto account,
                                                       UUID userId, TransferCallbackPayload payload) {
        Transaction transaction;
        try {
            transaction = transactionRepository.save(Transaction.builder()
                    .idempotencyKey(idempotencyKey)
                    .accountId(account.id())
                    .userId(userId)
                    .type(TransactionType.TRANSFER_EXTERNAL_IN)
                    .status(TransactionStatus.PENDING)
                    .amount(payload.amount())
                    .currency(payload.currency())
                    .description("Incoming external transfer")
                    .partnerReferenceId(payload.referenceId())
                    .build());
            transactionStateMachine.appendEvent(transaction, EventType.CREATED,
                    Map.of("event", "INCOMING_TRANSFER", "referenceId", payload.referenceId()));
        } catch (DataIntegrityViolationException ex) {
            transaction = transactionRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("Incoming transfer idempotency conflict", ex));
        }
        return transaction;
    }

    private void dispatchPostTerminal(Transaction transaction) {
        String email = transaction.getMetadata() == null ? null :
                (String) transaction.getMetadata().get("userEmail");
        transactionNotificationProducer.publish(transaction, email);
        callbackService.notifyPartner(transaction);
    }

    private boolean isTerminal(Transaction transaction) {
        return transaction.getStatus() == TransactionStatus.COMPLETED
                || transaction.getStatus() == TransactionStatus.FAILED
                || transaction.getStatus() == TransactionStatus.EXPIRED;
    }

    private <T> T fromJson(String rawPayload, Class<T> type) {
        try {
            return objectMapper.readValue(rawPayload, type);
        } catch (Exception ex) {
            throw new BusinessException("Unable to parse webhook payload: " + ex.getMessage());
        }
    }
}

