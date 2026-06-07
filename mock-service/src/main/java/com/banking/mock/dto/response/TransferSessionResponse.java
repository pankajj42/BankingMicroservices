package com.banking.mock.dto.response;

import com.banking.mock.entity.TransferSession;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

public record TransferSessionResponse(
        UUID id,
        String fromAccountRef,
        String toAccountRef,
        BigDecimal amount,
        String currency,
        String status,
        OffsetDateTime createdAt
) {

    public static TransferSessionResponse from(TransferSession session) {
        return new TransferSessionResponse(
                session.getId(),
                session.getFromAccountRef(),
                session.getToAccountRef(),
                session.getAmount(),
                session.getCurrency(),
                session.getStatus().name(),
                session.getCreatedAt()
        );
    }
}

