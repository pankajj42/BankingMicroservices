package com.banking.auth.service;

import com.banking.auth.config.AppProperties;
import com.banking.auth.dto.request.SignupRequest;
import com.banking.auth.entity.User;
import com.banking.auth.kafka.MailEventProducer;
import com.banking.auth.repository.EmailVerificationTokenRepository;
import com.banking.auth.repository.UserRepository;
import com.banking.common.exception.BusinessException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class AuthServiceTest {

    @Mock UserRepository userRepository;
    @Mock EmailVerificationTokenRepository tokenRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock MailEventProducer mailEventProducer;
    @Mock AppProperties appProperties;

    @InjectMocks AuthService authService;

    @BeforeEach
    void setUp() {
        when(appProperties.getBaseUrl()).thenReturn("http://localhost:8081");
    }

    @Test
    void signup_savesUserAndSendsVerificationEmail() {
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(passwordEncoder.encode("password123")).thenReturn("hashed");

        User savedUser = User.builder()
                .id(UUID.randomUUID())
                .email("new@example.com")
                .build();
        when(userRepository.save(any(User.class))).thenReturn(savedUser);
        when(tokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        authService.signup(new SignupRequest("new@example.com", "password123"));

        verify(userRepository).save(any(User.class));
        verify(tokenRepository).save(any());
        verify(mailEventProducer).send(argThat(e ->
                "VERIFY_EMAIL".equals(e.getEmailType()) &&
                "new@example.com".equals(e.getEmail())
        ));
    }

    @Test
    void signup_throwsWhenEmailAlreadyRegistered() {
        when(userRepository.existsByEmail("existing@example.com")).thenReturn(true);

        assertThatThrownBy(() ->
                authService.signup(new SignupRequest("existing@example.com", "password123")))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("already registered");
    }
}
