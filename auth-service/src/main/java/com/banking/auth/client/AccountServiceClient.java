package com.banking.auth.client;

import com.banking.auth.config.AppProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Map;
import java.util.UUID;

@Slf4j
@Component
public class AccountServiceClient {

    private final RestClient restClient;

    public AccountServiceClient(AppProperties appProperties) {
        this.restClient = RestClient.builder()
                .baseUrl(appProperties.getAccountService().getUrl())
                .defaultHeader("X-Internal-Secret", appProperties.getInternalSecret())
                .build();
    }

    /**
     * Provisions a new account for the given user.
     * Fails gracefully — account-service may not be up in early development phases.
     */
    public void createAccount(UUID userId) {
        try {
            restClient.post()
                    .uri("/internal/accounts")
                    .body(Map.of("userId", userId.toString()))
                    .retrieve()
                    .toBodilessEntity();
            log.info("Account provisioned for userId={}", userId);
        } catch (RestClientException ex) {
            log.error("Failed to provision account for userId={} — account-service unavailable: {}",
                    userId, ex.getMessage());
        }
    }
}

