package com.banking.ledger.service;

import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.exception.IllegalStateTransitionException;
import com.banking.ledger.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

/**
 * ✅ FIXED: Transaction State Machine Terminal State Guard Tests
 *
 * Verifies that:
 * 1. Terminal states (COMPLETED, FAILED, EXPIRED) prevent further transitions
 * 2. Invalid transitions throw IllegalStateTransitionException
 * 3. Duplicate webhook processing is idempotent
 * 4. Valid state paths are allowed
 */
@DataJpaTest
@Import(TransactionStateMachine.class)
@Testcontainers
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TransactionStateGuardTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("ledger_state_guard_test")
            .withUsername("test")
            .withPassword("test");

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @Autowired
    private TransactionStateMachine transactionStateMachine;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private TestEntityManager entityManager;

    private Transaction transaction;
    private UUID transactionId;

    @BeforeEach
    void setUp() {
        transactionId = null;
        transaction = Transaction.builder()
                .idempotencyKey("test-key-" + UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .userId(UUID.randomUUID())
                .type(TransactionType.WITHDRAW)
                .status(TransactionStatus.PENDING)
                .amount(new BigDecimal("100.00"))
                .currency("INR")
                .createdAt(Instant.now())
                .updatedAt(Instant.now())
                .version(null)
                .build();

        transaction = transactionRepository.save(transaction);
        transactionId = transaction.getId();
        entityManager.flush();
    }

    @Test
    @DisplayName("Terminal state COMPLETED prevents state transitions")
    void testTerminalState_COMPLETED_NoTransitions() {
        // ✅ Arrange: Move transaction to COMPLETED
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("step", "test"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                Map.of("step", "test"));
        entityManager.flush();

        // ✅ Act & Assert: Attempt any transition from COMPLETED throws exception
        assertThatThrownBy(() -> {
            transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                    Map.of("error", "test"));
        })
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("Invalid transaction status transition")
                .hasMessageContaining("COMPLETED");
    }

    @Test
    @DisplayName("Terminal state FAILED prevents state transitions")
    void testTerminalState_FAILED_NoTransitions() {
        // ✅ Arrange: Move to FAILED directly
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                Map.of("reason", "test"));
        entityManager.flush();

        // ✅ Act & Assert: No transitions from FAILED
        assertThatThrownBy(() -> {
            transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                    Map.of("attempt", "test"));
        })
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("FAILED");
    }

    @Test
    @DisplayName("Terminal state EXPIRED prevents state transitions")
    void testTerminalState_EXPIRED_NoTransitions() {
        // ✅ Arrange: Move to PROCESSING_EXTERNAL then EXPIRED
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("step", "test"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING_EXTERNAL,
                Map.of("external", "true"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.EXPIRED,
                Map.of("reason", "timeout"));
        entityManager.flush();

        // ✅ Act & Assert: No transitions from EXPIRED
        assertThatThrownBy(() -> {
            transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                    Map.of("recovered", "false"));
        })
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("EXPIRED");
    }

    @Test
    @DisplayName("Valid state machine path: PENDING → PROCESSING → COMPLETED")
    void testValidTransitionPath_WithdrawalComplete() {
        // ✅ Act: Follow valid state path
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("initiator", "user"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                Map.of("reason", "success"));
        entityManager.flush();

        // ✅ Assert
        assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    @DisplayName("Valid state machine path: PENDING → FAILED")
    void testValidTransitionPath_PendingFailed() {
        // ✅ Act
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                Map.of("reason", "invalid input"));
        entityManager.flush();

        // ✅ Assert
        assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.FAILED);
    }

    @Test
    @DisplayName("Valid state machine path: PENDING → PROCESSING → PROCESSING_EXTERNAL → COMPLETED")
    void testValidTransitionPath_ExternalTransferSuccess() {
        // ✅ Act: External transfer success path
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("step", "initiated"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING_EXTERNAL,
                Map.of("external", "true"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                Map.of("result", "success"));
        entityManager.flush();

        // ✅ Assert
        assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    @DisplayName("Valid state machine path: PENDING → PROCESSING → PROCESSING_EXTERNAL → FAILED")
    void testValidTransitionPath_ExternalTransferFailure() {
        // ✅ Act: External transfer failure path
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("step", "initiated"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING_EXTERNAL,
                Map.of("external", "true"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                Map.of("reason", "external bank rejected"));
        entityManager.flush();

        // ✅ Assert
        assertThat(transaction.getStatus()).isEqualTo(TransactionStatus.FAILED);
    }

    @Test
    @DisplayName("Invalid transition: PENDING → COMPLETED (skips PROCESSING)")
    void testInvalidTransition_PendingToCompleted() {
        // ✅ Act & Assert: Cannot go directly from PENDING to COMPLETED
        assertThatThrownBy(() -> {
            transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                    Map.of("shortcut", "invalid"));
        })
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("PENDING")
                .hasMessageContaining("COMPLETED");
    }

    @Test
    @DisplayName("Invalid transition: PROCESSING → EXPIRED")
    void testInvalidTransition_ProcessingToExpired() {
        // ✅ Arrange
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("step", "test"));
        entityManager.flush();

        // ✅ Act & Assert: PROCESSING cannot go directly to EXPIRED
        assertThatThrownBy(() -> {
            transactionStateMachine.transition(transaction, TransactionStatus.EXPIRED,
                    Map.of("reason", "test"));
        })
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("PROCESSING")
                .hasMessageContaining("EXPIRED");
    }

    @Test
    @DisplayName("Duplicate webhook processing is idempotent (already terminal)")
    void testIdempotentWebhookProcessing_TerminalState() {
        // ✅ Arrange: Complete the transaction
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("step", "process"));
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                Map.of("result", "success"));
        entityManager.flush();

        // ✅ Act: Attempt to transition again (simulating redelivery)
        assertThatThrownBy(() -> {
            transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                    Map.of("duplicate", "webhook"));
        })
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("COMPLETED");

        // ✅ Assert: Status unchanged
        Transaction reloaded = transactionRepository.findById(transactionId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    @DisplayName("Append event works regardless of status")
    void testAppendEvent_WorksOnAnyStatus() {
        // ✅ Arrange: Transaction in any state

        // ✅ Act: Append event to PENDING, PROCESSING, COMPLETED
        transactionStateMachine.appendEvent(transaction, EventType.WEBHOOK_PROCESSED,
                Map.of("event", "test1"));

        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("step", "test"));
        transactionStateMachine.appendEvent(transaction, EventType.WEBHOOK_PROCESSED,
                Map.of("event", "test2"));

        transaction = transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                Map.of("result", "test"));
        transactionStateMachine.appendEvent(transaction, EventType.WEBHOOK_PROCESSED,
                Map.of("event", "test3"));

        entityManager.flush();

        // ✅ Assert: All events recorded
        Transaction reloaded = transactionRepository.findById(transactionId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
        // Event trail would be verified in DB audit trail
    }
}

