package com.banking.ledger.service;

import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.client.MockServiceClient;
import com.banking.ledger.client.dto.MockTransferInitiationResponseDto;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class ExternalTransferService {

    private final AccountServiceClient accountServiceClient;
    private final MockServiceClient mockServiceClient;
    private final TransactionStateMachine transactionStateMachine;
    private final AppProperties appProperties;

    @Transactional
    public Transaction execute(Transaction transaction, String externalAccountRef) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("reason", "External transfer initiated"));

        accountServiceClient.reserve(transaction.getAccountId(), transaction.getAmount(), appProperties.getInternalSecret());
        transactionStateMachine.appendEvent(transaction, EventType.HOLD_RESERVED,
                Map.of("accountId", transaction.getAccountId().toString(), "amount", transaction.getAmount().toPlainString()));

        try {
            MockTransferInitiationResponseDto response = mockServiceClient.initiateTransfer(
                    transaction.getAccountId().toString(),
                    externalAccountRef,
                    transaction.getAmount(),
                    transaction.getCurrency());

            transaction.setPartnerReferenceId(response.referenceId().toString());
            transactionStateMachine.appendEvent(transaction, EventType.EXTERNAL_TRANSFER_INITIATED,
                    Map.of("referenceId", response.referenceId().toString(), "status", response.status()));

            return transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING_EXTERNAL,
                    Map.of("referenceId", response.referenceId().toString()));
        } catch (RuntimeException ex) {
            accountServiceClient.releaseHold(transaction.getAccountId(), transaction.getAmount(), appProperties.getInternalSecret());
            transactionStateMachine.appendEvent(transaction, EventType.HOLD_RELEASED,
                    Map.of("reason", "External transfer initiation failed"));
            transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                    Map.of("reason", "External transfer failed", "error", ex.getMessage()));
            throw ex;
        }
    }
}

