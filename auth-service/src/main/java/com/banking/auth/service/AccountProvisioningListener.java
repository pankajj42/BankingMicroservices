package com.banking.auth.service;

import com.banking.auth.client.AccountServiceClient;
import com.banking.auth.config.AppProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.web.client.RestClientException;

@Component
@RequiredArgsConstructor
@Slf4j
public class AccountProvisioningListener {

    private final AccountServiceClient accountServiceClient;
    private final AppProperties appProperties;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAccountProvisionEvent(AccountProvisionEvent event) {
        var userId = event.userId();
        AppProperties.AccountServiceProperties retryConfig = appProperties.getAccountService();
        int maxAttempts = Math.max(1, retryConfig.getRetryMaxAttempts());
        long backoffMs = Math.max(0L, retryConfig.getRetryInitialBackoffMs());
        double multiplier = retryConfig.getRetryMultiplier() > 1.0 ? retryConfig.getRetryMultiplier() : 2.0;

        RestClientException lastError = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                accountServiceClient.createAccount(userId);
                log.info("Account provisioned for userId={}", userId);
                return;
            } catch (RestClientException ex) {
                lastError = ex;
                if (attempt == maxAttempts) {
                    break;
                }
                log.warn("Account provisioning attempt {}/{} failed for userId={}, retrying in {} ms: {}",
                        attempt, maxAttempts, userId, backoffMs, ex.getMessage());
                try {
                    Thread.sleep(backoffMs);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    log.error("Account provisioning retry interrupted for userId={}", userId);
                    return;
                }
                backoffMs = (long) (backoffMs * multiplier);
            }
        }

        log.error("Unable to provision account after retries for userId={}: {}", userId, lastError != null ? lastError.getMessage() : "unknown");
    }
}


