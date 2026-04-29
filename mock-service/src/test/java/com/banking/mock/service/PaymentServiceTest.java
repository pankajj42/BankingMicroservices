package com.banking.mock.service;

import com.banking.mock.config.AppProperties;
import com.banking.mock.dto.request.CreatePaymentSessionRequest;
import com.banking.mock.dto.response.CreatePaymentSessionResponse;
import com.banking.mock.entity.MockSessionStatus;
import com.banking.mock.entity.PaymentSession;
import com.banking.mock.repository.PaymentSessionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock
    private PaymentSessionRepository paymentSessionRepository;

    @Mock
    private WebhookNotificationService webhookNotificationService;

    @Test
    void shouldCreatePaymentSessionWithPublicPaymentUrl() {
        AppProperties appProperties = new AppProperties();
        appProperties.setPublicBaseUrl("http://localhost:8090");

        PaymentService paymentService = new PaymentService(paymentSessionRepository, webhookNotificationService, appProperties);

        UUID sessionId = UUID.randomUUID();
        when(paymentSessionRepository.save(any(PaymentSession.class))).thenAnswer(invocation -> {
            PaymentSession session = invocation.getArgument(0);
            session.setId(sessionId);
            return session;
        });

        CreatePaymentSessionRequest request = new CreatePaymentSessionRequest(
                new BigDecimal("123.45"),
                "inr",
                "http://localhost:3000/deposit/return"
        );

        CreatePaymentSessionResponse response = paymentService.createSession(request);

        assertThat(response.sessionId()).isEqualTo(sessionId);
        assertThat(response.paymentUrl()).isEqualTo("http://localhost:8090/mock/payment/" + sessionId);
        assertThat(response.status()).isEqualTo("PENDING");
    }

    @Test
    void shouldFinalizePaymentAndTriggerWebhook() {
        AppProperties appProperties = new AppProperties();
        appProperties.setPublicBaseUrl("http://localhost:8090");

        PaymentService paymentService = new PaymentService(paymentSessionRepository, webhookNotificationService, appProperties);

        UUID sessionId = UUID.randomUUID();
        PaymentSession session = new PaymentSession();
        session.setId(sessionId);
        session.setAmount(new BigDecimal("50.00"));
        session.setCurrency("INR");
        session.setReturnUrl("http://localhost:3000/deposit/return");
        session.setStatus(MockSessionStatus.PENDING);

        when(paymentSessionRepository.findById(sessionId)).thenReturn(Optional.of(session));
        when(paymentSessionRepository.save(any(PaymentSession.class))).thenAnswer(invocation -> invocation.getArgument(0));

        String returnUrl = paymentService.completeSession(sessionId, MockSessionStatus.SUCCESS);

        assertThat(returnUrl).contains("status=success").contains("sessionId=" + sessionId);

        ArgumentCaptor<PaymentSession> captor = ArgumentCaptor.forClass(PaymentSession.class);
        verify(webhookNotificationService).sendDepositCallback(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(MockSessionStatus.SUCCESS);
    }
}

