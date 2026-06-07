package com.banking.ledger.service;

import com.banking.ledger.config.AppProperties;
import com.banking.ledger.domain.TransactionType;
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
    private final AppProperties appProperties;

    /**
     * Sends a partner callback after a transaction reaches terminal state.
     * The callback URL is resolved from the partner registry (config), not from the transaction itself.
     * Retries up to 5× with exponential back-off before giving up.
     */
    @Retryable(
            retryFor = Exception.class,
            maxAttempts = 5,
            backoff = @Backoff(delay = 1000, multiplier = 2.0)
    )
    public void notifyPartner(Transaction transaction) {
        String callbackUrl = resolvePartnerCallbackUrl(transaction);
        if (callbackUrl == null || callbackUrl.isBlank()) {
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
                .uri(callbackUrl)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
    }

    @Recover
    public void recover(Exception ex, Transaction transaction) {
        log.error("Callback delivery failed after retries transactionId={} type={} error={}",
                transaction.getId(), transaction.getType(), ex.getMessage());
    }

    /**
     * Resolves the registered callback URL for the partner associated with this transaction type.
     * TRANSFER_EXTERNAL_OUT/IN → reads partnerCode from transaction.metadata['partnerCode'].
     * If no partnerCode is present the transaction will not send a partner callback (no hardcoded fallback).
     * Other types have no external partner callback.
     */
    private String resolvePartnerCallbackUrl(Transaction transaction) {
        TransactionType type = transaction.getType();
        if (type == TransactionType.TRANSFER_EXTERNAL_OUT || type == TransactionType.TRANSFER_EXTERNAL_IN) {
            // Read partner code from transaction metadata; no hardcoded fallback.
            if (transaction.getMetadata() == null || !transaction.getMetadata().containsKey("partnerCode")) {
                return null;
            }
            Object pc = transaction.getMetadata().get("partnerCode");
            if (!(pc instanceof String)) return null;
            String partnerCode = (String) pc;
            AppProperties.PartnerProperties partner = appProperties.getPartners().get(partnerCode);
            if (partner != null && partner.getCallbackUrl() != null && !partner.getCallbackUrl().isBlank()) {
                return partner.getCallbackUrl();
            }
        }
        return null;
    }
}

