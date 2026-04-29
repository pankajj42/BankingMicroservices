package com.banking.ledger.dto.webhook;

import java.math.BigDecimal;

public record TransferCallbackPayload(
        String eventType,
        String referenceId,
        String status,
        String fromAccountRef,
        String toAccountRef,
        BigDecimal amount,
        String currency,
        String callbackUrl
) {
}

