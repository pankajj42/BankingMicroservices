package com.banking.ledger.dto.webhook;

import java.math.BigDecimal;
import java.util.UUID;

public record DepositCallbackPayload(
        String eventType,
        UUID sessionId,
        String status,
        BigDecimal amount,
        String currency
) {
}

