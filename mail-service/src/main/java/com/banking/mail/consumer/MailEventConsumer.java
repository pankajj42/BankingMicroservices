package com.banking.mail.consumer;

import com.banking.common.event.OtpMailEvent;
import com.banking.mail.service.MailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class MailEventConsumer {

    private final MailService mailService;

    @KafkaListener(topics = "mail.otp", containerFactory = "otpMailKafkaListenerContainerFactory")
    public void consumeOtpMailEvent(OtpMailEvent event, Acknowledgment acknowledgment) {
        log.info("Received mail.otp event type={} email={} userId={}",
                event.getEmailType(), event.getEmail(), event.getUserId());

        switch (event.getEmailType()) {
            case "OTP_LOGIN" -> mailService.sendOtpEmail(event);
            case "VERIFY_EMAIL" -> mailService.sendVerificationEmail(event);
            default -> throw new IllegalArgumentException("Unsupported emailType: " + event.getEmailType());
        }

        // Acknowledge after successful processing to mark message as consumed
        if (acknowledgment != null) {
            acknowledgment.acknowledge();
        }
    }
}

