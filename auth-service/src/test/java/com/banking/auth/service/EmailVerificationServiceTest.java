package com.banking.auth.service;

import com.banking.auth.config.AppProperties;
import com.banking.auth.entity.EmailVerificationToken;
import com.banking.auth.entity.User;
import com.banking.auth.repository.EmailVerificationTokenRepository;
import com.banking.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    @Mock
    private EmailVerificationTokenRepository tokenRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private EmailVerificationService emailVerificationService;

    private User user;
    private EmailVerificationToken token;

    @BeforeEach
    void setUp() {
        AppProperties properties = new AppProperties();
        properties.getAccountService().setRetryMaxAttempts(3);
        properties.getAccountService().setRetryInitialBackoffMs(0);
        properties.getAccountService().setRetryMultiplier(2.0);

        emailVerificationService = new EmailVerificationService(
                tokenRepository,
                userRepository,
                properties,
                eventPublisher
        );

        user = User.builder()
                .id(UUID.randomUUID())
                .email("verified@example.com")
                .emailVerified(false)
                .build();

        token = EmailVerificationToken.builder()
                .token("verify-token")
                .user(user)
                .used(false)
                .expiresAt(Instant.now().plusSeconds(600))
                .build();
    }

    @Test
    void verify_marksTokenUsedAndPublishesAccountProvisionEvent() {
        when(tokenRepository.findByToken("verify-token")).thenReturn(Optional.of(token));

        emailVerificationService.verify("verify-token");

        assertThat(token.isUsed()).isTrue();
        assertThat(user.isEmailVerified()).isTrue();
        verify(tokenRepository).save(token);
        verify(userRepository).save(user);
        verify(eventPublisher).publishEvent(any(AccountProvisionEvent.class));
    }

    @Test
    void verify_throwsWhenRetriesExhausted() {
        token.setUsed(true);

        when(tokenRepository.findByToken("verify-token")).thenReturn(Optional.of(token));

        assertThatThrownBy(() -> emailVerificationService.verify("verify-token"))
                .isInstanceOf(com.banking.common.exception.BusinessException.class)
                .hasMessageContaining("already been used");
    }
}

