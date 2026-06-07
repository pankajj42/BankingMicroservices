package com.banking.ledger.kafka;

import com.banking.common.event.WebhookReceivedEvent;
import com.banking.ledger.service.WebhookProcessingService;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.kafka.support.Acknowledgment;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class WebhookEventConsumerTest {

    @Mock
    private WebhookProcessingService webhookProcessingService;

    @Mock
    private Acknowledgment acknowledgment;

    @InjectMocks
    private WebhookEventConsumer consumer;

    @Test
    void consume_acknowledgesOnSuccess_andDelegatesToProcessingService() {
        WebhookReceivedEvent event = WebhookReceivedEvent.builder()
                .webhookEventId("we-1")
                .rawPayload("{}")
                .build();

        ConsumerRecord<String, WebhookReceivedEvent> record = new ConsumerRecord<>(
                "webhook.incoming", 0, 1L, "key", event
        );

        consumer.consume(record, acknowledgment);

        verify(webhookProcessingService).process(event);
        verify(acknowledgment).acknowledge();
    }
}