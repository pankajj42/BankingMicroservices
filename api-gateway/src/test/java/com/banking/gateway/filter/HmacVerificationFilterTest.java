package com.banking.gateway.filter;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.assertj.core.api.Assertions.assertThat;

class HmacVerificationFilterTest {

    @Test
    void shouldAllowWebhookWithValidSignature() {
        String secret = "test-secret";
        String payload = "{\"event\":\"ok\"}";
        String signature = hmacSha256(secret, payload.getBytes(StandardCharsets.UTF_8));

        HmacVerificationFilter filter = new HmacVerificationFilter(secret);
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        MockServerHttpRequest request = MockServerHttpRequest.post("/webhooks/deposit-callback")
                .header("X-Webhook-Signature", signature)
                .body(payload);
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return DataBufferUtils.join(ex.getRequest().getBody()).then();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isTrue();
        assertThat(exchange.getResponse().getStatusCode()).isNull();
    }

    @Test
    void shouldRejectWebhookWithMissingSignature() {
        HmacVerificationFilter filter = new HmacVerificationFilter("test-secret");
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        MockServerHttpRequest request = MockServerHttpRequest.post("/webhooks/transfer-callback")
                .body("{}");
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void shouldRejectWebhookWithTamperedPayload() {
        String secret = "test-secret";
        String originalPayload = "{\"event\":\"ok\"}";
        String tamperedPayload = "{\"event\":\"tampered\"}";
        String signature = hmacSha256(secret, originalPayload.getBytes(StandardCharsets.UTF_8));

        HmacVerificationFilter filter = new HmacVerificationFilter(secret);
        AtomicBoolean chainCalled = new AtomicBoolean(false);

        MockServerHttpRequest request = MockServerHttpRequest.post("/webhooks/deposit-callback")
                .header("X-Webhook-Signature", signature)
                .body(tamperedPayload);
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        GatewayFilterChain chain = ex -> {
            chainCalled.set(true);
            return Mono.empty();
        };

        filter.filter(exchange, chain).block();

        assertThat(chainCalled).isFalse();
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    private static String hmacSha256(String secret, byte[] payload) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload);
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}

