package com.banking.auth.service;

import com.banking.auth.config.AppProperties;
import com.banking.auth.entity.User;
import com.banking.auth.kafka.MailEventProducer;
import com.banking.auth.repository.UserRepository;
import com.banking.common.event.OtpMailEvent;
import com.banking.common.exception.BusinessException;
import com.banking.common.exception.ResourceNotFoundException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.crypto.bcrypt.BCrypt;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;

@Slf4j
@Service
@RequiredArgsConstructor
public class OtpService {

    private static final String OTP_KEY_PREFIX       = "otp:";
    private static final String OTP_RATE_KEY_PREFIX  = "otp_rate:";

    private final StringRedisTemplate redisTemplate;
    private final UserRepository userRepository;
    private final MailEventProducer mailEventProducer;
    private final AppProperties appProperties;

    /** Generates a 6-digit OTP, stores BCrypt hash in Redis, publishes mail event. */
    public void generateAndSend(String email) {
        User user = userRepository.findByEmail(email).orElse(null);
        if (user == null) {
            // Avoid account enumeration via login-initiate responses.
            log.info("OTP requested for unknown email={}", email);
            return;
        }

        if (!user.isEmailVerified()) {
            throw new BusinessException("Email not verified. Please verify your email before logging in.");
        }

        enforceRateLimit(user.getId().toString());

        // Generate 6-digit code (left-padded with zeros)
        String code = String.format("%06d", new SecureRandom().nextInt(1_000_000));
        String hash = BCrypt.hashpw(code, BCrypt.gensalt(10));

        AppProperties.OtpProperties otpConfig = appProperties.getOtp();
        Duration expiry = Duration.ofSeconds(otpConfig.getExpirySeconds());

        // Store hash in Redis — overwrites any previous OTP for this user
        redisTemplate.opsForValue().set(OTP_KEY_PREFIX + user.getId(), hash, expiry);

        // Publish mail event (actual code sent to user, hash stays server-side)
        OtpMailEvent event = OtpMailEvent.builder()
                .userId(user.getId().toString())
                .email(email)
                .emailType("OTP_LOGIN")
                .otpCode(code)
                .expiresAt(Instant.now().plus(expiry))
                .build();

        mailEventProducer.send(event);
        log.info("OTP generated for userId={}", user.getId());
    }

    /** Verifies the submitted OTP against the Redis-stored hash. Consumes on success. */
    public void verify(String email, String inputCode) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("No account found for that email"));

        String key = OTP_KEY_PREFIX + user.getId();
        String storedHash = redisTemplate.opsForValue().get(key);

        if (storedHash == null) {
            throw new BusinessException("OTP has expired or was not requested");
        }

        if (!BCrypt.checkpw(inputCode, storedHash)) {
            throw new BusinessException("Invalid OTP code");
        }

        // Consume the OTP — one-time use
        redisTemplate.delete(key);
        log.info("OTP verified for userId={}", user.getId());
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private void enforceRateLimit(String userId) {
        AppProperties.OtpProperties otpConfig = appProperties.getOtp();
        String rateKey = OTP_RATE_KEY_PREFIX + userId;

        Long count = redisTemplate.opsForValue().increment(rateKey);

        if (count == 1) {
            // First request in this window — set the expiry
            redisTemplate.expire(rateKey, Duration.ofSeconds(otpConfig.getRateLimitWindowSeconds()));
        }

        if (count > otpConfig.getRateLimitMaxRequests()) {
            throw new BusinessException(
                    "Too many OTP requests. Please wait before requesting another.");
        }
    }
}

