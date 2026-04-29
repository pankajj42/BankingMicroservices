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
public class WithdrawalService {

    private final AccountServiceClient accountServiceClient;
    private final TransactionStateMachine transactionStateMachine;
    private final AppProperties appProperties;

    /**
     * ✅ FIXED: Separated transaction boundaries from HTTP calls
     *
     * Original issue: accountServiceClient.debit() happens inside @Transactional,
     * holding a database connection for 100-1000ms (network latency).
     *
     * Solution: Make HTTP call outside transactional boundary.
     */
    public Transaction execute(Transaction transaction) {
        // ✅ Step 1: Update status to PROCESSING (short TX)
        transaction = transitionToProcessing(transaction);

        // ✅ Step 2: Call account service (no DB connection held)
        try {
            accountServiceClient.debit(transaction.getAccountId(), transaction.getAmount(),
                    appProperties.getInternalSecret());

            // ✅ Step 3: Log event and complete (new TX)
            return completeWithdrawal(transaction);
        } catch (RuntimeException ex) {
            // ✅ Mark failed in separate TX
            failWithdrawal(transaction, ex);
            throw ex;
        }
    }

    @Transactional
    private Transaction transitionToProcessing(Transaction transaction) {
        return transactionStateMachine.transition(transaction, TransactionStatus.PROCESSING,
                Map.of("reason", "Withdraw initiated"));
    }

    @Transactional
    private Transaction completeWithdrawal(Transaction transaction) {
        transactionStateMachine.appendEvent(transaction, EventType.ACCOUNT_DEBITED,
                Map.of("accountId", transaction.getAccountId().toString(),
                       "amount", transaction.getAmount().toPlainString()));

        return transactionStateMachine.transition(transaction, TransactionStatus.COMPLETED,
                Map.of("reason", "Withdraw completed"));
    }

    @Transactional
    private void failWithdrawal(Transaction transaction, RuntimeException ex) {
        transactionStateMachine.transition(transaction, TransactionStatus.FAILED,
                Map.of("reason", "Withdraw failed", "error", ex.getMessage()));
    }
}

