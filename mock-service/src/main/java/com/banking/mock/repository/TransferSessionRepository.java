package com.banking.mock.repository;

import com.banking.mock.entity.TransferSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface TransferSessionRepository extends JpaRepository<TransferSession, UUID> {
}

