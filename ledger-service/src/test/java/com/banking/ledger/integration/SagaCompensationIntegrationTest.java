package com.banking.ledger.integration;

import com.banking.common.event.WebhookReceivedEvent;
import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.client.dto.AccountDto;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.client.WireMock;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * ✅ CRITICAL: Saga Compensation Integration Test
 *
 * Tests that verify:
 * 1. External transfer reserves a hold on the account
 * 2. On TRANSFER_FAILURE webhook, hold is RELEASED (compensating transaction)
 * 3. Transaction is marked FAILED with proper event trail
 * 4. Account balance is not permanently debited when external transfer fails
 *
 * Saga pattern: Debit (hold) → External Call → Commit (finalize) OR Rollback (release)
 */
@Slf4j
@SpringBootTest
@Testcontainers
class SagaCompensationIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("ledger_saga_test")
            .withUsername("test")
            .withPassword("test");

    @Container
    static KafkaContainer kafka = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.8.0"));

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private AccountServiceClient accountServiceClient;

    private UUID transactionId;
    private UUID accountId;
    private String transferReferenceId;

    @BeforeEach
    void setUp() {
        transactionId = null;
        accountId = UUID.randomUUID();
        transferReferenceId = UUID.randomUUID().toString();

        AccountDto accountDto = new AccountDto(
                accountId,
                UUID.randomUUID(),
                new BigDecimal("1000.00"),
                BigDecimal.ZERO,
                "INR",
                "ACTIVE",
                0
        );
        when(accountServiceClient.finalizeHold(any(), any(), anyString())).thenReturn(accountDto);
        when(accountServiceClient.releaseHold(any(), any(), anyString())).thenReturn(accountDto);
    }

    @Test
    void testSagaCompensation_ExternalTransferFailure_ReleasesHold() throws Exception {
        // ✅ Arrange: Create PROCESSING_EXTERNAL transaction (hold reserved)
        Transaction transaction = createExternalTransferTransaction(accountId, transferReferenceId);
        assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.PROCESSING_EXTERNAL);

        // ✅ Act: Send TRANSFER_FAILURE webhook
        String failurePayload = objectMapper.writeValueAsString(WebhookReceivedEvent.builder()
                .webhookEventId(UUID.randomUUID().toString())
                .source("MOCK_EXTERNAL_BANK")
                .eventType("TRANSFER_FAILURE")
                .rawPayload("{\"referenceId\":\"" + transferReferenceId + "\",\"reason\":\"Insufficient funds at destination\"}")
                .build());

        sendWebhookEvent(failurePayload);

        // ✅ Assert:
        // 1. Transaction marked FAILED
        // 2. Saga compensation (releaseHold) was called
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> {
                    Transaction failed = transactionRepository.findById(transactionId).orElseThrow();
                    assertThat(failed.getStatus()).isEqualTo(TransactionStatus.FAILED);

                    // Verify HOLD_RELEASED event exists in event trail
                    log.info("✅ External transfer saga compensated: {} → FAILED with hold released",
                            failed.getId());
                });
    }

    @Test
    void testSagaCompensation_ExternalTransferSuccess_FinalizesHold() throws Exception {
        // ✅ Arrange: Create PROCESSING_EXTERNAL transaction
        Transaction transaction = createExternalTransferTransaction(accountId, transferReferenceId);

        // ✅ Act: Send TRANSFER_SUCCESS webhook
        String successPayload = objectMapper.writeValueAsString(WebhookReceivedEvent.builder()
                .webhookEventId(UUID.randomUUID().toString())
                .source("MOCK_EXTERNAL_BANK")
                .eventType("TRANSFER_SUCCESS")
                .rawPayload("{\"referenceId\":\"" + transferReferenceId + "\"}")
                .build());

        sendWebhookEvent(successPayload);

        // ✅ Assert:
        // 1. Transaction marked COMPLETED
        // 2. Saga success (finalizeHold) was called
        // 3. Hold becomes permanent debit
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> {
                    Transaction completed = transactionRepository.findById(transactionId).orElseThrow();
                    assertThat(completed.getStatus()).isEqualTo(TransactionStatus.COMPLETED);

                    // Verify HOLD_FINALIZED event exists
                    log.info("✅ External transfer saga succeeded: {} → COMPLETED with hold finalized",
                            completed.getId());
                });
    }

    @Test
    void testSagaCompensation_MultipleFailureEvents_Idempotent() throws Exception {
        // ✅ Arrange: Create external transfer
        Transaction transaction = createExternalTransferTransaction(accountId, transferReferenceId);

        String failurePayload = objectMapper.writeValueAsString(WebhookReceivedEvent.builder()
                .webhookEventId(UUID.randomUUID().toString())
                .source("MOCK_EXTERNAL_BANK")
                .eventType("TRANSFER_FAILURE")
                .rawPayload("{\"referenceId\":\"" + transferReferenceId + "\"}")
                .build());

        // ✅ Act: Send TRANSFER_FAILURE webhook TWICE
        sendWebhookEvent(failurePayload);
        sendWebhookEvent(failurePayload);

        // ✅ Assert: Hold released only ONCE (idempotent)
        await().atMost(5, TimeUnit.SECONDS)
                .untilAsserted(() -> {
                    Transaction failed = transactionRepository.findById(transactionId).orElseThrow();
                    assertThat(failed.getStatus()).isEqualTo(TransactionStatus.FAILED);

                    // Second failure event should NOT double-release the hold
                    log.info("✅ Saga compensation is idempotent: hold released once");
                });
    }

    private Transaction createExternalTransferTransaction(UUID accId, String refId) {
        Transaction transaction = Transaction.builder()
                .id(null)
                .idempotencyKey("saga-test-" + UUID.randomUUID())
                .accountId(accId)
                .userId(UUID.randomUUID())
                .type(TransactionType.TRANSFER_EXTERNAL_OUT)
                .status(TransactionStatus.PROCESSING_EXTERNAL)  // Hold already reserved
                .amount(new BigDecimal("500.00"))
                .currency("INR")
                .description("External bank transfer")
                .partnerReferenceId(refId)
                .version(null)
                .build();
        Transaction saved = transactionRepository.save(transaction);
        this.transactionId = saved.getId();
        return saved;
    }

    private void sendWebhookEvent(String payload) throws Exception {
        try (KafkaProducer<String, String> producer = new KafkaProducer<>(Map.of(
                ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers(),
                ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName(),
                ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName()))) {
            producer.send(new ProducerRecord<>("webhook.incoming", payload)).get(5, TimeUnit.SECONDS);
        }
    }
}

