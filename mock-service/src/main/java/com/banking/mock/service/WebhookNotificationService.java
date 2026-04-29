package com.banking.mock.service;

import com.banking.mock.config.AppProperties;
import com.banking.mock.dto.request.IncomingTransferRequest;
import com.banking.mock.dto.webhook.DepositCallbackPayload;
import com.banking.mock.dto.webhook.TransferCallbackPayload;
import com.banking.mock.entity.MockSessionStatus;
import com.banking.mock.entity.PaymentSession;
import com.banking.mock.entity.TransferSession;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.UUID;

@Service
public class WebhookNotificationService {

    private static final Logger log = LoggerFactory.getLogger(WebhookNotificationService.class);

    private final RestClient restClient;
    private final HmacSigningService hmacSigningService;
    private final ObjectMapper objectMapper;

    public WebhookNotificationService(AppProperties appProperties,
                                      HmacSigningService hmacSigningService,
                                      ObjectMapper objectMapper) {
        this.restClient = RestClient.builder().baseUrl(appProperties.getGatewayUrl()).build();
        this.hmacSigningService = hmacSigningService;
        this.objectMapper = objectMapper;
    }

    public void sendDepositCallback(PaymentSession session) {
        String status = session.getStatus().name();
        String eventType = session.getStatus() == MockSessionStatus.SUCCESS ? "DEPOSIT_SUCCESS" : "DEPOSIT_FAILURE";
        DepositCallbackPayload payload = new DepositCallbackPayload(
                eventType,
                session.getId(),
                status,
                session.getAmount(),
                session.getCurrency()
        );
        postSignedJson("/webhooks/deposit-callback", payload);
    }

    public void sendTransferCallback(TransferSession session) {
        String eventType = session.getStatus() == MockSessionStatus.SUCCESS ? "TRANSFER_SUCCESS" : "TRANSFER_FAILURE";
        TransferCallbackPayload payload = new TransferCallbackPayload(
                eventType,
                session.getId().toString(),
                session.getStatus().name(),
                session.getFromAccountRef(),
                session.getToAccountRef(),
                session.getAmount(),
                session.getCurrency(),
                session.getCallbackUrl()
        );
        postSignedJson("/webhooks/transfer-callback", payload);
    }

    public void sendIncomingTransferCallback(IncomingTransferRequest request) {
        TransferCallbackPayload payload = new TransferCallbackPayload(
                "INCOMING_TRANSFER",
                request.partnerReferenceId() == null || request.partnerReferenceId().isBlank()
                        ? UUID.randomUUID().toString()
                        : request.partnerReferenceId(),
                MockSessionStatus.SUCCESS.name(),
                "external-bank",
                request.toAccountRef(),
                request.amount(),
                request.currency().toUpperCase(),
                null
        );
        postSignedJson("/webhooks/transfer-callback", payload);
    }

    private void postSignedJson(String path, Object payload) {
        String body = toJson(payload);
        String signature = "sha256=" + hmacSigningService.sign(body);

        try {
            restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Webhook-Signature", signature)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Webhook sent path={} signatureHeaderPresent=true", path);
        } catch (Exception ex) {
            log.error("Webhook delivery failed path={} error={}", path, ex.getMessage());
        }
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize webhook payload", ex);
        }
    }
}

