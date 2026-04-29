package com.banking.webhook.service;

import com.banking.common.event.WebhookReceivedEvent;
import com.banking.webhook.domain.WebhookEventStatus;
import com.banking.webhook.entity.OutboxEvent;
import com.banking.webhook.entity.WebhookEvent;
import com.banking.webhook.repository.OutboxEventRepository;
import com.banking.webhook.repository.WebhookEventRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class WebhookIngestionService {

    private static final String KAFKA_TOPIC = "webhook.incoming";

    private final WebhookEventRepository webhookEventRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public void ingest(String source, String rawPayload, String signature) {
        String eventType = extractEventType(rawPayload);

        WebhookEvent webhookEvent = webhookEventRepository.save(WebhookEvent.builder()
                .source(source)
                .eventType(eventType)
                .rawPayload(rawPayload)
                .hmacSignature(signature)
                .status(WebhookEventStatus.RECEIVED)
                .retryCount(0)
                .build());

        String kafkaPayload = toJson(WebhookReceivedEvent.builder()
                .webhookEventId(webhookEvent.getId().toString())
                .source(source)
                .eventType(eventType)
                .rawPayload(rawPayload)
                .build());

        outboxEventRepository.save(OutboxEvent.builder()
                .webhookEvent(webhookEvent)
                .kafkaTopic(KAFKA_TOPIC)
                .payload(kafkaPayload)
                .published(false)
                .build());
    }

    private String extractEventType(String rawPayload) {
        try {
            JsonNode node = objectMapper.readTree(rawPayload);
            JsonNode eventTypeNode = node.get("eventType");
            return eventTypeNode == null || eventTypeNode.asText().isBlank()
                    ? "UNKNOWN"
                    : eventTypeNode.asText().trim();
        } catch (Exception ex) {
            return "UNKNOWN";
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to serialize webhook event", ex);
        }
    }
}

