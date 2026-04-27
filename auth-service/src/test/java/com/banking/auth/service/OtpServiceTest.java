package com.banking.auth.service;

import com.banking.auth.config.AppProperties;
import com.banking.auth.entity.AuthProvider;
import com.banking.auth.entity.User;
import com.banking.auth.kafka.MailEventProducer;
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
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class OtpServiceTest {

    @Mock StringRedisTemplate redisTemplate;
    @Mock ValueOperations<String, String> valueOps;
    @Mock UserRepository userRepository;
    @Mock MailEventProducer mailEventProducer;
    @Mock AppProperties appProperties;
    @Mock AppProperties.OtpProperties otpProps;

    @InjectMocks OtpService otpService;

    private User verifiedUser;

    @BeforeEach
    void setUp() {
        verifiedUser = User.builder()
                .id(UUID.randomUUID())
                .email("user@example.com")
                .emailVerified(true)
                .authProvider(AuthProvider.LOCAL)
                .build();

        when(appProperties.getOtp()).thenReturn(otpProps);
        when(otpProps.getExpirySeconds()).thenReturn(600L);
        when(otpProps.getRateLimitWindowSeconds()).thenReturn(900L);
        when(otpProps.getRateLimitMaxRequests()).thenReturn(5);
        when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    @Test
    void generateAndSend_storesHashInRedisAndPublishesEvent() {
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(verifiedUser));
        when(valueOps.increment(anyString())).thenReturn(1L);

        otpService.generateAndSend("user@example.com");

        verify(valueOps).set(eq("otp:" + verifiedUser.getId()), anyString(), any());
        verify(mailEventProducer).send(argThat(e ->
                "OTP_LOGIN".equals(e.getEmailType()) &&
                "user@example.com".equals(e.getEmail())
        ));
    }

    @Test
    void generateAndSend_throwsWhenEmailNotVerified() {
        verifiedUser.setEmailVerified(false);
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(verifiedUser));

        assertThatThrownBy(() -> otpService.generateAndSend("user@example.com"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("not verified");
    }

    @Test
    void generateAndSend_throwsWhenRateLimitExceeded() {
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(verifiedUser));
        when(valueOps.increment(anyString())).thenReturn(6L); // exceeds max of 5

        assertThatThrownBy(() -> otpService.generateAndSend("user@example.com"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Too many OTP requests");
    }

    @Test
    void verify_successConsumesOtpFromRedis() {
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(verifiedUser));

        String realCode = "123456";
        String hash = org.springframework.security.crypto.bcrypt.BCrypt.hashpw(realCode,
                org.springframework.security.crypto.bcrypt.BCrypt.gensalt(4));
        when(valueOps.get("otp:" + verifiedUser.getId())).thenReturn(hash);

        otpService.verify("user@example.com", realCode);

        verify(redisTemplate).delete("otp:" + verifiedUser.getId());
    }

    @Test
    void verify_throwsOnExpiredOtp() {
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(verifiedUser));
        when(valueOps.get(anyString())).thenReturn(null); // expired / not found

        assertThatThrownBy(() -> otpService.verify("user@example.com", "123456"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void verify_throwsOnWrongCode() {
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(verifiedUser));

        String correctHash = org.springframework.security.crypto.bcrypt.BCrypt.hashpw("999999",
                org.springframework.security.crypto.bcrypt.BCrypt.gensalt(4));
        when(valueOps.get(anyString())).thenReturn(correctHash);

        assertThatThrownBy(() -> otpService.verify("user@example.com", "000000"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("Invalid OTP");
    }
}
