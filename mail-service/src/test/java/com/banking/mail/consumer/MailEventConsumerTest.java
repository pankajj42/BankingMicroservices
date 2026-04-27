package com.banking.mail.consumer;

import com.banking.common.event.OtpMailEvent;
import com.banking.mail.service.MailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MailEventConsumerTest {

    @Mock
    private MailService mailService;

    @InjectMocks
    private MailEventConsumer consumer;

    @Test
    void consumeOtpMailEvent_routesOtpLogin() {
        OtpMailEvent event = OtpMailEvent.builder()
                .email("user@example.com")
                .emailType("OTP_LOGIN")
                .otpCode("123456")
                .build();

        consumer.consumeOtpMailEvent(event);

        verify(mailService).sendOtpEmail(event);
    }

    @Test
    void consumeOtpMailEvent_routesVerifyEmail() {
        OtpMailEvent event = OtpMailEvent.builder()
                .email("user@example.com")
                .emailType("VERIFY_EMAIL")
                .verificationLink("http://localhost:8081/auth/verify-email?token=t")
                .build();

        consumer.consumeOtpMailEvent(event);

        verify(mailService).sendVerificationEmail(event);
    }

    @Test
    void consumeOtpMailEvent_throwsOnUnsupportedEmailType() {
        OtpMailEvent event = OtpMailEvent.builder()
                .email("user@example.com")
                .emailType("SOMETHING_ELSE")
                .build();

        assertThrows(IllegalArgumentException.class, () -> consumer.consumeOtpMailEvent(event));
    }
}

