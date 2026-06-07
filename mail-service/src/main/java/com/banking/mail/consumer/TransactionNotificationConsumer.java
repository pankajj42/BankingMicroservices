package com.banking.mail.consumer;

import com.banking.common.event.TransactionNotificationEvent;
import com.banking.mail.service.MailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

@Component
@Slf4j
@RequiredArgsConstructor
public class TransactionNotificationConsumer {

    private final MailService mailService;

    @KafkaListener(topics = "mail.transaction-notification",
            containerFactory = "transactionMailKafkaListenerContainerFactory")
    public void consumeTransactionNotification(TransactionNotificationEvent event, Acknowledgment acknowledgment) {
        log.info("Received transaction-notification for txnId={} email={} status={}",
                event.getTransactionId(), event.getEmail(), event.getStatus());
        mailService.sendTransactionEmail(event);

        // Acknowledge after successful processing to mark message as consumed
        if (acknowledgment != null) {
            acknowledgment.acknowledge();
        }
    }
}

