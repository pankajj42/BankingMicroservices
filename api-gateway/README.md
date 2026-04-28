# API Gateway

API Gateway is the single external entry point for the banking platform. It performs JWT validation, request routing, webhook HMAC validation, rate limiting, correlation ID propagation, and identity header enrichment for downstream services.

## Implementation Walkthrough

Code lives in:
- routes: `src/main/resources/application.yml`
- security: `src/main/java/com/banking/gateway/config/SecurityConfig.java`
- global filters: `src/main/java/com/banking/gateway/filter/*`

### Request Flow (high-level)

```text
Client request
  -> Security gate (`springSecurityFilterChain`)
      - Public: /auth/**, /.well-known/jwks.json, /actuator/health, /actuator/info, /webhooks/**
      - Others: JWT required
  -> Global filters (ordered)
      Sanitization -> CorrelationId -> HMAC(webhooks only) -> AuthHeaderEnrichment
      -> AccountMe rewrite (/accounts/me only) -> route match + route filters (rate limiter)
      -> proxy to upstream service -> SecurityHeaders -> Logging
  -> Client response
```

### Filter Cheat Sheet

| Order | Filter | Purpose |
|---|---|---|
| `HIGHEST_PRECEDENCE` | `SanitizationFilter` | Removes inbound `X-User-Id` / `X-User-Email` to block spoofed identity. |
| `+1` | `CorrelationIdFilter` | Ensures `X-Correlation-Id` exists (generate UUID if missing), echoes it to response, stores start time for latency logging. |
| `+5` | `HmacVerificationFilter` | For `/webhooks/**`, validates `X-Webhook-Signature` against `HMAC-SHA256(secret, rawBody)` (supports optional `sha256=` prefix). Rejects with `401` on mismatch/missing header. |
| `+20` | `AuthHeaderEnrichmentFilter` | If JWT principal exists, maps claims to trusted headers: `sub -> X-User-Id`, `email -> X-User-Email`. |
| `+30` | `AccountMeRoutingFilter` | For `/accounts/me`, requires `X-User-Id`, rewrites path to `/internal/accounts/user/{userId}`, adds `X-Internal-Secret`. |
| `LOWEST_PRECEDENCE - 1` | `SecurityHeadersFilter` | Adds `X-Content-Type-Options: nosniff` and `X-Frame-Options: DENY` on response. |
| `LOWEST_PRECEDENCE` | `LoggingFilter` | Logs method, path, status, duration, correlation ID, and user ID at completion. |

### Routing + Re-routing Map

| External path | Auth rule | Upstream URI | Forwarded path | Extra behavior |
|---|---|---|---|---|
| `/auth/**` | Public | `${AUTH_SERVICE_URL}` | unchanged | Used for login/token flows |
| `/.well-known/jwks.json` | Public | `${AUTH_SERVICE_URL}` | unchanged | JWKS for JWT validation |
| `/accounts/me` | JWT required | `${ACCOUNT_SERVICE_URL}` | `/internal/accounts/user/{sub}` | Adds `X-Internal-Secret`; rate limited |
| `/transactions/**` | JWT required | `${LEDGER_SERVICE_URL}` | unchanged | Rate limited |
| `/webhooks/**` | Public (JWT not required) | `${WEBHOOK_SERVICE_URL}` | unchanged | HMAC signature required |

### Rate Limiting (compact)

- Enabled on: `/accounts/me`, `/transactions/**`
- Limiter: `RedisRateLimiter(20, 40)`
- Key (`userKeyResolver`): `X-User-Id` -> `ip:<remote-address>` -> `anonymous`

## Configuration

Key environment variables:

- `JWKS_URI` (default: `http://localhost:8081/.well-known/jwks.json`)
- `REDIS_HOST` (default: `localhost`)
- `REDIS_PORT` (default: `6379`)
- `AUTH_SERVICE_URL` (default: `http://localhost:8081`)
- `ACCOUNT_SERVICE_URL` (default: `http://localhost:8082`)
- `LEDGER_SERVICE_URL` (default: `http://localhost:8083`)
- `WEBHOOK_SERVICE_URL` (default: `http://localhost:8085`)
- `INTERNAL_SECRET` (for account-service internal call)
- `WEBHOOK_HMAC_SECRET`

## Local Run

```bash
cd api-gateway
mvn spring-boot:run
```

## Test

```bash
cd api-gateway
mvn test
```

## Health

- `GET http://localhost:8080/actuator/health`

