package com.banking.mock.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app")
public class AppProperties {

    private String gatewayUrl = "http://localhost:8080";
    private String publicBaseUrl = "http://localhost:8090";
    private String webhookHmacSecret = "dev-webhook-secret";
    private TransferProperties transfer = new TransferProperties();

    public String getGatewayUrl() {
        return gatewayUrl;
    }

    public void setGatewayUrl(String gatewayUrl) {
        this.gatewayUrl = gatewayUrl;
    }

    public String getPublicBaseUrl() {
        return publicBaseUrl;
    }

    public void setPublicBaseUrl(String publicBaseUrl) {
        this.publicBaseUrl = publicBaseUrl;
    }

    public String getWebhookHmacSecret() {
        return webhookHmacSecret;
    }

    public void setWebhookHmacSecret(String webhookHmacSecret) {
        this.webhookHmacSecret = webhookHmacSecret;
    }

    public TransferProperties getTransfer() {
        return transfer;
    }

    public void setTransfer(TransferProperties transfer) {
        this.transfer = transfer;
    }

    public static class TransferProperties {
        private long minDelayMs = 3000;
        private long maxDelayMs = 5000;
        private double successProbability = 1.0;

        public long getMinDelayMs() {
            return minDelayMs;
        }

        public void setMinDelayMs(long minDelayMs) {
            this.minDelayMs = minDelayMs;
        }

        public long getMaxDelayMs() {
            return maxDelayMs;
        }

        public void setMaxDelayMs(long maxDelayMs) {
            this.maxDelayMs = maxDelayMs;
        }

        public double getSuccessProbability() {
            return successProbability;
        }

        public void setSuccessProbability(double successProbability) {
            this.successProbability = successProbability;
        }
    }
}

