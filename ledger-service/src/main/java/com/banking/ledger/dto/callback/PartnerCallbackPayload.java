package com.banking.ledger.dto.callback;

import java.math.BigDecimal;
import java.util.UUID;

public record PartnerCallbackPayload(
        UUID transactionId,
        String type,
        String status,
        BigDecimal amount,
        String currency,
        String partnerReferenceId
) {
}

