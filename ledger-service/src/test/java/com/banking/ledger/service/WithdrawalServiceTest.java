package com.banking.ledger.service;

import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.exception.DownstreamServiceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WithdrawalServiceTest {

    @Mock
    private AccountServiceClient accountServiceClient;

    @Mock
    private TransactionStateMachine transactionStateMachine;

    @Mock
    private AppProperties appProperties;

    @InjectMocks
    private WithdrawalService withdrawalService;

    private Transaction transaction;

    @BeforeEach
    void setUp() {
        transaction = Transaction.builder()
                .id(UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .amount(new BigDecimal("10.00"))
                .status(TransactionStatus.PENDING)
                .build();

        when(appProperties.getInternalSecret()).thenReturn("secret");
        when(transactionStateMachine.transition(eq(transaction), eq(TransactionStatus.PROCESSING), any(Map.class)))
                .thenAnswer(invocation -> {
                    transaction.setStatus(TransactionStatus.PROCESSING);
                    return transaction;
                });
        when(transactionStateMachine.transition(eq(transaction), eq(TransactionStatus.FAILED), any(Map.class)))
                .thenAnswer(invocation -> {
                    transaction.setStatus(TransactionStatus.FAILED);
                    return transaction;
                });
    }

    @Test
    void execute_marksFailedWhenDebitReturns422() {
        when(accountServiceClient.debit(transaction.getAccountId(), transaction.getAmount(), "secret"))
                .thenThrow(new DownstreamServiceException(HttpStatus.UNPROCESSABLE_ENTITY, "insufficient funds"));

        assertThatThrownBy(() -> withdrawalService.execute(transaction))
                .isInstanceOf(DownstreamServiceException.class);

        InOrder inOrder = inOrder(transactionStateMachine);
        inOrder.verify(transactionStateMachine).transition(eq(transaction), eq(TransactionStatus.PROCESSING), any(Map.class));
        inOrder.verify(transactionStateMachine).transition(eq(transaction), eq(TransactionStatus.FAILED), any(Map.class));
    }
}

