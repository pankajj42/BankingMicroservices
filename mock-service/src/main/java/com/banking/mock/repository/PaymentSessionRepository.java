package com.banking.mock.repository;

import com.banking.mock.entity.PaymentSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface PaymentSessionRepository extends JpaRepository<PaymentSession, UUID> {
}

