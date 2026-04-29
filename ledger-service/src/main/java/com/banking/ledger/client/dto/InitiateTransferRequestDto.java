package com.banking.ledger.client.dto;

import java.math.BigDecimal;

public record InitiateTransferRequestDto(
        String fromAccountRef,
        String toAccountRef,
        BigDecimal amount,
        String currency,
        String callbackUrl,
        String forcedStatus
) {
}

