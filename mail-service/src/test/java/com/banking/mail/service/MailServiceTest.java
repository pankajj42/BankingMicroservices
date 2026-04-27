package com.banking.mail.service;

import com.banking.common.event.OtpMailEvent;
import com.banking.common.event.TransactionNotificationEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.thymeleaf.spring6.SpringTemplateEngine;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MailServiceTest {

    @Mock
    private MailDeliveryClient mailDeliveryClient;

    @Mock
    private SpringTemplateEngine templateEngine;

    private MailService mailService;

    @BeforeEach
    void setUp() {
        mailService = new MailService(mailDeliveryClient, templateEngine);
    }

    @Test
    void sendOtpEmail_delegatesToDeliveryClient() {
        when(templateEngine.process(eq("otp-email"), any())).thenReturn("<html>otp</html>");

        OtpMailEvent event = OtpMailEvent.builder()
                .email("user@example.com")
                .otpCode("123456")
                .expiresAt(Instant.now().plusSeconds(600))
                .build();

        mailService.sendOtpEmail(event);

        ArgumentCaptor<MailMessage> messageCaptor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailDeliveryClient).send(messageCaptor.capture());
        assertEquals("user@example.com", messageCaptor.getValue().to());
        assertEquals("Your Banking OTP", messageCaptor.getValue().subject());
        assertEquals("<html>otp</html>", messageCaptor.getValue().htmlBody());
    }

    @Test
    void sendVerificationEmail_delegatesToDeliveryClient() {
        when(templateEngine.process(eq("verify-email"), any())).thenReturn("<html>verify</html>");

        OtpMailEvent event = OtpMailEvent.builder()
                .email("user@example.com")
                .verificationLink("http://localhost:8081/auth/verify-email?token=t")
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        mailService.sendVerificationEmail(event);

        ArgumentCaptor<MailMessage> messageCaptor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailDeliveryClient).send(messageCaptor.capture());
        assertEquals("Verify your banking account", messageCaptor.getValue().subject());
        assertEquals("<html>verify</html>", messageCaptor.getValue().htmlBody());
    }

    @Test
    void sendTransactionEmail_delegatesToDeliveryClient() {
        when(templateEngine.process(eq("transaction-notification"), any())).thenReturn("<html>txn</html>");

        TransactionNotificationEvent event = TransactionNotificationEvent.builder()
                .email("user@example.com")
                .transactionId("txn-100")
                .type("DEPOSIT")
                .amount("10.00")
                .currency("USD")
                .status("COMPLETED")
                .timestamp(Instant.now())
                .build();

        mailService.sendTransactionEmail(event);

        ArgumentCaptor<MailMessage> messageCaptor = ArgumentCaptor.forClass(MailMessage.class);
        verify(mailDeliveryClient).send(messageCaptor.capture());
        assertEquals("Transaction update", messageCaptor.getValue().subject());
        assertEquals("<html>txn</html>", messageCaptor.getValue().htmlBody());
    }
}
