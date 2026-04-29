package com.banking.ledger.domain;

public enum TransactionStatus {
    PENDING,
    PROCESSING,
    PROCESSING_EXTERNAL,
    COMPLETED,
    FAILED,
    EXPIRED
}

