package com.banking.auth.service;

import com.banking.auth.client.AccountServiceClient;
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
import org.springframework.web.client.ResourceAccessException;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.doNothing;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceTest {

    @Mock
    private EmailVerificationTokenRepository tokenRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private AccountServiceClient accountServiceClient;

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
                accountServiceClient,
                properties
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
    void verify_retriesAccountProvisioningAndSucceeds() {
        when(tokenRepository.findByToken("verify-token")).thenReturn(Optional.of(token));
        doThrow(new ResourceAccessException("first attempt failed"))
                .doNothing()
                .when(accountServiceClient)
                .createAccount(user.getId());

        emailVerificationService.verify("verify-token");

        assertThat(token.isUsed()).isTrue();
        assertThat(user.isEmailVerified()).isTrue();
        verify(tokenRepository).save(token);
        verify(userRepository).save(user);
        verify(accountServiceClient, times(2)).createAccount(user.getId());
    }

    @Test
    void verify_throwsWhenRetriesExhausted() {
        AppProperties properties = new AppProperties();
        properties.getAccountService().setRetryMaxAttempts(2);
        properties.getAccountService().setRetryInitialBackoffMs(0);
        properties.getAccountService().setRetryMultiplier(2.0);

        emailVerificationService = new EmailVerificationService(
                tokenRepository,
                userRepository,
                accountServiceClient,
                properties
        );

        when(tokenRepository.findByToken("verify-token")).thenReturn(Optional.of(token));
        doThrow(new ResourceAccessException("always failing"))
                .when(accountServiceClient)
                .createAccount(user.getId());

        assertThatThrownBy(() -> emailVerificationService.verify("verify-token"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unable to provision account after retries");

        verify(accountServiceClient, times(2)).createAccount(user.getId());
    }
}

