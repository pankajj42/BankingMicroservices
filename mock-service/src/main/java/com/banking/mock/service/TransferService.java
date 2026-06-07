package com.banking.mock.service;

import com.banking.mock.dto.request.IncomingTransferRequest;
import com.banking.mock.dto.request.InitiateTransferRequest;
import com.banking.mock.dto.response.TransferInitiationResponse;
import com.banking.mock.entity.MockSessionStatus;
import com.banking.mock.entity.TransferSession;
import com.banking.mock.repository.TransferSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class TransferService {

    private final TransferSessionRepository transferSessionRepository;
    private final WebhookNotificationService webhookNotificationService;

    public TransferService(TransferSessionRepository transferSessionRepository,
                           WebhookNotificationService webhookNotificationService) {
        this.transferSessionRepository = transferSessionRepository;
        this.webhookNotificationService = webhookNotificationService;
    }

    /**
     * Creates a PENDING transfer session and returns the referenceId immediately.
     * The session stays PENDING until the mock-bank operator approves or declines it
     * via {@code POST /mock/bank/transfer/{id}/approve|decline}.
     */
    @Transactional
    public TransferInitiationResponse initiateTransfer(InitiateTransferRequest request) {
        TransferSession session = new TransferSession();
        session.setFromAccountRef(request.fromAccountRef());
        session.setToAccountRef(request.toAccountRef());
        session.setAmount(request.amount());
        session.setCurrency(request.currency().toUpperCase(Locale.ROOT));
        session.setStatus(MockSessionStatus.PENDING);

        TransferSession saved = transferSessionRepository.save(session);
        return new TransferInitiationResponse(saved.getId(), saved.getStatus().name());
    }

    public void sendIncomingTransfer(IncomingTransferRequest request) {
        webhookNotificationService.sendIncomingTransferCallback(request);
    }
}

