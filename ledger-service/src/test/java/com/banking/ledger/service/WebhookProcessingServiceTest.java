package com.banking.ledger.service;

import com.banking.common.event.WebhookReceivedEvent;
import com.banking.ledger.client.AccountServiceClient;
import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.TransactionStatus;
import com.banking.ledger.domain.TransactionType;
import com.banking.ledger.entity.Transaction;
import com.banking.ledger.repository.TransactionRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookProcessingServiceTest {

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private AccountServiceClient accountServiceClient;

    @Mock
    private TransactionStateMachine transactionStateMachine;

    @Mock
    private TransactionNotificationProducer transactionNotificationProducer;

    @Mock
    private CallbackService callbackService;

    @Mock
    private AppProperties appProperties;

    @InjectMocks
    private WebhookProcessingService webhookProcessingService;

    private final ObjectMapper objectMapper = new ObjectMapper();

    @BeforeEach
    void setUp() {
        webhookProcessingService = new WebhookProcessingService(
                objectMapper,
                transactionRepository,
                accountServiceClient,
                transactionStateMachine,
                transactionNotificationProducer,
                callbackService,
                appProperties
        );
        when(appProperties.getInternalSecret()).thenReturn("secret");
    }

    @Test
    void process_transferFailure_releasesHoldAndMarksFailed() {
        String referenceId = UUID.randomUUID().toString();
        Transaction transaction = Transaction.builder()
                .id(UUID.randomUUID())
                .idempotencyKey("idem-ext-1")
                .userId(UUID.randomUUID())
                .accountId(UUID.randomUUID())
                .type(TransactionType.TRANSFER_EXTERNAL_OUT)
                .status(TransactionStatus.PROCESSING_EXTERNAL)
                .amount(new BigDecimal("250.00"))
                .currency("INR")
                .metadata(Map.of("userEmail", "u@example.com"))
                .partnerReferenceId(referenceId)
                .build();

        WebhookReceivedEvent event = WebhookReceivedEvent.builder()
                .eventType("TRANSFER_FAILURE")
                .rawPayload("""
                        {
                          "eventType":"TRANSFER_FAILURE",
                          "referenceId":"%s",
                          "status":"FAILED",
                          "fromAccountRef":"a",
                          "toAccountRef":"b",
                          "amount":250.00,
                          "currency":"INR",
                          "callbackUrl":"http://localhost/cb"
                        }
                        """.formatted(referenceId))
                .build();

        when(transactionRepository.findByPartnerReferenceIdAndType(referenceId, TransactionType.TRANSFER_EXTERNAL_OUT))
                .thenReturn(Optional.of(transaction));
        when(transactionStateMachine.transition(eq(transaction), eq(TransactionStatus.FAILED), any()))
                .thenAnswer(invocation -> {
                    transaction.setStatus(TransactionStatus.FAILED);
                    return transaction;
                });

        webhookProcessingService.process(event);

        InOrder inOrder = inOrder(accountServiceClient, transactionStateMachine, transactionNotificationProducer, callbackService);
        inOrder.verify(accountServiceClient).releaseHold(transaction.getAccountId(), transaction.getAmount(), "secret");
        inOrder.verify(transactionStateMachine).appendEvent(eq(transaction), eq(com.banking.ledger.domain.EventType.HOLD_RELEASED), any());
        inOrder.verify(transactionStateMachine).transition(eq(transaction), eq(TransactionStatus.FAILED), any());
        inOrder.verify(transactionNotificationProducer).publish(eq(transaction), eq("u@example.com"));
        inOrder.verify(callbackService).notifyPartner(eq(transaction));

        verify(transactionRepository).findByPartnerReferenceIdAndType(referenceId, TransactionType.TRANSFER_EXTERNAL_OUT);
    }
}

