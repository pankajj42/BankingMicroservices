package com.banking.ledger.service;

import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.exception.IllegalStateTransitionException;
import com.banking.ledger.repository.TransactionEventRepository;
import com.banking.ledger.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TransactionStateMachineTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private TransactionEventRepository transactionEventRepository;

    @InjectMocks
    private TransactionStateMachine stateMachine;

    private Transaction transaction;

    @BeforeEach
    void setUp() {
        transaction = Transaction.builder()
                .id(UUID.randomUUID())
                .idempotencyKey("idem-1")
                .userId(UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .amount(new BigDecimal("10.00"))
                .currency("INR")
                .status(TransactionStatus.PENDING)
                .build();

        when(transactionRepository.save(any(Transaction.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    @Test
    void transition_allowsPendingToProcessing() {
        Transaction updated = stateMachine.transition(transaction, TransactionStatus.PROCESSING, Map.of("ok", true));

        assertThat(updated.getStatus()).isEqualTo(TransactionStatus.PROCESSING);
    }

    @Test
    void transition_allowsProcessingToCompleted() {
        transaction.setStatus(TransactionStatus.PROCESSING);

        Transaction updated = stateMachine.transition(transaction, TransactionStatus.COMPLETED, Map.of());

        assertThat(updated.getStatus()).isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    void transition_rejectsInvalidMove() {
        assertThatThrownBy(() -> stateMachine.transition(transaction, TransactionStatus.COMPLETED, Map.of()))
                .isInstanceOf(IllegalStateTransitionException.class)
                .hasMessageContaining("PENDING -> COMPLETED");
    }
}
