package com.banking.ledger.repository;

import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.entity.Transaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository
        extends JpaRepository<Transaction, UUID>, JpaSpecificationExecutor<Transaction> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    Optional<Transaction> findByIdAndUserId(UUID id, UUID userId);

    Optional<Transaction> findByPartnerReferenceIdAndType(String partnerReferenceId, TransactionType type);

    java.util.List<Transaction> findByStatusAndCreatedAtBefore(TransactionStatus status, java.time.Instant createdAt);
}
