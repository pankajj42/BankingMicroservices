package com.banking.mock.dto.response;

import java.util.UUID;

public record CreatePaymentSessionResponse(
        UUID sessionId,
        String paymentUrl,
        String status
) {
}

