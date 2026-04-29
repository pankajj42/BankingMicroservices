package com.banking.ledger.client.dto;

import java.util.UUID;

public record MockTransferInitiationResponseDto(
        UUID referenceId,
        String status
) {
}

