package com.banking.webhook.controller;

import com.banking.common.dto.ApiResponse;
import com.banking.webhook.service.WebhookIngestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private static final String SOURCE_MOCK_PAYMENT_GATEWAY = "MOCK_PAYMENT_GATEWAY";
    private static final String SOURCE_MOCK_EXTERNAL_BANK = "MOCK_EXTERNAL_BANK";

    private final WebhookIngestionService webhookIngestionService;

    @PostMapping("/deposit-callback")
    public ResponseEntity<ApiResponse<Void>> depositCallback(
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestBody String rawPayload
    ) {
        webhookIngestionService.ingest(SOURCE_MOCK_PAYMENT_GATEWAY, rawPayload, signature);
        return ResponseEntity.ok(ApiResponse.ok("Webhook accepted", null));
    }

    @PostMapping("/transfer-callback")
    public ResponseEntity<ApiResponse<Void>> transferCallback(
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestBody String rawPayload
    ) {
        webhookIngestionService.ingest(SOURCE_MOCK_EXTERNAL_BANK, rawPayload, signature);
        return ResponseEntity.ok(ApiResponse.ok("Webhook accepted", null));
    }
}

