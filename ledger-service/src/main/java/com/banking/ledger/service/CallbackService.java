package com.banking.ledger.service;

import com.banking.ledger.dto.callback.PartnerCallbackPayload;
import com.banking.ledger.entity.Transaction;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Recover;
import org.springframework.retry.annotation.Retryable;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

@Service
@RequiredArgsConstructor
public class CallbackService {

    private static final Logger log = LoggerFactory.getLogger(CallbackService.class);

    private final RestClient.Builder restClientBuilder;

    @Retryable(
            retryFor = Exception.class,
            maxAttempts = 5,
            backoff = @Backoff(delay = 1000, multiplier = 2.0)
    )
    public void notifyPartner(Transaction transaction) {
        if (transaction.getCallbackUrl() == null || transaction.getCallbackUrl().isBlank()) {
            return;
        }

        PartnerCallbackPayload payload = new PartnerCallbackPayload(
                transaction.getId(),
                transaction.getType().name(),
                transaction.getStatus().name(),
                transaction.getAmount(),
                transaction.getCurrency(),
                transaction.getPartnerReferenceId()
        );

        restClientBuilder.build()
                .post()
                .uri(transaction.getCallbackUrl())
                .body(payload)
                .retrieve()
                .toBodilessEntity();
    }

    @Recover
    public void recover(Exception ex, Transaction transaction) {
        log.error("Callback delivery failed after retries transactionId={} callbackUrl={} error={}",
                transaction.getId(), transaction.getCallbackUrl(), ex.getMessage());
    }
}

