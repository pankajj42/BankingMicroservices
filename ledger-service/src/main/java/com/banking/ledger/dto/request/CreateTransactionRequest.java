package com.banking.ledger.dto.request;

import com.banking.ledger.domain.TransactionType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateTransactionRequest(
        @NotNull TransactionType type,
        @NotNull @DecimalMin(value = "0.01") BigDecimal amount,
        @Size(min = 3, max = 3) String currency,
        @Size(max = 500) String description,
        UUID targetAccountId,
        @Size(max = 255) String externalAccountRef,
        @Size(max = 500) String returnUrl,
        @Size(max = 500) String callbackUrl
) {
}
