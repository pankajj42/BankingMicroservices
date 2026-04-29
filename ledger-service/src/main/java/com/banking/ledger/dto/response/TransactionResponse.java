package com.banking.ledger.dto.response;

import com.banking.ledger.entity.Transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record TransactionResponse(
        UUID id,
        String idempotencyKey,
        UUID accountId,
        UUID userId,
        String type,
        String status,
        BigDecimal amount,
        String currency,
        String description,
        UUID targetAccountId,
        String partnerReferenceId,
        String callbackUrl,
        Map<String, Object> metadata,
        Instant createdAt,
        Instant updatedAt,
        Integer version
) {

    public static TransactionResponse from(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getIdempotencyKey(),
                transaction.getAccountId(),
                transaction.getUserId(),
                transaction.getType().name(),
                transaction.getStatus().name(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getDescription(),
                transaction.getTargetAccountId(),
                transaction.getPartnerReferenceId(),
                transaction.getCallbackUrl(),
                transaction.getMetadata(),
                transaction.getCreatedAt(),
                transaction.getUpdatedAt(),
                transaction.getVersion()
        );
    }
}

