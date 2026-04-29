package com.banking.ledger.service;

import com.banking.common.event.TransactionNotificationEvent;
import com.banking.ledger.entity.Transaction;
import lombok.RequiredArgsConstructor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
@RequiredArgsConstructor
public class TransactionNotificationProducer {

    private final KafkaTemplate<String, TransactionNotificationEvent> kafkaTemplate;

    public void publish(Transaction transaction, String email) {
        TransactionNotificationEvent event = TransactionNotificationEvent.builder()
                .userId(transaction.getUserId().toString())
                .email(email == null ? "" : email)
                .transactionId(transaction.getId().toString())
                .type(transaction.getType().name())
                .amount(transaction.getAmount().toPlainString())
                .currency(transaction.getCurrency())
                .status(transaction.getStatus().name())
                .timestamp(Instant.now())
                .build();

        kafkaTemplate.send("mail.transaction-notification", event);
    }
}

