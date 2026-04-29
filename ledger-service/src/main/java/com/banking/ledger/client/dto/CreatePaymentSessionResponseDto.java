package com.banking.ledger.client.dto;

import java.util.UUID;

public record CreatePaymentSessionResponseDto(
        UUID sessionId,
        String paymentUrl,
        String status
) {
}

