package com.banking.gateway.filter;

import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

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
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}

