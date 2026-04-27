package com.banking.mail.service;

import com.banking.common.event.OtpMailEvent;
import com.banking.common.event.TransactionNotificationEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;

@Service
@RequiredArgsConstructor
public class MailService {

    private final MailDeliveryClient mailDeliveryClient;
    private final SpringTemplateEngine templateEngine;

    public void sendOtpEmail(OtpMailEvent event) {
        Context context = new Context();
        context.setVariable("otpCode", event.getOtpCode());
        context.setVariable("expiresAt", event.getExpiresAt());
        String html = templateEngine.process("otp-email", context);
        sendHtml(event.getEmail(), "Your Banking OTP", html);
    }

    public void sendVerificationEmail(OtpMailEvent event) {
        Context context = new Context();
        context.setVariable("verificationLink", event.getVerificationLink());
        context.setVariable("expiresAt", event.getExpiresAt());
        String html = templateEngine.process("verify-email", context);
        sendHtml(event.getEmail(), "Verify your banking account", html);
    }

    public void sendTransactionEmail(TransactionNotificationEvent event) {
        Context context = new Context();
        context.setVariable("transactionId", event.getTransactionId());
        context.setVariable("type", event.getType());
        context.setVariable("amount", event.getAmount());
        context.setVariable("currency", event.getCurrency());
        context.setVariable("status", event.getStatus());
        context.setVariable("timestamp", event.getTimestamp());
        String html = templateEngine.process("transaction-notification", context);
        sendHtml(event.getEmail(), "Transaction update", html);
    }

    private void sendHtml(String to, String subject, String htmlBody) {
        mailDeliveryClient.send(new MailMessage(to, subject, htmlBody));
    }
}

