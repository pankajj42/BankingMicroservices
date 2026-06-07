package com.banking.mock.service;

import com.banking.mock.dto.request.InitiateTransferRequest;
import com.banking.mock.entity.TransferSession;
import com.banking.mock.repository.TransferSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private TransferSessionRepository transferSessionRepository;

    @Mock
    private WebhookNotificationService webhookNotificationService;

    @Test
    void shouldCreatePendingTransferSession() {
        TransferService transferService = new TransferService(
                transferSessionRepository,
                webhookNotificationService
        );

        UUID referenceId = UUID.randomUUID();
        when(transferSessionRepository.save(any(TransferSession.class))).thenAnswer(invocation -> {
            TransferSession session = invocation.getArgument(0);
            session.setId(referenceId);
            return session;
        });

        InitiateTransferRequest request = new InitiateTransferRequest(
                "from-1",
                "to-1",
                new BigDecimal("100.00"),
                "INR"
        );

        var response = transferService.initiateTransfer(request);

        assertThat(response.referenceId()).isEqualTo(referenceId);
        assertThat(response.status()).isEqualTo("PENDING");

        // No webhook should be fired at initiation — user must approve/decline
        verify(webhookNotificationService, org.mockito.Mockito.never())
                .sendTransferCallback(any(TransferSession.class));
    }
}

