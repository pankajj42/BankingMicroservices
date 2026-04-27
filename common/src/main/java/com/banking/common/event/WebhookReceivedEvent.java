package com.banking.common.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookReceivedEvent {

    private String webhookEventId;
    /** MOCK_PAYMENT_GATEWAY | MOCK_EXTERNAL_BANK */
    private String source;
    /** DEPOSIT_SUCCESS | TRANSFER_SUCCESS | TRANSFER_FAILURE | INCOMING_TRANSFER */
    private String eventType;
    private String rawPayload;
}
