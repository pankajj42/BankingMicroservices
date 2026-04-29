package com.banking.ledger.service;

import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.entity.TransactionEvent;
import com.banking.ledger.exception.IllegalStateTransitionException;
import com.banking.ledger.repository.TransactionEventRepository;
import com.banking.ledger.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class TransactionStateMachine {

    static final Map<TransactionStatus, Set<TransactionStatus>> ALLOWED_TRANSITIONS = Map.of(
            TransactionStatus.PENDING, Set.of(TransactionStatus.PROCESSING, TransactionStatus.FAILED),
            TransactionStatus.PROCESSING, Set.of(TransactionStatus.COMPLETED, TransactionStatus.PROCESSING_EXTERNAL, TransactionStatus.FAILED),
            TransactionStatus.PROCESSING_EXTERNAL, Set.of(TransactionStatus.COMPLETED, TransactionStatus.FAILED, TransactionStatus.EXPIRED)
    );

    private final TransactionRepository transactionRepository;
    private final TransactionEventRepository transactionEventRepository;

    public Transaction transition(Transaction transaction, TransactionStatus newStatus, Map<String, Object> payload) {
        TransactionStatus oldStatus = transaction.getStatus();
        Set<TransactionStatus> allowed = ALLOWED_TRANSITIONS.getOrDefault(oldStatus, Set.of());
        if (!allowed.contains(newStatus)) {
            throw new IllegalStateTransitionException(
                    "Invalid transaction status transition: " + oldStatus + " -> " + newStatus);
        }

        transaction.setStatus(newStatus);
        Transaction saved = transactionRepository.save(transaction);

        transactionEventRepository.save(TransactionEvent.builder()
                .transaction(saved)
                .eventType(EventType.STATUS_CHANGED)
                .fromStatus(oldStatus)
                .toStatus(newStatus)
                .payload(payload)
                .build());

        return saved;
    }

    public void appendEvent(Transaction transaction, EventType eventType, Map<String, Object> payload) {
        transactionEventRepository.save(TransactionEvent.builder()
                .transaction(transaction)
                .eventType(eventType)
                .fromStatus(null)
                .toStatus(null)
                .payload(payload)
                .build());
    }
}

