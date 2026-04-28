package com.banking.auth.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Data
@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private JwtProperties jwt = new JwtProperties();
    private AccountServiceProperties accountService = new AccountServiceProperties();
    private OtpProperties otp = new OtpProperties();
    private String baseUrl;
    private String frontendUrl;
    private String internalSecret;

    @Data
    public static class JwtProperties {
        private String privateKeyPath;
        private String publicKeyPath;
        private long expirySeconds = 3600;
        private String issuer = "banking-app";
    }

    @Data
    public static class AccountServiceProperties {
        private String url;
        private int retryMaxAttempts = 3;
        private long retryInitialBackoffMs = 200;
        private double retryMultiplier = 2.0;
    }

    @Data
    public static class OtpProperties {
        private long expirySeconds = 600;
        private long rateLimitWindowSeconds = 900;
        private int rateLimitMaxRequests = 5;
    }
}

