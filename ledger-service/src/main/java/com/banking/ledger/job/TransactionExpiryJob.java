package com.banking.ledger.job;

import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import com.banking.ledger.service.TransactionNotificationProducer;
import com.banking.ledger.service.TransactionStateMachine;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class TransactionExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(TransactionExpiryJob.class);

    private final TransactionRepository transactionRepository;
    private final AccountServiceClient accountServiceClient;
    private final TransactionStateMachine transactionStateMachine;
    private final TransactionNotificationProducer transactionNotificationProducer;
    private final AppProperties appProperties;
    private final TransactionTemplate transactionTemplate;

    // Scheduled to run every 5 minutes
    @Scheduled(fixedDelay = 300_000)
    public void expireOldProcessingExternalTransactions() {
        Instant cutoff = Instant.now().minus(24, ChronoUnit.HOURS);
        List<Transaction> stale = transactionRepository.findByStatusAndCreatedAtBefore(TransactionStatus.PROCESSING_EXTERNAL, cutoff);

        for (Transaction transaction : stale) {
            try {
                // Call external releaseHold outside of any DB transaction to avoid long-held DB locks
                accountServiceClient.releaseHold(transaction.getAccountId(), transaction.getAmount(), appProperties.getInternalSecret());

                // After external call succeeds, perform DB state transitions inside a short transaction
                transactionTemplate.execute(status -> {
                    transactionStateMachine.appendEvent(transaction, EventType.HOLD_RELEASED,
                            Map.of("reason", "Expired transaction compensation"));
                    Transaction updated = transactionStateMachine.transition(transaction, TransactionStatus.EXPIRED,
                            Map.of("cutoff", cutoff.toString()));
                    transactionNotificationProducer.publish(updated, null);
                    return null;
                });
            } catch (Exception ex) {
                log.error("Failed to expire transaction id={} error={}", transaction.getId(), ex.getMessage());
            }
        }
    }
}

