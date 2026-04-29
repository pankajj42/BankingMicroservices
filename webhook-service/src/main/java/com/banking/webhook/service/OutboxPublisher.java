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
import org.springframework.transaction.annotation.Transactional;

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

    @Scheduled(fixedDelayString = "${app.outbox.fixed-delay-ms:5000}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> pending = outboxEventRepository.findByPublishedFalseOrderByCreatedAtAsc(
                PageRequest.of(0, appProperties.getOutbox().getBatchSize()));

        for (OutboxEvent outboxEvent : pending) {
            WebhookEvent webhookEvent = outboxEvent.getWebhookEvent();
            int attempt = webhookEvent.getRetryCount() + 1;
            try {
                webhookEventProducer.send(outboxEvent.getKafkaTopic(), outboxEvent.getPayload());
                outboxEvent.setPublished(true);
                outboxEvent.setPublishedAt(Instant.now());
                webhookEvent.setStatus(WebhookEventStatus.PUBLISHED);
                outboxEventRepository.save(outboxEvent);
                webhookEventRepository.save(webhookEvent);
                log.info("Outbox publish success webhookEventId={} attempt={} kafkaTopic={}",
                        webhookEvent.getId(), attempt, outboxEvent.getKafkaTopic());
            } catch (Exception ex) {
                webhookEvent.setRetryCount(attempt);
                if (attempt >= appProperties.getOutbox().getMaxRetryCount()) {
                    webhookEvent.setStatus(WebhookEventStatus.FAILED);
                }
                webhookEventRepository.save(webhookEvent);
                log.warn("Outbox publish failed webhookEventId={} attempt={} kafkaTopic={} error={}",
                        webhookEvent.getId(), attempt, outboxEvent.getKafkaTopic(), ex.getMessage());
            }
        }
    }
}
