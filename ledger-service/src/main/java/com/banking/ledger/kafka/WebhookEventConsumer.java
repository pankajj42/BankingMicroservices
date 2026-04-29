package com.banking.ledger.kafka;

import com.banking.common.event.WebhookReceivedEvent;
import com.banking.ledger.service.WebhookProcessingService;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class WebhookEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(WebhookEventConsumer.class);

    private final ObjectMapper objectMapper;
    private final WebhookProcessingService webhookProcessingService;

    @KafkaListener(topics = "webhook.incoming", groupId = "ledger-service",
            containerFactory = "webhookKafkaListenerContainerFactory")
    public void consume(ConsumerRecord<String, String> record, Acknowledgment acknowledgment) {
        try {
            WebhookReceivedEvent event = objectMapper.readValue(record.value(), WebhookReceivedEvent.class);
            webhookProcessingService.process(event);
            // ✅ ACK ONLY after successful processing + DB commit
            acknowledgment.acknowledge();
            log.info("Webhook event processed successfully eventId={} offset={}", event.getWebhookEventId(), record.offset());
        } catch (Exception ex) {
            // ❌ Do NOT acknowledge on failure - allow redelivery or DLT routing
            log.error("Failed to process webhook event offset={} partition={} error={}",
                    record.offset(), record.partition(), ex.getMessage(), ex);
            // Rethrow for error handler (will route to DLT or retry)
            throw new IllegalStateException("Webhook processing failed: " + ex.getMessage(), ex);
        }
    }
}

