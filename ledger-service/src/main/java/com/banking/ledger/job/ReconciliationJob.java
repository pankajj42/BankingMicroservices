package com.banking.ledger.job;

import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Component
@RequiredArgsConstructor
public class ReconciliationJob {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationJob.class);

    private final TransactionRepository transactionRepository;

    // Schedules task to run every day at 2:00 AM
    @Scheduled(cron = "0 0 2 * * *")
    public void reportStalePendingTransactions() {
        Instant cutoff = Instant.now().minus(2, ChronoUnit.HOURS);
        List<Transaction> stale = transactionRepository.findByStatusAndCreatedAtBefore(TransactionStatus.PENDING, cutoff);

        for (Transaction transaction : stale) {
            log.warn("Stale pending transaction detected id={} createdAt={} type={} amount={}",
                    transaction.getId(), transaction.getCreatedAt(), transaction.getType(), transaction.getAmount());
        }
    }
}

