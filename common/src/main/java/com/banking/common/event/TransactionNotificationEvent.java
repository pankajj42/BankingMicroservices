package com.banking.common.event;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TransactionNotificationEvent {

    private String userId;
    private String email;
    private String transactionId;
    private String type;
    private String amount;
    private String currency;
    private String status;
    private Instant timestamp;
}
