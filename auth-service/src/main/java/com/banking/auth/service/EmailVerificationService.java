package com.banking.auth.service;

import com.banking.auth.client.AccountServiceClient;
import com.banking.auth.entity.EmailVerificationToken;
import com.banking.auth.repository.EmailVerificationTokenRepository;
import com.banking.auth.repository.UserRepository;
import com.banking.common.exception.BusinessException;
import com.banking.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailVerificationService {

    private final EmailVerificationTokenRepository tokenRepository;
    private final UserRepository userRepository;
    private final AccountServiceClient accountServiceClient;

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

        log.info("Email verified for userId={}", user.getId());

        // Provision account — graceful: account-service may not be up yet
        accountServiceClient.createAccount(user.getId());
    }
}

