package com.banking.account.dto.response;

import com.banking.account.entity.Account;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AccountResponse(
        UUID id,
        UUID userId,
        BigDecimal availableBalance,
        BigDecimal heldBalance,
        String currency,
        String status,
        Instant createdAt,
        Instant updatedAt,
        Integer version
) {

    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getUserId(),
                account.getAvailableBalance(),
                account.getHeldBalance(),
                account.getCurrency(),
                account.getStatus().name(),
                account.getCreatedAt(),
                account.getUpdatedAt(),
                account.getVersion()
        );
    }
}

