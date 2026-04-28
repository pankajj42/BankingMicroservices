package com.banking.gateway.filter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

@Component
public class LoggingFilter implements GlobalFilter, Ordered {

    private static final Logger log = LoggerFactory.getLogger(LoggingFilter.class);

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        return chain.filter(exchange)
                .doFinally(signal -> {
                    long startedAt = exchange.getAttributeOrDefault(CorrelationIdFilter.START_TIME_ATTR, System.nanoTime());
                    long durationMs = Math.max(0, (System.nanoTime() - startedAt) / 1_000_000);
                    HttpStatusCode statusCode = exchange.getResponse().getStatusCode();
                    int status = statusCode == null ? 0 : statusCode.value();

                    String correlationId = exchange.getRequest().getHeaders().getFirst(CorrelationIdFilter.CORRELATION_HEADER);
                    String userId = exchange.getRequest().getHeaders().getFirst("X-User-Id");

                    log.info("method={} path={} statusCode={} durationMs={} correlationId={} userId={}",
                            exchange.getRequest().getMethod(),
                            exchange.getRequest().getURI().getPath(),
                            status,
                            durationMs,
                            correlationId,
                            userId);
                });
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}

