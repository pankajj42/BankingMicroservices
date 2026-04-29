package com.banking.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

/**
 * ✅ Auth Header Enrichment Filter
 *
 * Runs AFTER JWT validation to extract claims and add them as headers.
 * Order is critical to prevent header spoofing:
 *
 * Filter order:
 * 1. HIGHEST_PRECEDENCE (SanitizationFilter) - strips external headers
 * 2. HIGHEST_PRECEDENCE + 10 (JWT Resource Server Filter) - validates token
 * 3. HIGHEST_PRECEDENCE + 20 (this) - extracts claims and enriches headers
 *
 * This ensures:
 * - External X-User-Id headers are removed
 * - JWT is validated
 * - Only JWT-derived identity is added
 * - Services receive correct, validation identity
 */
@Component
public class AuthHeaderEnrichmentFilter implements GlobalFilter, Ordered {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return exchange.getPrincipal()
                .cast(JwtAuthenticationToken.class)
                .flatMap(jwtToken -> {
                    String userId = jwtToken.getToken().getSubject();
                    String email = jwtToken.getToken().getClaimAsString("email");

                    ServerHttpRequest mutatedRequest = exchange.getRequest().mutate().headers(headers -> {
                        if (userId != null && !userId.isBlank()) {
                            headers.set("X-User-Id", userId);
                        }
                        if (email != null && !email.isBlank()) {
                            headers.set("X-User-Email", email);
                        }
                    }).build();

                    return chain.filter(exchange.mutate().request(mutatedRequest).build());
                })
                .onErrorResume(ClassCastException.class, ex -> chain.filter(exchange))
                .switchIfEmpty(chain.filter(exchange));
    }

    @Override
    public int getOrder() {
        // Must run AFTER JWT validation (HIGHEST_PRECEDENCE + 10)
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}

