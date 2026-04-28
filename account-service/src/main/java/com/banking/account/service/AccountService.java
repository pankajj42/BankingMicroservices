package com.banking.account.service;

import com.banking.account.entity.Account;
import com.banking.account.entity.AccountStatus;
import com.banking.account.exception.InsufficientFundsException;
import com.banking.account.repository.AccountRepository;
import com.banking.common.exception.BusinessException;
import com.banking.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AccountService {

    private static final String DEFAULT_CURRENCY = "INR";

    private final AccountRepository accountRepository;

    @Transactional
    public Account createAccount(UUID userId) {
        return accountRepository.findByUserId(userId)
                .orElseGet(() -> createNewAccount(userId));
    }

    @Transactional(readOnly = true)
    public Account getByUserId(UUID userId) {
        return accountRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found for userId=" + userId));
    }

    @Transactional
    public Account debit(UUID accountId, BigDecimal amount) {
        BigDecimal normalizedAmount = normalizeAmount(amount);
        Account account = loadAccountForUpdate(accountId);
        ensureActive(account);
        debitLocked(account, normalizedAmount);
        return account;
    }

    @Transactional
    public Account credit(UUID accountId, BigDecimal amount) {
        BigDecimal normalizedAmount = normalizeAmount(amount);
        Account account = loadAccountForUpdate(accountId);
        ensureActive(account);
        account.setAvailableBalance(account.getAvailableBalance().add(normalizedAmount));
        return account;
    }

    @Transactional
    public Account reserve(UUID accountId, BigDecimal amount) {
        BigDecimal normalizedAmount = normalizeAmount(amount);
        Account account = loadAccountForUpdate(accountId);
        ensureActive(account);
        debitLocked(account, normalizedAmount);
        account.setHeldBalance(account.getHeldBalance().add(normalizedAmount));
        return account;
    }

    @Transactional
    public Account releaseHold(UUID accountId, BigDecimal amount) {
        BigDecimal normalizedAmount = normalizeAmount(amount);
        Account account = loadAccountForUpdate(accountId);
        ensureActive(account);
        assertHeldBalance(account, normalizedAmount);
        account.setHeldBalance(account.getHeldBalance().subtract(normalizedAmount));
        account.setAvailableBalance(account.getAvailableBalance().add(normalizedAmount));
        return account;
    }

    @Transactional
    public Account finalizeHold(UUID accountId, BigDecimal amount) {
        BigDecimal normalizedAmount = normalizeAmount(amount);
        Account account = loadAccountForUpdate(accountId);
        ensureActive(account);
        assertHeldBalance(account, normalizedAmount);
        account.setHeldBalance(account.getHeldBalance().subtract(normalizedAmount));
        return account;
    }

    @Transactional
    public TransferResult transfer(UUID fromAccountId, UUID toAccountId, BigDecimal amount) {
        if (fromAccountId.equals(toAccountId)) {
            throw new BusinessException("Source and destination accounts must be different");
        }

        BigDecimal normalizedAmount = normalizeAmount(amount);
        UUID firstId = fromAccountId.compareTo(toAccountId) <= 0 ? fromAccountId : toAccountId;
        UUID secondId = fromAccountId.compareTo(toAccountId) <= 0 ? toAccountId : fromAccountId;

        Account firstLocked = loadAccountForUpdate(firstId);
        Account secondLocked = loadAccountForUpdate(secondId);

        Account fromAccount = fromAccountId.equals(firstId) ? firstLocked : secondLocked;
        Account toAccount = toAccountId.equals(secondId) ? secondLocked : firstLocked;

        ensureActive(fromAccount);
        ensureActive(toAccount);

        debitLocked(fromAccount, normalizedAmount);
        toAccount.setAvailableBalance(toAccount.getAvailableBalance().add(normalizedAmount));

        return new TransferResult(fromAccount, toAccount);
    }

    private Account createNewAccount(UUID userId) {
        try {
            return accountRepository.save(Account.builder()
                    .userId(userId)
                    .availableBalance(zeroAmount())
                    .heldBalance(zeroAmount())
                    .currency(DEFAULT_CURRENCY)
                    .status(AccountStatus.ACTIVE)
                    .build());
        } catch (DataIntegrityViolationException ex) {
            return accountRepository.findByUserId(userId)
                    .orElseThrow(() -> new IllegalStateException("Failed to create account for userId=" + userId, ex));
        }
    }

    private Account loadAccountForUpdate(UUID accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountId));
    }

    private void ensureActive(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException("Account is not active: " + account.getId());
        }
    }

    private void debitLocked(Account account, BigDecimal amount) {
        if (account.getAvailableBalance().compareTo(amount) < 0) {
            throw new InsufficientFundsException("Insufficient available balance for account=" + account.getId());
        }
        account.setAvailableBalance(account.getAvailableBalance().subtract(amount));
    }

    private void assertHeldBalance(Account account, BigDecimal amount) {
        if (account.getHeldBalance().compareTo(amount) < 0) {
            throw new BusinessException("Held balance is insufficient for account=" + account.getId());
        }
    }

    private BigDecimal normalizeAmount(BigDecimal amount) {
        if (amount == null) {
            throw new BusinessException("Amount is required");
        }
        try {
            BigDecimal normalized = amount.setScale(2, RoundingMode.UNNECESSARY);
            if (normalized.signum() <= 0) {
                throw new BusinessException("Amount must be greater than zero");
            }
            return normalized;
        } catch (ArithmeticException ex) {
            throw new BusinessException("Amount supports up to 2 decimal places");
        }
    }

    private BigDecimal zeroAmount() {
        return BigDecimal.ZERO.setScale(2, RoundingMode.UNNECESSARY);
    }

    public record TransferResult(Account fromAccount, Account toAccount) {
    }
}

