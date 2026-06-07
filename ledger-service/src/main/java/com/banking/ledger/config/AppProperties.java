package com.banking.ledger.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.HashMap;
import java.util.Map;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String internalSecret;
    private String frontendUrl;
    private AccountServiceProperties accountService = new AccountServiceProperties();
    private MockServiceProperties mockService = new MockServiceProperties();

    /**
     * Partner registry — keyed by partner code (e.g. "mock-bank").
     * Each partner has a pre-configured callback URL; no per-request callbackUrl is accepted.
     */
    private Map<String, PartnerProperties> partners = new HashMap<>();

    @Data
    public static class AccountServiceProperties {
        private String url = "http://localhost:8082";
    }

    @Data
    public static class MockServiceProperties {
        private String url = "http://localhost:8090";
    }

    @Data
    public static class PartnerProperties {
        /** Registered callback URL for this partner. */
        private String callbackUrl;
    }
}

