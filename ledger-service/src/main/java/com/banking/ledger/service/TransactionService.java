package com.banking.ledger.service;

import com.banking.common.exception.BusinessException;
import com.banking.common.exception.ResourceNotFoundException;
import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.client.dto.AccountDto;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.dto.request.CreateTransactionRequest;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TransactionService {

    private static final String DEFAULT_CURRENCY = "INR";

    private final TransactionRepository transactionRepository;
    private final TransactionStateMachine transactionStateMachine;
    private final AccountServiceClient accountServiceClient;
    private final WithdrawalService withdrawalService;
    private final InternalTransferService internalTransferService;
    private final DepositService depositService;
    private final ExternalTransferService externalTransferService;
    private final AppProperties appProperties;

    public CreateResult create(UUID userId, String userEmail, String idempotencyKey, CreateTransactionRequest request) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new BusinessException("Idempotency-Key header is required");
        }

        AccountDto account = accountServiceClient.getAccountByUserId(userId, appProperties.getInternalSecret());
        if (request.type() == TransactionType.TRANSFER_INTERNAL && account.id().equals(request.targetAccountId())) {
            throw new BusinessException("Source and destination accounts must be different");
        }
        Transaction transaction = buildInitialTransaction(userId, userEmail, idempotencyKey, account.id(), request);

        try {
            transaction = transactionRepository.save(transaction);
            transactionStateMachine.appendEvent(transaction, EventType.CREATED,
                    Map.of("type", transaction.getType().name(), "amount", transaction.getAmount().toPlainString()));
        } catch (DataIntegrityViolationException ex) {
            Transaction existing = transactionRepository.findByIdempotencyKey(idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("Idempotency key conflict but transaction not found", ex));
            if (!existing.getUserId().equals(userId)) {
                throw new BusinessException("Idempotency-Key already used by another user");
            }
            return new CreateResult(existing, true);
        }

        Transaction processed = switch (transaction.getType()) {
            case WITHDRAW -> transactionRepository.save(withdrawalService.execute(transaction));
            case TRANSFER_INTERNAL -> transactionRepository.save(internalTransferService.execute(transaction));
            case DEPOSIT -> transactionRepository.save(depositService.execute(transaction, resolveReturnUrl(request)));
            case TRANSFER_EXTERNAL_OUT -> transactionRepository.save(
                    externalTransferService.execute(transaction, request.externalAccountRef()));
            default -> throw new BusinessException("Unsupported transaction type in API create: " + transaction.getType());
        };

        return new CreateResult(processed, false);
    }

    public CreateResult create(UUID userId, String idempotencyKey, CreateTransactionRequest request) {
        return create(userId, null, idempotencyKey, request);
    }

    public Page<Transaction> list(UUID userId, TransactionType type, TransactionStatus status, Pageable pageable) {
        Specification<Transaction> spec = (root, query, cb) -> cb.equal(root.get("userId"), userId);

        if (type != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("type"), type));
        }
        if (status != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), status));
        }

        return transactionRepository.findAll(spec, pageable);
    }

    public Transaction getById(UUID userId, UUID transactionId) {
        return transactionRepository.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));
    }

    private Transaction buildInitialTransaction(UUID userId, String userEmail, String idempotencyKey, UUID accountId, CreateTransactionRequest request) {
        TransactionType type = Objects.requireNonNull(request.type(), "Transaction type is required");
        validateRequestForType(request);

        Map<String, Object> metadata = new java.util.HashMap<>();
        if (userEmail != null && !userEmail.isBlank()) {
            metadata.put("userEmail", userEmail);
        }
        if (request.description() != null && !request.description().isBlank()) {
            metadata.put("description", request.description());
        }
        // Store partner code in metadata for external transfer routing if provided by the caller.
        // Caller may set `partnerCode` to select the registered partner (e.g. "mock-bank").
        // We no longer hardcode a default here so partner routing can be provided per-transaction.
        if ((type == TransactionType.TRANSFER_EXTERNAL_OUT || type == TransactionType.TRANSFER_EXTERNAL_IN)
                && request.externalAccountRef() != null) {
            String partnerCode = request.partnerCode();
            if (partnerCode != null && !partnerCode.isBlank()) {
                metadata.put("partnerCode", partnerCode);
            }
        }

        return Transaction.builder()
                .idempotencyKey(idempotencyKey)
                .accountId(accountId)
                .userId(userId)
                .type(type)
                .status(TransactionStatus.PENDING)
                .amount(normalizeAmount(request.amount()))
                .currency(normalizeCurrency(request.currency()))
                .description(request.description())
                .targetAccountId(request.targetAccountId())
                .metadata(metadata)
                .build();
    }

    private void validateRequestForType(CreateTransactionRequest request) {
        TransactionType type = request.type();

        if (type == TransactionType.TRANSFER_INTERNAL && request.targetAccountId() == null) {
            throw new BusinessException("targetAccountId is required for TRANSFER_INTERNAL");
        }
        if (type == TransactionType.DEPOSIT && (request.returnUrl() == null || request.returnUrl().isBlank())) {
            throw new BusinessException("returnUrl is required for DEPOSIT");
        }
        if (type == TransactionType.TRANSFER_EXTERNAL_OUT
                && (request.externalAccountRef() == null || request.externalAccountRef().isBlank())) {
            throw new BusinessException("externalAccountRef is required for TRANSFER_EXTERNAL_OUT");
        }

        if (type != TransactionType.DEPOSIT
                && type != TransactionType.WITHDRAW
                && type != TransactionType.TRANSFER_INTERNAL
                && type != TransactionType.TRANSFER_EXTERNAL_OUT) {
            throw new BusinessException("Unsupported transaction type for this endpoint");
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

    private String normalizeCurrency(String currency) {
        if (currency == null || currency.isBlank()) {
            return DEFAULT_CURRENCY;
        }
        if (currency.length() != 3) {
            throw new BusinessException("Currency must be a 3-letter code");
        }
        return currency.toUpperCase();
    }

    private String resolveReturnUrl(CreateTransactionRequest request) {
        if (request.returnUrl() != null && !request.returnUrl().isBlank()) {
            return request.returnUrl();
        }
        return appProperties.getFrontendUrl() + "/deposit/return";
    }

    public record CreateResult(Transaction transaction, boolean replayed) {
    }
}
