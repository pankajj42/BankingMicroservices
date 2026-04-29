package com.banking.mock.service;

import com.banking.common.exception.ResourceNotFoundException;
import com.banking.mock.config.AppProperties;
import com.banking.mock.dto.request.CreatePaymentSessionRequest;
import com.banking.mock.dto.response.CreatePaymentSessionResponse;
import com.banking.mock.entity.MockSessionStatus;
import com.banking.mock.entity.PaymentSession;
import com.banking.mock.repository.PaymentSessionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Locale;
import java.util.UUID;

@Service
public class PaymentService {

    private final PaymentSessionRepository paymentSessionRepository;
    private final WebhookNotificationService webhookNotificationService;
    private final String publicBaseUrl;

    public PaymentService(PaymentSessionRepository paymentSessionRepository,
                          WebhookNotificationService webhookNotificationService,
                          AppProperties appProperties) {
        this.paymentSessionRepository = paymentSessionRepository;
        this.webhookNotificationService = webhookNotificationService;
        this.publicBaseUrl = appProperties.getPublicBaseUrl();
    }

    @Transactional
    public CreatePaymentSessionResponse createSession(CreatePaymentSessionRequest request) {
        PaymentSession session = new PaymentSession();
        session.setAmount(request.amount());
        session.setCurrency(request.currency().toUpperCase(Locale.ROOT));
        session.setReturnUrl(request.returnUrl());
        session.setStatus(MockSessionStatus.PENDING);

        PaymentSession saved = paymentSessionRepository.save(session);
        String paymentUrl = UriComponentsBuilder.fromUriString(publicBaseUrl)
                .path("/mock/payment/{id}")
                .buildAndExpand(saved.getId())
                .toUriString();

        return new CreatePaymentSessionResponse(saved.getId(), paymentUrl, saved.getStatus().name());
    }

    @Transactional(readOnly = true)
    public PaymentSession getSession(UUID sessionId) {
        return paymentSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment session not found: " + sessionId));
    }

    @Transactional
    public String completeSession(UUID sessionId, MockSessionStatus finalStatus) {
        PaymentSession session = getSession(sessionId);

        if (session.getStatus() == MockSessionStatus.PENDING) {
            session.setStatus(finalStatus);
            paymentSessionRepository.save(session);
            webhookNotificationService.sendDepositCallback(session);
        }

        return buildReturnUrl(session);
    }

    private String buildReturnUrl(PaymentSession session) {
        return UriComponentsBuilder.fromUriString(session.getReturnUrl())
                .queryParam("status", session.getStatus().name().toLowerCase(Locale.ROOT))
                .queryParam("sessionId", session.getId())
                .build()
                .toUriString();
    }
}

