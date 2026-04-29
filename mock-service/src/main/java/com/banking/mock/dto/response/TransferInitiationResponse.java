package com.banking.mock.dto.response;

import java.util.UUID;

public record TransferInitiationResponse(
        UUID referenceId,
        String status
) {
}

