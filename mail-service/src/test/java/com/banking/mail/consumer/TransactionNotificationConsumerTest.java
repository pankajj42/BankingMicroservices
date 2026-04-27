package com.banking.mail.consumer;

import com.banking.common.event.TransactionNotificationEvent;
import com.banking.mail.service.MailService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class TransactionNotificationConsumerTest {

    @Mock
    private MailService mailService;

    @InjectMocks
    private TransactionNotificationConsumer consumer;

    @Test
    void consumeTransactionNotification_delegatesToMailService() {
        TransactionNotificationEvent event = TransactionNotificationEvent.builder()
                .email("user@example.com")
                .transactionId("txn-1")
                .status("COMPLETED")
                .build();

        consumer.consumeTransactionNotification(event);

        verify(mailService).sendTransactionEmail(event);
    }
}

