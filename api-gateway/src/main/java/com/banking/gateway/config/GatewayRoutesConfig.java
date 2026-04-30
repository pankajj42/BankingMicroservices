package com.banking.gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.ratelimit.KeyResolver;
import org.springframework.cloud.gateway.filter.ratelimit.RedisRateLimiter;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GatewayRoutesConfig {

    @Bean
    public RouteLocator gatewayRoutes(
            RouteLocatorBuilder builder,
            RedisRateLimiter redisRateLimiter,
            KeyResolver userKeyResolver,
            @Value("${AUTH_SERVICE_URL:http://localhost:8081}") String authServiceUrl,
            @Value("${ACCOUNT_SERVICE_URL:http://localhost:8082}") String accountServiceUrl,
            @Value("${LEDGER_SERVICE_URL:http://localhost:8083}") String ledgerServiceUrl,
            @Value("${WEBHOOK_SERVICE_URL:http://localhost:8085}") String webhookServiceUrl
    ) {
        return builder.routes()
                .route("auth-service", r -> r.path("/auth/**").uri(authServiceUrl))
                .route("jwks", r -> r.path("/.well-known/jwks.json").uri(authServiceUrl))
                .route("account-me", r -> r.path("/accounts/me")
                        .filters(f -> f.requestRateLimiter(config -> {
                            config.setRateLimiter(redisRateLimiter);
                            config.setKeyResolver(userKeyResolver);
                        }))
                        .uri(accountServiceUrl))
                .route("ledger-transactions", r -> r.path("/transactions/**")
                        .filters(f -> f.requestRateLimiter(config -> {
                            config.setRateLimiter(redisRateLimiter);
                            config.setKeyResolver(userKeyResolver);
                        }))
                        .uri(ledgerServiceUrl))
                .route("webhook-service", r -> r.path("/webhooks/**").uri(webhookServiceUrl))
                .build();
    }
}

