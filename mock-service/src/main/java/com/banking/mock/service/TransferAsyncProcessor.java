package com.banking.mock.service;

import com.banking.common.exception.ResourceNotFoundException;
import com.banking.mock.config.AppProperties;
import com.banking.mock.entity.MockSessionStatus;
import com.banking.mock.entity.TransferSession;
import com.banking.mock.repository.TransferSessionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

@Component
public class TransferAsyncProcessor {

    private static final Logger log = LoggerFactory.getLogger(TransferAsyncProcessor.class);

    private final TransferSessionRepository transferSessionRepository;
    private final WebhookNotificationService webhookNotificationService;
    private final AppProperties appProperties;

    public TransferAsyncProcessor(TransferSessionRepository transferSessionRepository,
                                  WebhookNotificationService webhookNotificationService,
                                  AppProperties appProperties) {
        this.transferSessionRepository = transferSessionRepository;
        this.webhookNotificationService = webhookNotificationService;
        this.appProperties = appProperties;
    }

    @Async
    public void processTransferAsync(UUID sessionId) {
        // Do NOT hold a DB transaction for the entire simulated delay + callback.
        // Load the session (read-only) first, then perform the delay and send callback, and finally persist the outcome.
        TransferSession session = transferSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer session not found: " + sessionId));

        waitBeforeCallback();
        MockSessionStatus outcome = resolveOutcome(session);

        // Persist outcome in a short operation (repository.save will create its own transaction if needed).
        session.setStatus(outcome);
        transferSessionRepository.save(session);

        // Send webhook callback (network IO) outside of any DB transaction.
        webhookNotificationService.sendTransferCallback(session);
        log.info("Transfer session completed referenceId={} status={}", session.getId(), session.getStatus());
    }

    private void waitBeforeCallback() {
        long minDelay = appProperties.getTransfer().getMinDelayMs();
        long maxDelay = appProperties.getTransfer().getMaxDelayMs();
        if (maxDelay < minDelay) {
            long swap = minDelay;
            minDelay = maxDelay;
            maxDelay = swap;
        }

        long delay = minDelay;
        if (maxDelay > minDelay) {
            delay = ThreadLocalRandom.current().nextLong(minDelay, maxDelay + 1);
        }

        try {
            Thread.sleep(delay);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Transfer simulation interrupted", ex);
        }
    }

    private MockSessionStatus resolveOutcome(TransferSession session) {
        return ThreadLocalRandom.current().nextDouble() <= appProperties.getTransfer().getSuccessProbability()
                ? MockSessionStatus.SUCCESS
                : MockSessionStatus.FAILED;
    }
}

