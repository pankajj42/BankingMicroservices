package com.banking.auth.service;

import com.banking.auth.config.AppProperties;
import com.banking.auth.entity.EmailVerificationToken;
import com.banking.auth.repository.EmailVerificationTokenRepository;
import com.banking.auth.repository.UserRepository;
import com.banking.common.exception.BusinessException;
import com.banking.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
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
    private final AppProperties appProperties;
    private final ApplicationEventPublisher eventPublisher;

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

        // Publish post-commit event to provision account after the DB transaction has committed.
        // This avoids holding DB locks while performing remote HTTP calls during account provisioning.
        eventPublisher.publishEvent(new AccountProvisionEvent(user.getId()));
        log.info("Email verified; account provisioning scheduled for userId={}", user.getId());
    }

    // account provisioning moved to AccountProvisioningListener to run AFTER_COMMIT
}

