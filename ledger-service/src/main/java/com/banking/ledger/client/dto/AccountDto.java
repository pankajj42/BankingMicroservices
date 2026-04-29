package com.banking.ledger.client.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record AccountDto(
        UUID id,
        UUID userId,
        BigDecimal availableBalance,
        BigDecimal heldBalance,
        String currency,
        String status,
        Integer version
) {
}

