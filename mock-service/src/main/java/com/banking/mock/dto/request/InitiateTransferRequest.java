package com.banking.mock.dto.request;

import com.banking.mock.entity.MockSessionStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record InitiateTransferRequest(
        @NotBlank @Size(max = 255) String fromAccountRef,
        @NotBlank @Size(max = 255) String toAccountRef,
        @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
        @NotBlank @Size(min = 3, max = 3) String currency,
        @Size(max = 500) String callbackUrl,
        MockSessionStatus forcedStatus
) {
}

