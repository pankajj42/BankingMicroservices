package com.banking.webhook.service;

import com.banking.webhook.config.AppProperties;
import com.banking.webhook.domain.WebhookEventStatus;
import com.banking.webhook.entity.OutboxEvent;
import com.banking.webhook.entity.WebhookEvent;
import com.banking.webhook.repository.OutboxEventRepository;
import com.banking.webhook.repository.WebhookEventRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.List;

@Component
@RequiredArgsConstructor
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outboxEventRepository;
    private final WebhookEventRepository webhookEventRepository;
    private final WebhookEventProducer webhookEventProducer;
    private final AppProperties appProperties;
    private final TransactionTemplate transactionTemplate;

    // Scheduled poller — note: avoid long DB transactions that include network calls.
    @Scheduled(fixedDelayString = "${app.outbox.fixed-delay-ms:5000}")
    public void publishPending() {
        List<OutboxEvent> pending = outboxEventRepository.findByPublishedFalseOrderByCreatedAtAsc(
                PageRequest.of(0, appProperties.getOutbox().getBatchSize()));

        for (OutboxEvent outboxEvent : pending) {
            WebhookEvent webhookEvent = outboxEvent.getWebhookEvent();
            int attempt = webhookEvent.getRetryCount() + 1;
            try {
                // Perform synchronous send and wait for broker ACK before updating DB state.
                webhookEventProducer.sendSync(outboxEvent.getKafkaTopic(), outboxEvent.getPayload());

                // Persist published=true inside a short local transaction to avoid race where DB says published but broker didn't ack.
                transactionTemplate.execute(status -> {
                    outboxEvent.setPublished(true);
                    outboxEvent.setPublishedAt(Instant.now());
                    webhookEvent.setStatus(WebhookEventStatus.PUBLISHED);
                    outboxEventRepository.save(outboxEvent);
                    webhookEventRepository.save(webhookEvent);
                    return null;
                });

                log.info("Outbox publish success webhookEventId={} attempt={} kafkaTopic={}",
                        webhookEvent.getId(), attempt, outboxEvent.getKafkaTopic());
            } catch (Exception ex) {
                // Record retry in DB (short transaction)
                transactionTemplate.execute(status -> {
                    webhookEvent.setRetryCount(attempt);
                    if (attempt >= appProperties.getOutbox().getMaxRetryCount()) {
                        webhookEvent.setStatus(WebhookEventStatus.FAILED);
                    }
                    webhookEventRepository.save(webhookEvent);
                    return null;
                });
                log.warn("Outbox publish failed webhookEventId={} attempt={} kafkaTopic={} error={}",
                        webhookEvent.getId(), attempt, outboxEvent.getKafkaTopic(), ex.getMessage());
            }
        }
    }
}
