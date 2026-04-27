package com.banking.auth.service;

import com.banking.auth.config.AppProperties;
import com.banking.auth.dto.request.SignupRequest;
import com.banking.auth.entity.AuthProvider;
import com.banking.auth.entity.EmailVerificationToken;
import com.banking.auth.entity.User;
import com.banking.auth.kafka.MailEventProducer;
import com.banking.auth.repository.EmailVerificationTokenRepository;
import com.banking.auth.repository.UserRepository;
import com.banking.common.exception.BusinessException;
import com.banking.common.event.OtpMailEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final EmailVerificationTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final MailEventProducer mailEventProducer;
    private final AppProperties appProperties;

    @Transactional
    public void signup(SignupRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException("Email is already registered");
        }

        User user = User.builder()
                .email(request.email())
                .passwordHash(passwordEncoder.encode(request.password()))
                .emailVerified(false)
                .authProvider(AuthProvider.LOCAL)
                .build();

        user = userRepository.save(user);

        // Generate 24-hour email verification token
        String rawToken = UUID.randomUUID().toString();

        EmailVerificationToken verificationToken = EmailVerificationToken.builder()
                .user(user)
                .token(rawToken)
                .expiresAt(Instant.now().plus(24, ChronoUnit.HOURS))
                .used(false)
                .build();

        tokenRepository.save(verificationToken);

        // Publish mail event
        String verificationLink = appProperties.getBaseUrl()
                + "/auth/verify-email?token=" + rawToken;

        OtpMailEvent event = OtpMailEvent.builder()
                .userId(user.getId().toString())
                .email(user.getEmail())
                .emailType("VERIFY_EMAIL")
                .verificationLink(verificationLink)
                .expiresAt(verificationToken.getExpiresAt())
                .build();

        mailEventProducer.send(event);
        log.info("Signup completed for email={} userId={}", user.getEmail(), user.getId());
    }
}

