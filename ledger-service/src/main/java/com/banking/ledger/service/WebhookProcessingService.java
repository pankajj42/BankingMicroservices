package com.banking.ledger.service;

import com.banking.common.event.WebhookReceivedEvent;
import com.banking.common.exception.BusinessException;
import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.client.dto.AccountDto;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.dto.webhook.DepositCallbackPayload;
import com.banking.ledger.dto.webhook.TransferCallbackPayload;
import com.banking.ledger.entity.Transaction;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WebhookProcessingService {

    private final ObjectMapper objectMapper;
    private final AccountServiceClient accountServiceClient;
    private final WebhookProcessingTxService txService;
    private final AppProperties appProperties;

    /**
     * Separated transaction boundaries from HTTP calls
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
        Transaction transaction = txService.loadAndValidateTransaction(
                payload.sessionId().toString(), TransactionType.DEPOSIT);
        if (transaction == null) return;

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Transition to PROCESSING (separate TX, exits immediately after)
        transaction = txService.transitionToProcessing(transaction, "DEPOSIT_SUCCESS");

        // ✅ Step 2: Make HTTP call OUTSIDE transaction
        accountServiceClient.credit(transaction.getAccountId(), payload.amount(),
                appProperties.getInternalSecret());

        // ✅ Step 3: Update transaction with result (new TX)
        txService.completeTransaction(transaction, payload.sessionId().toString());
    }

    private void processDepositFailure(WebhookReceivedEvent event) {
        DepositCallbackPayload payload = fromJson(event.getRawPayload(), DepositCallbackPayload.class);

        // ✅ Step 1: Load transaction (short TX)
        Transaction transaction = txService.loadAndValidateTransaction(
                payload.sessionId().toString(), TransactionType.DEPOSIT);
        if (transaction == null) return;

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Step 2: Mark failed (new TX)
        txService.failTransaction(transaction, "DEPOSIT_FAILURE", payload.sessionId().toString());
    }

    private void processTransferSuccess(WebhookReceivedEvent event) {
        TransferCallbackPayload payload = fromJson(event.getRawPayload(), TransferCallbackPayload.class);

        // ✅ Step 1: Load transaction
        Transaction transaction = txService.loadAndValidateTransaction(
                payload.referenceId(), TransactionType.TRANSFER_EXTERNAL_OUT);
        if (transaction == null) return;

        if (isTerminal(transaction)) {
            return;
        }


        // ✅ Step 2: Finance the hold (HTTP outside TX)
        accountServiceClient.finalizeHold(transaction.getAccountId(), transaction.getAmount(),
                appProperties.getInternalSecret());

        // ✅ Step 3: Update transaction
        txService.completeTransaction(transaction, payload.referenceId());
    }

    private void processTransferFailure(WebhookReceivedEvent event) {
        TransferCallbackPayload payload = fromJson(event.getRawPayload(), TransferCallbackPayload.class);

        // ✅ Step 1: Load transaction
        Transaction transaction = txService.loadAndValidateTransaction(
                payload.referenceId(), TransactionType.TRANSFER_EXTERNAL_OUT);
        if (transaction == null) return;

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Step 2: Release the hold - SAGA COMPENSATION (HTTP outside TX)
        accountServiceClient.releaseHold(transaction.getAccountId(), transaction.getAmount(),
                appProperties.getInternalSecret());

        // Record compensation side-effect before terminal status transition.
        txService.appendHoldReleasedEvent(transaction, payload.referenceId());

        // ✅ Step 3: Mark failed
        txService.failTransaction(transaction, "TRANSFER_FAILURE", payload.referenceId());
    }

    private void processIncomingTransfer(WebhookReceivedEvent event) {
        TransferCallbackPayload payload = fromJson(event.getRawPayload(), TransferCallbackPayload.class);

        // ✅ Step 1: Load account — be defensive when parsing incoming `toAccountRef`.
        UUID userId;
        try {
            userId = UUID.fromString(payload.toAccountRef());
        } catch (IllegalArgumentException ex) {
            // Avoid throwing raw IllegalArgumentException: provide clearer BusinessException so logs and callers understand cause.
            throw new BusinessException("Invalid incoming transfer destination account reference: expected UUID user id, got='"
                    + payload.toAccountRef() + "'");
        }

        AccountDto account = accountServiceClient.getAccountByUserId(userId,
                appProperties.getInternalSecret());

        // ✅ Step 2: Create or retrieve transaction (idempotency key)
        String idempotencyKey = "incoming-transfer:" + payload.referenceId();
        Transaction transaction = txService.createOrGetIncomingTransaction(idempotencyKey, account, userId, payload);

        if (isTerminal(transaction)) {
            return;
        }

        // ✅ Step 3: Transition to processing
        transaction = txService.transitionToProcessing(transaction, "INCOMING_TRANSFER");

        // ✅ Step 4: Credit account (HTTP outside TX)
        accountServiceClient.credit(account.id(), payload.amount(),
                appProperties.getInternalSecret());

        // ✅ Step 5: Complete transaction
        txService.completeTransaction(transaction, payload.referenceId());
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

