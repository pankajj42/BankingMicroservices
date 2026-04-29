package com.banking.ledger.service;

import com.banking.common.exception.BusinessException;
import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.client.dto.AccountDto;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.dto.request.CreateTransactionRequest;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.dao.DataIntegrityViolationException;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class TransactionServiceTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private TransactionStateMachine transactionStateMachine;

    @Mock
    private AccountServiceClient accountServiceClient;

    @Mock
    private WithdrawalService withdrawalService;

    @Mock
    private InternalTransferService internalTransferService;

    @Mock
    private DepositService depositService;

    @Mock
    private ExternalTransferService externalTransferService;

    @Mock
    private AppProperties appProperties;

    @InjectMocks
    private TransactionService transactionService;

    private UUID userId;
    private UUID accountId;

    @BeforeEach
    void setUp() {
        userId = UUID.randomUUID();
        accountId = UUID.randomUUID();

        AppProperties.AccountServiceProperties accountServiceProperties = new AppProperties.AccountServiceProperties();
        accountServiceProperties.setUrl("http://localhost:8082");
        when(appProperties.getAccountService()).thenReturn(accountServiceProperties);
        when(appProperties.getInternalSecret()).thenReturn("secret");
        when(appProperties.getFrontendUrl()).thenReturn("http://localhost:3000");
        when(accountServiceClient.getAccountByUserId(userId, "secret"))
                .thenReturn(new AccountDto(accountId, userId, new BigDecimal("100.00"), BigDecimal.ZERO, "INR", "ACTIVE", 0));
    }

    @Test
    void create_returnsExistingTransactionWhenIdempotencyKeyCollides() {
        String idempotencyKey = "idem-collision";
        Transaction existing = Transaction.builder()
                .id(UUID.randomUUID())
                .idempotencyKey(idempotencyKey)
                .userId(userId)
                .accountId(accountId)
                .type(TransactionType.WITHDRAW)
                .status(TransactionStatus.COMPLETED)
                .amount(new BigDecimal("10.00"))
                .currency("INR")
                .metadata(Map.of())
                .build();

        when(transactionRepository.save(any(Transaction.class)))
                .thenThrow(new DataIntegrityViolationException("duplicate"));
        when(transactionRepository.findByIdempotencyKey(idempotencyKey)).thenReturn(Optional.of(existing));

        TransactionService.CreateResult result = transactionService.create(userId, idempotencyKey,
                new CreateTransactionRequest(TransactionType.WITHDRAW, new BigDecimal("10.00"), "INR", "desc", null, null, null, null));

        assertThat(result.replayed()).isTrue();
        assertThat(result.transaction().getId()).isEqualTo(existing.getId());
    }

    @Test
    void create_rejectsUnsupportedTypeInPhase8() {
        assertThatThrownBy(() -> transactionService.create(userId, "idem-1",
                new CreateTransactionRequest(TransactionType.TRANSFER_EXTERNAL_IN, new BigDecimal("10.00"), "INR", "desc", null, null, null, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Unsupported transaction type");
    }
}
