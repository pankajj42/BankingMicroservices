package com.banking.ledger.dto.response;

import java.util.UUID;

public record TransactionStatusResponse(
        UUID id,
        String status
) {
}

