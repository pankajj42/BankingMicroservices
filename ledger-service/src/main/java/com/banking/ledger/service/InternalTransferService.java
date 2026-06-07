package com.banking.ledger.service;

import com.banking.ledger.client.AccountServiceClient;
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
public class InternalTransferService {

    private final AccountServiceClient accountServiceClient;
    private final TransactionStateMachine transactionStateMachine;
    private final AppProperties appProperties;

    @Transactional
    public Transaction execute(Transaction transaction) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("reason", "Internal transfer initiated"));

        try {
            accountServiceClient.transfer(
                    transaction.getAccountId(),
                    transaction.getTargetAccountId(),
                    transaction.getAmount(),
                    appProperties.getInternalSecret());

            transactionStateMachine.appendEvent(transaction, EventType.ACCOUNT_DEBITED,
                    Map.of("accountId", transaction.getAccountId().toString(), "amount", transaction.getAmount().toPlainString()));
            transactionStateMachine.appendEvent(transaction, EventType.ACCOUNT_CREDITED,
                    Map.of("accountId", transaction.getTargetAccountId().toString(), "amount", transaction.getAmount().toPlainString()));

            return transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                    Map.of("reason", "Internal transfer completed"));
        } catch (RuntimeException ex) {
            transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                    Map.of("reason", "Internal transfer failed", "error", ex.getMessage()));
            throw ex;
        }
    }
}

