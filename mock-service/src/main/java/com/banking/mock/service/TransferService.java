package com.banking.mock.service;

import com.banking.common.exception.BusinessException;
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
    private final TransferAsyncProcessor transferAsyncProcessor;

    public TransferService(TransferSessionRepository transferSessionRepository,
                           WebhookNotificationService webhookNotificationService,
                           TransferAsyncProcessor transferAsyncProcessor) {
        this.transferSessionRepository = transferSessionRepository;
        this.webhookNotificationService = webhookNotificationService;
        this.transferAsyncProcessor = transferAsyncProcessor;
    }

    @Transactional
    public TransferInitiationResponse initiateTransfer(InitiateTransferRequest request) {
        validateForcedStatus(request.forcedStatus());

        TransferSession session = new TransferSession();
        session.setFromAccountRef(request.fromAccountRef());
        session.setToAccountRef(request.toAccountRef());
        session.setAmount(request.amount());
        session.setCurrency(request.currency().toUpperCase(Locale.ROOT));
        session.setCallbackUrl(request.callbackUrl());
        session.setForcedStatus(request.forcedStatus());
        session.setStatus(MockSessionStatus.PENDING);

        TransferSession saved = transferSessionRepository.save(session);
        transferAsyncProcessor.processTransferAsync(saved.getId());
        return new TransferInitiationResponse(saved.getId(), saved.getStatus().name());
    }

    public void sendIncomingTransfer(IncomingTransferRequest request) {
        webhookNotificationService.sendIncomingTransferCallback(request);
    }

    private void validateForcedStatus(MockSessionStatus forcedStatus) {
        if (forcedStatus == MockSessionStatus.PENDING) {
            throw new BusinessException("forcedStatus only supports SUCCESS or FAILED");
        }
    }
}

