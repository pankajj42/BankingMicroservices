package com.banking.ledger.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String internalSecret;
    private String frontendUrl;
    private AccountServiceProperties accountService = new AccountServiceProperties();
    private MockServiceProperties mockService = new MockServiceProperties();

    @Data
    public static class AccountServiceProperties {
        private String url = "http://localhost:8082";
    }

    @Data
    public static class MockServiceProperties {
        private String url = "http://localhost:8090";
    }
}

