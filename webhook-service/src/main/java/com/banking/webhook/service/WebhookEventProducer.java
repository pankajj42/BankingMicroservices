package com.banking.webhook.service;

import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;

@Service
@RequiredArgsConstructor
public class WebhookEventProducer {

    private final KafkaTemplate<String, String> kafkaTemplate;

    /**
     * Fire-and-forget send (keeps existing behaviour if caller prefers async).
     */
    public void send(String topic, String payload) {
        kafkaTemplate.send(topic, payload);
    }

    /**
     * Synchronous send which waits for broker ACK (or throws on failure/timeout).
     * Caller should use this when marking outbox records as published to avoid
     * marking DB state before Kafka confirms receipt.
     */
    public void sendSync(String topic, String payload) throws Exception {
        // Wait up to 10 seconds for broker acknowledgement. Timeout value chosen conservative for local/dev and small batch sizes.
        kafkaTemplate.send(topic, payload).get(10, TimeUnit.SECONDS);
    }
}

