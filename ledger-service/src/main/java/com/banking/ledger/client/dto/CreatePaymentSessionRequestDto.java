package com.banking.ledger.client.dto;

import java.math.BigDecimal;

public record CreatePaymentSessionRequestDto(
        BigDecimal amount,
        String currency,
        String returnUrl
) {
}

