package com.banking.ledger.service;

import com.banking.ledger.client.MockServiceClient;
import com.banking.ledger.client.dto.CreatePaymentSessionResponseDto;
import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DepositService {

    private final MockServiceClient mockServiceClient;
    private final TransactionStateMachine transactionStateMachine;

    @Transactional
    public Transaction execute(Transaction transaction, String returnUrl) {
        try {
            CreatePaymentSessionResponseDto session = mockServiceClient.createPaymentSession(
                    transaction.getAmount(),
                    transaction.getCurrency(),
                    returnUrl);

            Map<String, Object> metadata = new HashMap<>();
            if (transaction.getMetadata() != null) {
                metadata.putAll(transaction.getMetadata());
            }
            metadata.put("paymentUrl", session.paymentUrl());
            metadata.put("sessionId", session.sessionId().toString());
            metadata.put("sessionStatus", session.status());

            transaction.setMetadata(metadata);
            transaction.setPartnerReferenceId(session.sessionId().toString());

            transactionStateMachine.appendEvent(transaction, EventType.PAYMENT_SESSION_CREATED,
                    Map.of(
                            "sessionId", session.sessionId().toString(),
                            "paymentUrl", session.paymentUrl(),
                            "sessionStatus", session.status()
                    ));
            return transaction;
        } catch (RuntimeException ex) {
            transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                    Map.of("reason", "Deposit initialization failed", "error", ex.getMessage()));
            throw ex;
        }
    }
}

