package com.banking.mock.service;

import com.banking.common.exception.BusinessException;
import com.banking.common.exception.ResourceNotFoundException;
import com.banking.mock.dto.response.TransferSessionResponse;
import com.banking.mock.entity.MockSessionStatus;
import com.banking.mock.entity.TransferSession;
import com.banking.mock.repository.TransferSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class TransferApprovalService {

    private final TransferSessionRepository transferSessionRepository;
    private final WebhookNotificationService webhookNotificationService;

    public TransferApprovalService(TransferSessionRepository transferSessionRepository,
                                   WebhookNotificationService webhookNotificationService) {
        this.transferSessionRepository = transferSessionRepository;
        this.webhookNotificationService = webhookNotificationService;
    }

    @Transactional(readOnly = true)
    public List<TransferSessionResponse> listPending() {
        return transferSessionRepository.findByStatusOrderByCreatedAtAsc(MockSessionStatus.PENDING)
                .stream()
                .map(TransferSessionResponse::from)
                .collect(Collectors.toList());
    }

    /**
     * Approves a PENDING transfer: sets status → SUCCESS, fires TRANSFER_SUCCESS webhook to gateway.
     */
    @Transactional
    public TransferSessionResponse approve(UUID sessionId) {
        TransferSession session = findPending(sessionId);
        session.setStatus(MockSessionStatus.SUCCESS);
        transferSessionRepository.save(session);
        webhookNotificationService.sendTransferCallback(session);
        return TransferSessionResponse.from(session);
    }

    /**
     * Declines a PENDING transfer: sets status → FAILED, fires TRANSFER_FAILURE webhook to gateway.
     */
    @Transactional
    public TransferSessionResponse decline(UUID sessionId) {
        TransferSession session = findPending(sessionId);
        session.setStatus(MockSessionStatus.FAILED);
        transferSessionRepository.save(session);
        webhookNotificationService.sendTransferCallback(session);
        return TransferSessionResponse.from(session);
    }

    private TransferSession findPending(UUID sessionId) {
        TransferSession session = transferSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Transfer session not found: " + sessionId));
        if (session.getStatus() != MockSessionStatus.PENDING) {
            throw new BusinessException("Transfer session is not PENDING (current status: " + session.getStatus() + ")");
        }
        return session;
    }
}

