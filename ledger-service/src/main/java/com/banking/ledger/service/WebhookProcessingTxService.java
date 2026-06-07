package com.banking.ledger.service;

import com.banking.ledger.client.dto.AccountDto;
import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.dto.webhook.TransferCallbackPayload;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

/**
 * Transactional boundary helper for webhook processing.
 *
 * Methods here are intentionally public + @Transactional so transactional proxies apply.
 */
@Service
@RequiredArgsConstructor
public class WebhookProcessingTxService {

    private final TransactionRepository transactionRepository;
    private final TransactionStateMachine transactionStateMachine;
    private final TransactionNotificationProducer transactionNotificationProducer;
    private final CallbackService callbackService;

    @Transactional(readOnly = true)
    public Transaction loadAndValidateTransaction(String reference, TransactionType type) {
        return transactionRepository
                .findByPartnerReferenceIdAndType(reference, type)
                .orElseThrow(() -> new IllegalStateException("Transaction not found for reference=" + reference));
    }

    @Transactional
    public Transaction transitionToProcessing(Transaction transaction, String eventName) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("event", eventName));
        return transaction;
    }

    @Transactional
    public void completeTransaction(Transaction transaction, String referenceId) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                Map.of("event", "webhook_success", "referenceId", referenceId));
        transactionStateMachine.appendEvent(transaction, EventType.WEBHOOK_PROCESSED,
                Map.of("referenceId", referenceId));
        dispatchPostTerminal(transaction);
    }

    @Transactional
    public void failTransaction(Transaction transaction, String eventName, String referenceId) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                Map.of("event", eventName, "referenceId", referenceId));
        dispatchPostTerminal(transaction);
    }

    @Transactional
    public void appendHoldReleasedEvent(Transaction transaction, String referenceId) {
        transactionStateMachine.appendEvent(transaction, EventType.HOLD_RELEASED,
                Map.of("event", "TRANSFER_FAILURE", "referenceId", referenceId));
    }

    @Transactional
    public Transaction createOrGetIncomingTransaction(String idempotencyKey, AccountDto account,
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
}

