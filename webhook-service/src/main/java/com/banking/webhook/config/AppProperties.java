package com.banking.webhook.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private OutboxProperties outbox = new OutboxProperties();

    @Data
    public static class OutboxProperties {
        private int batchSize = 100;
        private long fixedDelayMs = 5000;
        private int maxRetryCount = 10;
    }
}

