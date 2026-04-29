package com.banking.ledger.service;

import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.EventType;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.entity.Transaction;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class WithdrawalService {

    private final AccountServiceClient accountServiceClient;
    private final TransactionStateMachine transactionStateMachine;
    private final AppProperties appProperties;

    public Transaction execute(Transaction transaction) {
        transaction = transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("reason", "Withdraw initiated"));

        try {
            accountServiceClient.debit(transaction.getAccountId(), transaction.getAmount(), appProperties.getInternalSecret());

            transactionStateMachine.appendEvent(transaction, EventType.ACCOUNT_DEBITED,
                    Map.of("accountId", transaction.getAccountId().toString(), "amount", transaction.getAmount().toPlainString()));

            return transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                    Map.of("reason", "Withdraw completed"));
        } catch (RuntimeException ex) {
            transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                    Map.of("reason", "Withdraw failed", "error", ex.getMessage()));
            throw ex;
        }
    }
}

