package com.banking.webhook.service;

import com.banking.webhook.config.AppProperties;
import com.banking.webhook.domain.WebhookEventStatus;
import com.banking.webhook.entity.OutboxEvent;
import com.banking.webhook.entity.WebhookEvent;
import com.banking.webhook.repository.OutboxEventRepository;
import com.banking.webhook.repository.WebhookEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private WebhookEventRepository webhookEventRepository;

    @Mock
    private WebhookEventProducer webhookEventProducer;

    @Mock
    private AppProperties appProperties;

    @Mock
    private TransactionTemplate transactionTemplate;

    @InjectMocks
    private OutboxPublisher outboxPublisher;

    private WebhookEvent webhookEvent;
    private OutboxEvent outboxEvent;

    @BeforeEach
    void setUp() {
        webhookEvent = WebhookEvent.builder()
                .id(UUID.randomUUID())
                .source("MOCK_EXTERNAL_BANK")
                .eventType("TRANSFER_FAILURE")
                .rawPayload("{}")
                .status(WebhookEventStatus.RECEIVED)
                .retryCount(0)
                .build();

        outboxEvent = OutboxEvent.builder()
                .id(UUID.randomUUID())
                .webhookEvent(webhookEvent)
                .kafkaTopic("webhook.incoming")
                .payload("{\"eventType\":\"TRANSFER_FAILURE\"}")
                .published(false)
                .build();

        AppProperties.OutboxProperties outboxProperties = new AppProperties.OutboxProperties();
        outboxProperties.setBatchSize(100);
        outboxProperties.setMaxRetryCount(10);
        when(appProperties.getOutbox()).thenReturn(outboxProperties);
        when(outboxEventRepository.findByPublishedFalseOrderByCreatedAtAsc(any()))
                .thenReturn(List.of(outboxEvent));

        // Mock TransactionTemplate to execute callback immediately
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            org.springframework.transaction.support.TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });
    }

    @Test
    void publishPending_marksPublishedOnSuccess() {
        outboxPublisher.publishPending();

        assertThat(outboxEvent.getPublished()).isTrue();
        assertThat(webhookEvent.getStatus()).isEqualTo(WebhookEventStatus.PUBLISHED);
        verify(outboxEventRepository).save(outboxEvent);
        verify(webhookEventRepository).save(webhookEvent);
    }

    @Test
    void publishPending_incrementsRetryOnFailure() throws Exception {
        doThrow(new RuntimeException("kafka down"))
                .when(webhookEventProducer)
                .sendSync("webhook.incoming", outboxEvent.getPayload());

        outboxPublisher.publishPending();

        assertThat(webhookEvent.getRetryCount()).isEqualTo(1);
        assertThat(webhookEvent.getStatus()).isEqualTo(WebhookEventStatus.RECEIVED);
        verify(webhookEventRepository).save(webhookEvent);
    }
}

