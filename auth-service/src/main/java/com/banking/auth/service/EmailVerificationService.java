package com.banking.auth.service;

import com.banking.auth.client.AccountServiceClient;
import com.banking.auth.config.AppProperties;
import com.banking.auth.entity.EmailVerificationToken;
import com.banking.auth.repository.EmailVerificationTokenRepository;
import com.banking.auth.repository.UserRepository;
import com.banking.common.exception.BusinessException;
import com.banking.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    private final EmailVerificationTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final AccountServiceClient accountServiceClient;
    private final AppProperties appProperties;

    @Transactional
    public void verify(String rawToken) {
        EmailVerificationToken token = tokenRepository.findByToken(rawToken)
                .orElseThrow(() -> new ResourceNotFoundException("Verification link is invalid"));

        if (token.isUsed()) {
            throw new BusinessException("Verification link has already been used");
        }

        if (token.getExpiresAt().isBefore(Instant.now())) {
            throw new BusinessException("Verification link has expired. Please sign up again.");
        }

        // Mark token as used and verify user
        token.setUsed(true);
        tokenRepository.save(token);

        var user = token.getUser();
        user.setEmailVerified(true);
        userRepository.save(user);

        // Provision account before commit; if retries are exhausted, throw and rollback verification.
        provisionAccountWithRetry(user.getId());
        log.info("Email verified and account provisioned for userId={}", user.getId());
    }

    private void provisionAccountWithRetry(UUID userId) {
        AppProperties.AccountServiceProperties retryConfig = appProperties.getAccountService();
        int maxAttempts = Math.max(1, retryConfig.getRetryMaxAttempts());
        long backoffMs = Math.max(0L, retryConfig.getRetryInitialBackoffMs());
        double multiplier = retryConfig.getRetryMultiplier() > 1.0 ? retryConfig.getRetryMultiplier() : 2.0;

        RestClientException lastError = null;

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                accountServiceClient.createAccount(userId);
                return;
            } catch (RestClientException ex) {
                lastError = ex;
                if (attempt == maxAttempts) {
                    break;
                }
                log.warn("Account provisioning attempt {}/{} failed for userId={}, retrying in {} ms: {}",
                        attempt, maxAttempts, userId, backoffMs, ex.getMessage());
                sleep(backoffMs);
                backoffMs = (long) (backoffMs * multiplier);
            }
        }

        throw new IllegalStateException("Unable to provision account after retries for userId=" + userId, lastError);
    }

    private void sleep(long millis) {
        if (millis <= 0) {
            return;
        }
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Account provisioning retry interrupted", ex);
        }
    }
}

