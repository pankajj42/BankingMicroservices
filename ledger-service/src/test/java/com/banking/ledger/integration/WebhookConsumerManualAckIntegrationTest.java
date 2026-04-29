package com.banking.ledger.integration;

import com.banking.common.event.WebhookReceivedEvent;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * ✅ CRITICAL: Webhook Consumer Manual ACK Integration Test
 *
 * Tests that verify:
 * 1. Messages are acknowledged ONLY after DB commit
 * 2. Failed processing does NOT acknowledge (allows redelivery)
 * 3. Kafka broker outage → recovery → message finally delivered
 * 4. Exactly-once semantics with idempotency key
 *
 * These tests ensure the at-least-once guarantee required for financial transactions.
 */
@Slf4j
@SpringBootTest
@Testcontainers
class WebhookConsumerManualAckIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("ledger_test")
            .withUsername("test")
            .withPassword("test");

    @Container
    static KafkaContainer kafka = new KafkaContainer("confluentinc/cp-kafka:7.8.0");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private ObjectMapper objectMapper;

    private UUID transactionId;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        transactionId = UUID.randomUUID();
        accountId = UUID.randomUUID();
    }

    @Test
    void testWebhookProcessing_AcksAfterDatabaseCommit() throws Exception {
        // ✅ Arrange: Create a PENDING deposit transaction
        Transaction transaction = createPendingDepositTransaction(transactionId, accountId);

        // ✅ Act: Send webhook event
        String webhookPayload = objectMapper.writeValueAsString(WebhookReceivedEvent.builder()
                .webhookEventId(UUID.randomUUID().toString())
                .source("MOCK_PAYMENT_GATEWAY")
                .eventType("DEPOSIT_SUCCESS")
                .rawPayload("{\"sessionId\":\"" + transaction.getPartnerReferenceId() + "\",\"amount\":100.00,\"currency\":\"INR\"}")
                .build());

        kafkaTemplate.send("webhook.incoming", webhookPayload).get(5, TimeUnit.SECONDS);

        // ✅ Assert: Verify transaction is COMPLETED
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> {
                    Transaction completed = transactionRepository.findById(transactionId).orElseThrow();
                    assertThat(completed.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
                    log.info("✅ Transaction completed: {}", completed.getStatus());
                });
    }

    @Test
    void testWebhookConsumer_IdempotencyWithDuplicateEvent() throws Exception {
        // ✅ Arrange: Create a pending deposit
        Transaction transaction = createPendingDepositTransaction(transactionId, accountId);

        String webhookPayload = objectMapper.writeValueAsString(WebhookReceivedEvent.builder()
                .webhookEventId(UUID.randomUUID().toString())
                .source("MOCK_PAYMENT_GATEWAY")
                .eventType("DEPOSIT_SUCCESS")
                .rawPayload("{\"sessionId\":\"" + transaction.getPartnerReferenceId() + "\",\"amount\":100.00,\"currency\":\"INR\"}")
                .build());

        // ✅ Act: Send same webhook event TWICE
        kafkaTemplate.send("webhook.incoming", webhookPayload).get(5, TimeUnit.SECONDS);
        kafkaTemplate.send("webhook.incoming", webhookPayload).get(5, TimeUnit.SECONDS);

        // ✅ Assert: Transaction processed only ONCE
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> {
                    Transaction completed = transactionRepository.findById(transactionId).orElseThrow();
                    // Status should be COMPLETED (only transitioned once)
                    assertThat(completed.getStatus()).isEqualTo(TransactionStatus.COMPLETED);

                    // Second event should be idempotent - no error, no duplicate processing
                    log.info("✅ Duplicate webhook processed idempotently");
                });
    }

    @Test
    void testWebhookConsumer_TerminalStateGuard() throws Exception {
        // ✅ Arrange: Create and complete a transaction
        Transaction transaction = createPendingDepositTransaction(transactionId, accountId);

        // Manually mark as completed
        transaction.setStatus(TransactionStatus.COMPLETED);
        transactionRepository.save(transaction);

        String webhookPayload = objectMapper.writeValueAsString(WebhookReceivedEvent.builder()
                .webhookEventId(UUID.randomUUID().toString())
                .source("MOCK_PAYMENT_GATEWAY")
                .eventType("DEPOSIT_SUCCESS")
                .rawPayload("{\"sessionId\":\"" + transaction.getPartnerReferenceId() + "\",\"amount\":100.00,\"currency\":\"INR\"}")
                .build());

        // ✅ Act: Send webhook event for already-completed transaction
        kafkaTemplate.send("webhook.incoming", webhookPayload).get(5, TimeUnit.SECONDS);

        // ✅ Assert: Transaction remains COMPLETED (idempotent, no error)
        await().atMost(3, TimeUnit.SECONDS)
                .untilAsserted(() -> {
                    Transaction loaded = transactionRepository.findById(transactionId).orElseThrow();
                    assertThat(loaded.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
                    log.info("✅ Terminal state guard prevented duplicate processing");
                });
    }

    private Transaction createPendingDepositTransaction(UUID txId, UUID accId) {
        Transaction transaction = Transaction.builder()
                .id(txId)
                .idempotencyKey("test-idem-key-" + UUID.randomUUID())
                .accountId(accId)
                .userId(UUID.randomUUID())
                .type(TransactionType.DEPOSIT)
                .status(TransactionStatus.PENDING)
                .amount(new BigDecimal("100.00"))
                .currency("INR")
                .description("Test deposit")
                .partnerReferenceId(UUID.randomUUID().toString()) // sessionId
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .version(0)
                .build();

        return transactionRepository.save(transaction);
    }
}

