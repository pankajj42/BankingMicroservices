package com.banking.account.service;

import com.banking.account.entity.Account;
import com.banking.account.entity.AccountStatus;
import com.banking.account.exception.InsufficientFundsException;
import com.banking.account.repository.AccountRepository;
import com.banking.common.exception.BusinessException;
import com.banking.common.exception.ResourceNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @InjectMocks
    private AccountService accountService;

    private UUID accountId;
    private Account account;

    @BeforeEach
    void setUp() {
        accountId = UUID.randomUUID();
        account = Account.builder()
                .id(accountId)
                .userId(UUID.randomUUID())
                .availableBalance(amount("100.0000"))
                .heldBalance(amount("10.0000"))
                .currency("USD")
                .status(AccountStatus.ACTIVE)
                .version(0)
                .build();
    }

    @Test
    void debit_reducesAvailableBalance() {
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));

        Account updated = accountService.debit(accountId, amount("25.0000"));

        assertThat(updated.getAvailableBalance()).isEqualByComparingTo("75.0000");
        assertThat(updated.getHeldBalance()).isEqualByComparingTo("10.0000");
    }

    @Test
    void debit_throwsWhenBalanceIsInsufficient() {
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> accountService.debit(accountId, amount("1000.0000")))
                .isInstanceOf(InsufficientFundsException.class)
                .hasMessageContaining("Insufficient available balance");
    }

    @Test
    void reserve_movesMoneyFromAvailableToHeld() {
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));

        Account updated = accountService.reserve(accountId, amount("20.0000"));

        assertThat(updated.getAvailableBalance()).isEqualByComparingTo("80.0000");
        assertThat(updated.getHeldBalance()).isEqualByComparingTo("30.0000");
    }

    @Test
    void transfer_locksAccountsInDeterministicOrder() {
        UUID lowId = new UUID(0L, 1L);
        UUID highId = new UUID(0L, 2L);
        Account low = account(lowId, amount("100.0000"));
        Account high = account(highId, amount("50.0000"));

        when(accountRepository.findByIdForUpdate(lowId)).thenReturn(Optional.of(low));
        when(accountRepository.findByIdForUpdate(highId)).thenReturn(Optional.of(high));

        AccountService.TransferResult result = accountService.transfer(highId, lowId, amount("10.0000"));

        assertThat(result.fromAccount().getAvailableBalance()).isEqualByComparingTo("40.0000");
        assertThat(result.toAccount().getAvailableBalance()).isEqualByComparingTo("110.0000");
        InOrder inOrder = inOrder(accountRepository);
        inOrder.verify(accountRepository).findByIdForUpdate(lowId);
        inOrder.verify(accountRepository).findByIdForUpdate(highId);
    }

    @Test
    void getByUserId_throwsWhenMissing() {
        UUID userId = UUID.randomUUID();
        when(accountRepository.findByUserId(userId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> accountService.getByUserId(userId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void credit_rejectsMoreThanFourDecimalPlaces() {
        when(accountRepository.findByIdForUpdate(accountId)).thenReturn(Optional.of(account));

        assertThatThrownBy(() -> accountService.credit(accountId, new BigDecimal("1.00001")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("4 decimal places");
    }

    private Account account(UUID id, BigDecimal availableBalance) {
        return Account.builder()
                .id(id)
                .userId(UUID.randomUUID())
                .availableBalance(availableBalance)
                .heldBalance(amount("0.0000"))
                .currency("USD")
                .status(AccountStatus.ACTIVE)
                .version(0)
                .build();
    }

    private BigDecimal amount(String value) {
        return new BigDecimal(value);
    }
}


