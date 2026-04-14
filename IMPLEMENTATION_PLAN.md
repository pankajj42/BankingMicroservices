# 🚀 Banking App — Phased Implementation Plan

This document breaks the full microservices banking system into **11 incremental phases**, ordered strictly by dependency. Each phase produces a testable, runnable increment. For every microservice, the required Spring Boot dependencies are listed exactly as they appear on **[start.spring.io](https://start.spring.io)** — no `pom.xml` edits are made here.

---

## 📋 Phase Summary

| Phase | Name | What Gets Built |
|---|---|---|
| 1 | Monorepo Foundation | Maven parent POM, `common` shared library, scaffolded modules |
| 2 | Docker Infrastructure | PostgreSQL × 5, Kafka, Redis, Mailhog |
| 3 | Auth Service | Signup, email verify, OTP login, Google OAuth2 login, RSA JWT issuance, JWKS endpoint |
| 4 | Mail Service | Kafka consumers, Thymeleaf email templates, OTP + transaction emails |
| 5 | Account Service | Balance management, pessimistic locking, transfer atomicity |
| 6 | API Gateway | JWT validation, HMAC webhook verification, rate limiting, routing |
| 7 | Mock Service | Payment gateway simulator, external bank simulator, HMAC signing |
| 8 | Ledger Service (Sync) | Transaction state machine, idempotency, Withdraw + Internal Transfer + Deposit init |
| 9 | Webhook Service + Ledger Async | Outbox pattern, Kafka pipeline, Deposit/External Transfer/Incoming Transfer completion |
| 10 | Frontend | React 18 SPA — all screens and polling flows |
| 11 | Observability & Hardening | Structured logging, MDC, Docker Compose finalization, full E2E test suite |

---

## Phase 1 — Monorepo Foundation & Common Module

### What is Being Built
Maven multi-module parent POM, a `common` shared library (Kafka event POJOs, shared DTOs/exceptions), scaffolded empty modules for all 8 services, RSA key generation script, and an `.env.example`.

### Why This Order
Every service depends on `common` for Kafka event types. The parent POM locks all Spring Boot/Cloud versions in one place — this must exist before any service is created.

### Step-by-Step Tasks

1. **Root `pom.xml`** — Create as Maven parent (`<packaging>pom</packaging>`):
   - Declare `<modules>` for all 8 services + `common`
   - Set `java.version=21`, Spring Boot `3.3.x` as parent
   - Add Spring Cloud `2023.0.x` in `<dependencyManagement>` BOM

2. **`common/` module** — Plain Maven module (NOT a Spring Boot app):
   - `event/OtpMailEvent.java`
   - `event/TransactionNotificationEvent.java`
   - `event/WebhookReceivedEvent.java`
   - `dto/ApiResponse.java` — generic wrapper `{success, message, data}`
   - `exception/ResourceNotFoundException.java`
   - `exception/BusinessException.java`
   - **No Spring beans** — pure POJOs only

3. **Scaffold all 8 service modules** — each gets:
   - `src/main/java/` package structure
   - `src/main/resources/application.yml` stub
   - Empty `Dockerfile`

4. **`scripts/generate-keys.sh`**:
   ```bash
   openssl genrsa -out keys/private.pem 2048
   openssl rsa -in keys/private.pem -pubout -out keys/public.pem
   ```

5. **`.env.example`** — all env vars (DB URLs, JWT key paths, `WEBHOOK_HMAC_SECRET`, `INTERNAL_SECRET`, Kafka bootstrap, service URLs, mail config)

6. **`.gitignore`** — ignore `keys/`, `.env`, `**/target/`

### Key Design Decisions
- `common` has **zero Spring beans** — pure POJOs only. Prevents context coupling if any consumer inherits auto-configuration.
- Kafka event fields use `String` (not enums) — consumers don't need to recompile when new event subtypes are added.
- Parent POM uses `dependencyManagement` + `pluginManagement` to lock all transitive versions.

### ✅ Phase 1 Test
Run `mvn clean install -DskipTests` from the repo root — confirms module resolution and `common` compiles correctly.

---

## Phase 2 — Docker Infrastructure

### What is Being Built
`docker-compose.yml` with PostgreSQL (5 databases), Apache Kafka + Zookeeper, Redis, and Mailhog — all infrastructure needed by the application stack.

### Why This Order
Having live infrastructure immediately allows testing DB migrations and Kafka connectivity as each service is built. Far cheaper to fix infra config now than after 8 services are written.

### Step-by-Step Tasks

1. **`docker-compose.yml`** with the following containers:

   | Service | Image | Port | Notes |
   |---|---|---|---|
   | `postgres` | `postgres:16` | `5432` | Mount `./init-db.sql`; healthcheck via `pg_isready` |
   | `zookeeper` | `confluentinc/cp-zookeeper:7.6.0` | — | |
   | `kafka` | `confluentinc/cp-kafka:7.6.0` | `9092` | `depends_on: zookeeper`; pre-create topics via `KAFKA_CREATE_TOPICS` |
   | `redis` | `redis:7-alpine` | `6379` | healthcheck via `redis-cli ping` |
   | `mailhog` | `mailhog/mailhog` | `1025` (SMTP), `8025` (UI) | |

2. **`init-db.sql`**:
   ```sql
   CREATE DATABASE auth_db;
   CREATE DATABASE account_db;
   CREATE DATABASE ledger_db;
   CREATE DATABASE webhook_db;
   CREATE DATABASE mock_db;
   ```

3. **Pre-create Kafka topics** via `KAFKA_CREATE_TOPICS` env var:
   - `mail.otp:1:1`
   - `mail.transaction-notification:1:1`
   - `webhook.incoming:1:1`

4. Add **stub entries** (commented out) for all 8 application services — to be uncommented incrementally each phase.

5. Wire **`${VAR_NAME}` interpolation** throughout compose so all secrets come from `.env`.

### Key Design Decisions
- One PostgreSQL container with **separate databases** (not schemas) — gives each service a fully isolated schema namespace while keeping infra simple for local dev.
- `healthcheck` directives on every infra container — application services will use `depends_on: condition: service_healthy`.

### ✅ Phase 2 Test
Run `docker compose up postgres kafka redis mailhog` and verify:
- `psql` connects to all 5 DBs
- Kafka topics exist via `kafka-topics.sh --list`
- Mailhog UI accessible at `http://localhost:8025`

---

## Phase 3 — Auth Service

### What is Being Built
User signup, email verification via token link, OTP-based login with rate limiting, Google OAuth2 login (authorization code flow), RSA-signed JWT issuance, and `GET /.well-known/jwks.json` endpoint.

### Why This Order
Auth is the identity foundation. The API Gateway's JWKS URI points here. Account-service is called by auth after verification. Everything downstream is blocked until auth exists.

### 🛠️ start.spring.io Dependencies

| Category | Dependency Name on start.spring.io |
|---|---|
| **Core** | Spring Web |
| **Core** | Spring Data JPA |
| **Core** | PostgreSQL Driver |
| **Core** | Spring Security |
| **Core** | Spring Boot Actuator |
| **Core** | Validation |
| **Core** | Lombok |
| **Core** | Flyway Migration |
| **Auth-specific** | OAuth2 Resource Server *(brings `NimbusJwtEncoder` + `nimbus-jose-jwt`)* |
| **Auth-specific** | OAuth2 Client *(for Google login with authorization code flow)* |
| **Auth-specific** | Spring for Apache Kafka |

> **Add manually to `pom.xml`** (not on start.spring.io):
> - `org.mapstruct:mapstruct` + `mapstruct-processor`
> - `net.logstash.logback:logstash-logback-encoder`

### DB Schema — `auth_db`

**`users`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | `gen_random_uuid()` |
| `email` | VARCHAR(255) UNIQUE | |
| `password_hash` | VARCHAR(255) | BCrypt strength 12 |
| `email_verified` | BOOLEAN | DEFAULT FALSE |
| `created_at` | TIMESTAMPTZ | |
| `updated_at` | TIMESTAMPTZ | |
| `version` | INTEGER | Optimistic lock, DEFAULT 0 |

**`email_verification_tokens`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `user_id` | UUID FK→users | ON DELETE CASCADE |
| `token` | VARCHAR(255) UNIQUE | `UUID.randomUUID()` |
| `expires_at` | TIMESTAMPTZ | +24h from creation |
| `used` | BOOLEAN | DEFAULT FALSE |

**`otp_codes`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `user_id` | UUID FK→users | ON DELETE CASCADE |
| `code_hash` | VARCHAR(255) | BCrypt hash of 6-digit code |
| `expires_at` | TIMESTAMPTZ | +10 min |
| `used` | BOOLEAN | DEFAULT FALSE |
| `attempts` | INTEGER | DEFAULT 0; max 5 |

### Step-by-Step Tasks

1. **Flyway migrations** — `V1__create_users.sql`, `V2__create_email_verification_tokens.sql`, `V3__create_otp_codes.sql`

2. **`RsaKeyConfig`** — load PEM files from env var paths → build `RSAKey` → expose `NimbusJwtEncoder` bean + `JWKSet` bean

3. **JPA entities** — `User`, `EmailVerificationToken`, `OtpCode` with `@Version` on `User`

4. **`AuthService`** — signup: BCrypt hash password (strength 12), save user, generate `UUID.randomUUID()` token, save `EmailVerificationToken`, publish `OtpMailEvent{emailType=VERIFY_EMAIL}` to Kafka topic `mail.otp`

5. **`EmailVerificationService`** — find token → validate not expired/used → mark used → set `user.emailVerified=true` → REST `POST /internal/accounts` on account-service to provision account

6. **`OtpService`**:
   - **Generate:** check rate limit (count `otp_codes` in last 15 min for user, max 5) → generate 6-digit code → BCrypt hash → save → publish `OtpMailEvent{emailType=OTP_LOGIN}`
   - **Verify:** load latest unused OTP → `BCrypt.checkpw(inputCode, storedHash)` → check `attempts < 5` → mark used

7. **`TokenService`** — `issueJwt(userId, email)` using `NimbusJwtEncoder` with claims: `sub`, `email`, `iat`, `exp` (+1h), `iss`

8. **`AuthController`**:
   - `POST /auth/signup`
   - `GET /auth/verify-email?token=`
   - `POST /auth/login/initiate`
   - `POST /auth/login/verify-otp`

9. **`JwksController`** — `GET /.well-known/jwks.json` → `jwkSet.toPublicJWKSet().toJSONObject()`

10. **`MailEventProducer`** — `KafkaTemplate<String, OtpMailEvent>` → `send("mail.otp", event)`

11. **Security config** — disable CSRF, `permitAll()` all auth endpoints + `/.well-known/**`; auth-service **issues** JWTs, it does not consume them

12. **Google OAuth2 client config** — add `application.yml` entries for:
    - `spring.security.oauth2.client.registration.google.client-id`
    - `spring.security.oauth2.client.registration.google.client-secret`
    - `spring.security.oauth2.client.registration.google.scope=openid,profile,email`
    - `spring.security.oauth2.client.registration.google.redirect-uri={baseUrl}/login/oauth2/code/{registrationId}`

13. **Google login flow handlers**:
    - Add start endpoint (or use default) for `/oauth2/authorization/google`
    - On callback success, extract Google user info (`sub`, `email`, `email_verified`, `name`)
    - Find-or-create local user record with `auth_provider=GOOGLE` and store provider subject ID

14. **Unified token issuance** — after Google authentication succeeds, call the same `TokenService` to issue your platform JWT (same claims contract used by OTP login) so API Gateway behavior remains unchanged.

15. **Account provisioning for Google users** — if a new Google user logs in for the first time, create account via account-service (same internal flow used after email verification for local users).

### Key Design Decisions
- OTP codes are **BCrypt-hashed** before DB storage — a DB breach cannot expose valid codes
- Private RSA key **never leaves** this service; only the public JWKS endpoint is exposed
- Account provisioning is a **synchronous REST call** from auth — auth owns the trigger for account creation
- Google OAuth2 is treated as an additional authentication method, but auth-service still issues the **same internal JWT format** for all clients (OTP and Google)

### ✅ Phase 3 Tests
- **Unit:** `OtpService` rate limit boundary (5th OK, 6th rejected), BCrypt comparison, `TokenService` JWT claims structure and expiry
- **Unit:** Google OAuth2 success handler maps provider claims correctly, links existing user by email/provider subject, and issues platform JWT
- **Integration (Testcontainers: Postgres + Kafka):** full signup → verify email → OTP initiate → OTP verify → JWT issued
- **Integration (WireMock for Google UserInfo/JWKs):** OAuth2 login callback → local user upsert → account provisioning (first login only) → JWT issuance

---

## Phase 4 — Mail Service

### What is Being Built
Async email delivery — Kafka consumer for `mail.otp` and `mail.transaction-notification` topics. Thymeleaf HTML templates rendered and sent via Mailhog SMTP in dev.

### Why This Order
Auth-service publishes to `mail.otp` immediately on signup. Mail service must be operational before meaningful end-to-end auth testing.

### 🛠️ start.spring.io Dependencies

| Category | Dependency Name on start.spring.io |
|---|---|
| **Core** | Spring Boot Actuator |
| **Core** | Lombok |
| **Core** | Validation |
| **Mail-specific** | Spring for Apache Kafka |
| **Mail-specific** | Java Mail Sender |
| **Mail-specific** | Thymeleaf |

> **No web server, no JPA, no DB** — set `spring.main.web-application-type=none` in `application.yml`

### Step-by-Step Tasks

1. **`application.yml`**:
   - `spring.main.web-application-type: none`
   - Kafka consumer group `mail-service`
   - SMTP host/port from env vars → Mailhog

2. **Thymeleaf templates** in `resources/templates/`:
   - `otp-email.html`
   - `verify-email.html`
   - `transaction-notification.html`

3. **`MailService`** — inject `JavaMailSender` + `SpringTemplateEngine`:
   - `sendOtpEmail(OtpMailEvent)` — build `MimeMessage`, set To/Subject, render HTML body
   - `sendTransactionEmail(TransactionNotificationEvent)`

4. **`MailEventConsumer`** — `@KafkaListener(topics="mail.otp")` → switch on `emailType` → call `MailService`

5. **`TransactionNotificationConsumer`** — `@KafkaListener(topics="mail.transaction-notification")` → call `MailService.sendTransactionEmail()`

6. **Dead Letter Topic config** — `DefaultErrorHandler` with 3 retry attempts + DLT routing:
   - `mail.otp.DLT`
   - `mail.transaction-notification.DLT`

### Key Design Decisions
- **No HTTP server** — pure Kafka consumer; reduces memory footprint and attack surface
- **DLT after 3 failures** prevents a bad message from blocking partition consumption indefinitely

### ✅ Phase 4 Tests
- **Unit:** mock `JavaMailSender`, assert `MimeMessage` fields (To, Subject, HTML body) for each email type
- **Integration (Testcontainers: Kafka):** publish `OtpMailEvent` → consumer processes → verify mail landed in Mailhog via `GET http://localhost:8025/api/v2/messages`

---

## Phase 5 — Account Service

### What is Being Built
Single source of truth for user balances. Internal-only REST API with pessimistic write locking on all balance mutations.

### Why This Order
Auth-service calls account-service after email verification. Ledger-service calls it for every financial operation. Must exist before gateway or ledger are wired.

### 🛠️ start.spring.io Dependencies

| Category | Dependency Name on start.spring.io |
|---|---|
| **Core** | Spring Web |
| **Core** | Spring Data JPA |
| **Core** | PostgreSQL Driver |
| **Core** | Spring Security |
| **Core** | Spring Boot Actuator |
| **Core** | Validation |
| **Core** | Lombok |
| **Core** | Flyway Migration |

> **Add manually to `pom.xml`**: `org.mapstruct:mapstruct` + `mapstruct-processor`

### DB Schema — `account_db`

**`accounts`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `user_id` | UUID UNIQUE | 1:1 with user |
| `available_balance` | DECIMAL(19,4) | CHECK >= 0 |
| `held_balance` | DECIMAL(19,4) | CHECK >= 0 |
| `currency` | VARCHAR(3) | DEFAULT 'USD' |
| `status` | VARCHAR(20) | ACTIVE / SUSPENDED / CLOSED |
| `created_at` | TIMESTAMPTZ | |
| `updated_at` | TIMESTAMPTZ | |
| `version` | INTEGER | Optimistic lock, DEFAULT 0 |

### Step-by-Step Tasks

1. **Flyway** — `V1__create_accounts.sql` (include DB `CHECK` constraints), `V2__add_indexes.sql` (index on `user_id`, `status`)

2. **`Account` entity** with `@Version`

3. **`AccountRepository`** — add `@Lock(LockModeType.PESSIMISTIC_WRITE)` query method:
   ```java
   @Lock(LockModeType.PESSIMISTIC_WRITE)
   @Query("SELECT a FROM Account a WHERE a.id = :id")
   Optional<Account> findByIdForUpdate(@Param("id") UUID id);
   ```

4. **`AccountService`** — all methods `@Transactional`:
   - `createAccount(userId)` — creates `ACTIVE` account with `0` balances
   - `debit(id, amount)` — lock → assert `available >= amount` (throw 422 if not) → subtract
   - `credit(id, amount)` — lock → add to `available`
   - `reserve(id, amount)` — lock → subtract from `available` → add to `held`
   - `releaseHold(id, amount)` — lock → subtract from `held` → add back to `available`
   - `finalizeHold(id, amount)` — lock → subtract from `held` (permanently gone)
   - `transfer(fromId, toId, amount)` — lock BOTH in UUID lexicographic order → `debit(from)` + `credit(to)` atomically

5. **`AccountController`** — all endpoints under `/internal/accounts/**`:
   - `POST /internal/accounts`
   - `GET /internal/accounts/user/{userId}`
   - `POST /internal/accounts/{id}/debit`
   - `POST /internal/accounts/{id}/credit`
   - `POST /internal/accounts/{id}/reserve`
   - `POST /internal/accounts/{id}/release-hold`
   - `POST /internal/accounts/{id}/finalize-hold`
   - `POST /internal/accounts/transfer`

6. **Security** — validate `X-Internal-Secret` header on all endpoints; no JWT filter; no public gateway route to this service

### Key Design Decisions
- **Pessimistic locking (`SELECT FOR UPDATE`)** on every mutation — zero race conditions
- `@Version` as secondary safety net in case any future path bypasses the pessimistic lock
- **DB `CHECK(available_balance >= 0)`** is the final line of defense — application bugs cannot produce negative balance
- **Deadlock-free transfer:** lock ordering by UUID (lower UUID first) prevents the classic A→B / B→A deadlock

### ✅ Phase 5 Tests
- **Unit:** each operation with mocked repo — verify arithmetic, verify `InsufficientFundsException` on overdraft
- **Integration (Testcontainers: Postgres):** 100 concurrent threads crediting the same account → final balance = `100 × amount`; 50 concurrent bidirectional A↔B transfers → no deadlock, no negative balance

---

## Phase 6 — API Gateway

### What is Being Built
Single entry point — reactive JWT validation via JWKS URI, HMAC webhook signature verification, Redis rate limiting, correlation ID injection, header sanitization and enrichment.

### Why This Order
All client requests flow through here. Depends on auth-service JWKS endpoint being live. Once up, end-to-end REST flows can be tested from a client for the first time.

### 🛠️ start.spring.io Dependencies

| Category | Dependency Name on start.spring.io |
|---|---|
| **Core** | Spring Boot Actuator |
| **Core** | Lombok |
| **Core** | Validation |
| **Gateway-specific** | Gateway |
| **Gateway-specific** | Spring Reactive Web |
| **Gateway-specific** | OAuth2 Resource Server |
| **Gateway-specific** | Spring Data Reactive Redis |

> **No JPA, no PostgreSQL, no Flyway** — gateway has no database

### Step-by-Step Tasks

1. **`application.yml`** — route table:

   | Route | Target Service | Auth |
   |---|---|---|
   | `/auth/**` | `http://auth-service:8081` | Public (no JWT guard) |
   | `/.well-known/jwks.json` | `http://auth-service:8081` | Public |
   | `/transactions/**` | `http://ledger-service:8083` | JWT required |
   | `/accounts/me` | `http://account-service:8082` | JWT required |
   | `/webhooks/**` | `http://webhook-service:8085` | HMAC required, no JWT |

2. **`SecurityConfig`**:
   ```yaml
   spring.security.oauth2.resourceserver.jwt.jwk-set-uri: ${JWKS_URI}
   ```
   Spring auto-fetches and caches the public key; JWKS refresh is automatic.

3. **`SanitizationFilter`** (highest order) — strip `X-User-Id` and `X-User-Email` from ALL incoming external requests **before** JWT filter enriches them → prevents header spoofing

4. **`HmacVerificationFilter`** (applies to `/webhooks/**` only):
   - Cache reactive `DataBuffer` body
   - Recompute `HMAC-SHA256(WEBHOOK_HMAC_SECRET, body)` as hex
   - Compare with `X-Webhook-Signature` header using `MessageDigest.isEqual()` (constant-time)
   - Return 401 on mismatch; forward cached body downstream

5. **`AuthHeaderEnrichmentFilter`** — post-JWT validation:
   - Extract `sub` claim → add `X-User-Id` header
   - Extract `email` claim → add `X-User-Email` header

6. **`CorrelationIdFilter`** — generate `UUID.randomUUID()` if `X-Correlation-Id` absent; propagate to response and downstream

7. **`RateLimiterConfig`** — `RedisRateLimiter` bean (e.g., 20 req/s per user); apply to `/transactions/**` and `/accounts/**` routes keyed by `X-User-Id`

8. **`LoggingFilter`** — log `method`, `path`, `statusCode`, `durationMs`, `correlationId`, `userId` as structured JSON per request

### Key Design Decisions
- **Purely reactive (Netty/WebFlux)** — no blocking calls; body caching for HMAC uses `DataBufferUtils`
- JWT validation is **zero-config** via Spring Security OAuth2 Resource Server + JWKS URI
- Sanitization filter runs **before** enrichment — no external client can fake a user identity

### ✅ Phase 6 Tests
- **Unit:** `HmacVerificationFilter` — known body + correct secret → 200; tampered body → 401; wrong secret → 401
- **Integration (WireMock for JWKS, Testcontainers: Redis):** valid JWT passes; expired JWT → 401; no `Authorization` on protected route → 401; missing `X-Webhook-Signature` on `/webhooks/**` → 401

---

## Phase 7 — Mock Service

### What is Being Built
Simulates both a payment gateway (session + browser UI) and an external bank (async transfer with 3–5s delay). Signs all outgoing webhook callbacks with HMAC.

### Why This Order
Needed before testing Deposit and External Transfer flows in ledger-service. Building mock before ledger lets you verify the callback path in isolation.

### 🛠️ start.spring.io Dependencies

| Category | Dependency Name on start.spring.io |
|---|---|
| **Core** | Spring Web |
| **Core** | Spring Data JPA |
| **Core** | PostgreSQL Driver |
| **Core** | Spring Boot Actuator |
| **Core** | Lombok |
| **Core** | Validation |
| **Core** | Flyway Migration |
| **Mock-specific** | Thymeleaf |

> **Remove:** Spring Security (mock is a simulator, not a secured service)

### DB Schema — `mock_db`

**`payment_sessions`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | Session ID used in payment URL |
| `amount` | DECIMAL(19,4) | |
| `currency` | VARCHAR(3) | |
| `return_url` | VARCHAR(500) | Frontend redirect after payment |
| `status` | VARCHAR(20) | PENDING / SUCCESS / FAILED |
| `created_at` | TIMESTAMPTZ | |

**`transfer_sessions`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | Reference ID returned to ledger |
| `from_account_ref` | VARCHAR(255) | |
| `to_account_ref` | VARCHAR(255) | |
| `amount` | DECIMAL(19,4) | |
| `currency` | VARCHAR(3) | |
| `status` | VARCHAR(20) | PENDING / SUCCESS / FAILED |
| `created_at` | TIMESTAMPTZ | |

### Step-by-Step Tasks

1. **`HmacSigningService`** — `sign(body: String): String` → computes `HMAC-SHA256(WEBHOOK_HMAC_SECRET, body)` → returns `sha256={hexDigest}`

2. **`PaymentService`** — `createSession(amount, currency, returnUrl)` → persist `payment_session` → return `{sessionId, paymentUrl: /mock/payment/{sessionId}}`

3. **`PaymentController`**:
   - `POST /mock/payment/create-session` → create session, return URL
   - `GET /mock/payment/{sessionId}` → Thymeleaf `payment.html` (Pay Now / Cancel buttons)
   - `POST /mock/payment/{sessionId}/pay` → mark SUCCESS → sign body → `POST {GATEWAY_URL}/webhooks/deposit-callback` with `X-Webhook-Signature`
   - `POST /mock/payment/{sessionId}/cancel` → mark FAILED → sign + POST webhook

4. **`TransferService`** — `initiateTransfer(fromRef, toRef, amount)` → persist `transfer_session` → `@Async` method with `Thread.sleep(random 3000–5000ms)` → sign + `POST {GATEWAY_URL}/webhooks/transfer-callback`

5. **`TransferController`** — `POST /mock/bank/transfer/initiate` → return `{referenceId}`

6. **`CallbackController`** — `POST /mock/callback` → log received callback from ledger-service

7. **`WebhookNotificationService`** — `RestTemplate` wrapper: POST signed payloads with correct headers

### Key Design Decisions
- Mock service is exposed on **host port `8090`** (not through gateway) so the browser can render the payment UI during the deposit flow
- Async delay uses **`@Async` + `Thread.sleep`** — simple enough for simulation

### ✅ Phase 7 Tests
- **Unit:** `HmacSigningService` — known input + known secret → assert expected SHA256 hex (cross-verify with Python `hmac` or OpenSSL)
- **Manual smoke test:** Postman → `POST /mock/payment/create-session` → open `paymentUrl` in browser → click Pay → verify gateway received signed webhook

---

## Phase 8 — Ledger Service (Synchronous Flows)

### What is Being Built
Transaction entity, strict state machine, idempotency enforcement, and the three synchronous flows:
1. **Withdraw** — debit + COMPLETED
2. **Internal Transfer** — atomic debit+credit + COMPLETED
3. **Deposit (first leg)** — create PENDING + return `paymentUrl` (async completion in Phase 9)

### Why This Order
Ledger is the financial brain. Build sync flows first (no Kafka dependency) to establish the state machine and account integration. Async flows added in Phase 9.

### 🛠️ start.spring.io Dependencies

| Category | Dependency Name on start.spring.io |
|---|---|
| **Core** | Spring Web |
| **Core** | Spring Data JPA |
| **Core** | PostgreSQL Driver |
| **Core** | Spring Security |
| **Core** | Spring Boot Actuator |
| **Core** | Validation |
| **Core** | Lombok |
| **Core** | Flyway Migration |
| **Ledger-specific** | Spring for Apache Kafka |

> **Add manually to `pom.xml`**: `org.mapstruct:mapstruct` + `mapstruct-processor`, `net.logstash.logback:logstash-logback-encoder`, `org.springframework.retry:spring-retry`

### DB Schema — `ledger_db`

**`transactions`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `idempotency_key` | VARCHAR(255) UNIQUE | From `Idempotency-Key` header |
| `account_id` | UUID | Logical FK (no DB constraint) |
| `user_id` | UUID | |
| `type` | VARCHAR(30) | DEPOSIT / WITHDRAW / TRANSFER_INTERNAL / TRANSFER_EXTERNAL_OUT / TRANSFER_EXTERNAL_IN |
| `status` | VARCHAR(30) | PENDING / PROCESSING / PROCESSING_EXTERNAL / COMPLETED / FAILED / EXPIRED |
| `amount` | DECIMAL(19,4) | CHECK > 0 |
| `currency` | VARCHAR(3) | DEFAULT 'USD' |
| `description` | VARCHAR(500) | |
| `target_account_id` | UUID | For internal transfers |
| `partner_reference_id` | VARCHAR(255) | External bank / mock session reference |
| `callback_url` | VARCHAR(500) | Partner callback URL |
| `metadata` | JSONB | paymentUrl, session IDs, etc. |
| `created_at` | TIMESTAMPTZ | |
| `updated_at` | TIMESTAMPTZ | |
| `version` | INTEGER | Optimistic lock, DEFAULT 0 |

**`transaction_events`** *(immutable — INSERT only, never UPDATE/DELETE)*
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `transaction_id` | UUID FK | |
| `event_type` | VARCHAR(50) | CREATED / STATUS_CHANGED / ACCOUNT_DEBITED / HOLD_RESERVED / etc. |
| `from_status` | VARCHAR(30) | |
| `to_status` | VARCHAR(30) | |
| `payload` | JSONB | Additional context |
| `created_at` | TIMESTAMPTZ | All columns `updatable=false` in JPA |

### Step-by-Step Tasks

1. **Flyway** — `V1__create_transactions.sql`, `V2__create_transaction_events.sql`, `V3__add_indexes.sql` (on `idempotency_key`, `user_id`, `status`, `account_id`)

2. **Enums** — `TransactionType`, `TransactionStatus`, `EventType`

3. **`Transaction` entity** — `@Version`, `@Column(columnDefinition="jsonb")` for `metadata`

4. **`TransactionEvent` entity** — every `@Column(updatable=false)` — append-only immutable audit trail

5. **`TransactionStateMachine`** — static `Map<TransactionStatus, Set<TransactionStatus>> ALLOWED_TRANSITIONS`:
   ```
   PENDING        → {PROCESSING, FAILED}
   PROCESSING     → {COMPLETED, PROCESSING_EXTERNAL, FAILED}
   PROCESSING_EXT → {COMPLETED, FAILED, EXPIRED}
   ```
   `transition(txn, newStatus)` throws `IllegalStateTransitionException` on invalid move; calls `appendEvent(txn, ...)` after each transition

6. **`AccountServiceClient`** — `RestClient` calling account-service internal endpoints; adds `X-Internal-Secret` header

7. **`MockServiceClient`** — `RestClient` for `POST /mock/payment/create-session` and `POST /mock/bank/transfer/initiate`

8. **`TransactionService`** (entry point) — load account from `X-User-Id` header → check idempotency (catch `DataIntegrityViolationException` on duplicate key → return existing txn with HTTP 200) → route by `type`

9. **Flow services**:
   - **`WithdrawalService`** — `accountClient.debit()` → COMPLETED; on error → FAILED
   - **`InternalTransferService`** — `accountClient.transfer(fromId, toId, amount)` → COMPLETED
   - **`DepositService`** — save PENDING → `mockClient.createPaymentSession()` → store `paymentUrl` in `metadata` → return to client

10. **`TransactionController`**:
    - `POST /transactions` (requires `Idempotency-Key` header)
    - `GET /transactions`
    - `GET /transactions/{id}`
    - `GET /transactions/{id}/status`

### Key Design Decisions
- **Idempotency at DB level** — UNIQUE constraint on `idempotency_key`; concurrent duplicates race to insert; exactly one wins, one gets an exception caught by the service → same response returned
- **`TransactionEvent` immutability** — `@Column(updatable=false)` + no setters — Hibernate will never issue UPDATE on this table
- **State machine as a static map** — simpler and testable with no framework overhead

### ✅ Phase 8 Tests
- **Unit:** state machine — all valid transitions pass, all invalid throw; `TransactionService` idempotency collision returns existing; `WithdrawalService` with account returning 422 → txn marked FAILED
- **Integration (Testcontainers: Postgres, WireMock for account-service):** full withdraw flow, internal transfer atomicity, duplicate `Idempotency-Key` → same response on both calls

---

## Phase 9 — Webhook Service + Ledger Async Flows

### What is Being Built
Outbox pattern for reliable Kafka publishing, complete async flows in ledger (Deposit completion, External Transfer completion/failure, Incoming Transfer), and cron jobs for expiry and reconciliation.

### Why This Order
Builds directly on the synchronous ledger foundation. Kafka + webhook is the most complex phase — isolated here after simpler flows are proven.

### 🛠️ start.spring.io Dependencies — `webhook-service`

| Category | Dependency Name on start.spring.io |
|---|---|
| **Core** | Spring Web |
| **Core** | Spring Data JPA |
| **Core** | PostgreSQL Driver |
| **Core** | Spring Security |
| **Core** | Spring Boot Actuator |
| **Core** | Validation |
| **Core** | Lombok |
| **Core** | Flyway Migration |
| **Webhook-specific** | Spring for Apache Kafka |

### DB Schema — `webhook_db`

**`webhook_events`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `source` | VARCHAR(50) | MOCK_PAYMENT_GATEWAY / MOCK_EXTERNAL_BANK |
| `event_type` | VARCHAR(50) | DEPOSIT_SUCCESS / TRANSFER_SUCCESS / TRANSFER_FAILURE / INCOMING_TRANSFER |
| `raw_payload` | TEXT | Original JSON body |
| `hmac_signature` | VARCHAR(255) | For audit trail |
| `status` | VARCHAR(20) | RECEIVED / PUBLISHED / FAILED |
| `retry_count` | INTEGER | DEFAULT 0 |
| `created_at` | TIMESTAMPTZ | |
| `updated_at` | TIMESTAMPTZ | |

**`outbox_events`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `webhook_event_id` | UUID FK→webhook_events | |
| `kafka_topic` | VARCHAR(100) | `webhook.incoming` |
| `payload` | TEXT | Serialized `WebhookReceivedEvent` JSON |
| `published` | BOOLEAN | DEFAULT FALSE |
| `published_at` | TIMESTAMPTZ | |
| `created_at` | TIMESTAMPTZ | |

> **Index on `(published, created_at)`** — critical for efficient outbox polling

### Step-by-Step Tasks — Webhook Service

1. **Flyway** — `V1__create_webhook_events.sql`, `V2__create_outbox_events.sql` (include composite index)

2. **`WebhookIngestionService`** (`@Transactional`) — save `WebhookEvent` + `OutboxEvent` atomically in one DB transaction → return HTTP 200 immediately (fast ACK)

3. **`WebhookController`**:
   - `POST /webhooks/deposit-callback`
   - `POST /webhooks/transfer-callback`

4. **`WebhookEventProducer`** — `KafkaTemplate` → serialize `WebhookReceivedEvent` → `send("webhook.incoming", payload)`

5. **`OutboxPublisher`** (`@Scheduled(fixedDelay=5000)`):
   - Query: `outbox_events WHERE published=false ORDER BY created_at LIMIT 100`
   - For each: call producer → on success: mark `published=true` + set `webhook_events.status=PUBLISHED`
   - On failure: increment `retry_count`; if `retry_count >= 10` → mark `FAILED`

### Step-by-Step Tasks — Ledger Service Additions

6. **`ExternalTransferService`** — `accountClient.reserve(amount)` (available→held) → `mockClient.initiateTransfer()` → save txn `PROCESSING_EXTERNAL` + store `referenceId` as `partner_reference_id`

7. **`WebhookEventConsumer`** (`@KafkaListener(topics="webhook.incoming")`):
   - Configure `ack-mode=MANUAL` + `enable-auto-commit=false`
   - Explicit acknowledge **only after successful DB processing** (guarantees at-least-once + idempotency key prevents duplicate processing)

8. **`WebhookProcessingService`** — switch on `eventType`:

   | Event Type | Action |
   |---|---|
   | `DEPOSIT_SUCCESS` | Find txn by `partner_reference_id` (sessionId) → `accountClient.credit()` → COMPLETED → mail + callback |
   | `TRANSFER_SUCCESS` | Find txn → `accountClient.finalizeHold()` → COMPLETED → mail + callback |
   | `TRANSFER_FAILURE` | Find txn → `accountClient.releaseHold()` *(Saga compensation)* → FAILED → mail + callback |
   | `INCOMING_TRANSFER` | Validate target account → `accountClient.credit()` → create new `TRANSFER_EXTERNAL_IN` txn → COMPLETED → mail + callback |

9. **`CallbackService`** — `POST {callbackUrl}` with exponential backoff: `1s, 2s, 4s, 8s, 16s`; max 5 attempts; use `@Retryable` (spring-retry)

10. **`TransactionNotificationProducer`** — publish `TransactionNotificationEvent` to `mail.transaction-notification` on terminal states (COMPLETED or FAILED)

11. **`TransactionExpiryJob`** (`@Scheduled(fixedDelay=300_000)`) — find `PROCESSING_EXTERNAL` transactions with `created_at < NOW() - 24h` → `accountClient.releaseHold()` → EXPIRED → append event → mail notification

12. **`ReconciliationJob`** (`@Scheduled(cron="0 0 2 * * *")`) — find `PENDING` transactions stuck > 2h → log structured alert


### Key Design Decisions
- **Outbox atomicity:** `WebhookEvent` + `OutboxEvent` saved in one `@Transactional`. If Kafka is down at ingest time, the outbox scheduler will publish when Kafka recovers — **no webhook event ever lost**
- **Saga compensation:** external transfer failure triggers `releaseHold` — holds never leak
- **Manual Kafka ack:** message committed only after successful DB write — guarantees at-least-once; idempotency key prevents duplicate processing

### ✅ Phase 9 Tests
- **Unit:** `OutboxPublisher` retry increment logic, `WebhookProcessingService` routing by all 4 event types, Saga compensation on `TRANSFER_FAILURE`
- **Integration (Testcontainers: Postgres + Kafka):**
  - Outbox publisher: save event with Kafka down → start Kafka → assert message eventually published
  - Deposit async: POST deposit → wait → publish webhook event to Kafka → assert account credited + txn COMPLETED
  - External transfer saga: publish `TRANSFER_FAILURE` webhook → assert hold released + txn FAILED
  - Expiry job: insert aged `PROCESSING_EXTERNAL` → trigger job → assert EXPIRED + hold released

---

## Phase 10 — Frontend (React SPA)

### What is Being Built
React 18 SPA (Vite + Tailwind CSS + React Query + Axios) covering the full user journey from signup to all five transaction types.

### Why This Order
All backend APIs are stable and tested. Building UI last prevents chasing moving API targets.

### npm Dependencies
```
react react-dom react-router-dom @tanstack/react-query axios
tailwindcss @tailwindcss/vite vite
```
Dev: `vitest @testing-library/react @testing-library/jest-dom`

### Step-by-Step Tasks

1. **`AuthContext.jsx`** — store JWT in **React state only** (NOT `localStorage` — XSS-safe); expose `login(token)`, `logout()`, `token`, `isAuthenticated`

2. **`authApi.js`** — `signup(email, password)`, `initiateLogin(email)`, `verifyOtp(email, code)` → store returned `accessToken` via context

3. **`transactionApi.js`** — all calls include:
   - `Authorization: Bearer {token}`
   - `Idempotency-Key: crypto.randomUUID()` (generated **once per form mount**, not per click)

4. **Pages**:

   | Page | Route | Notes |
   |---|---|---|
   | `SignupPage` | `/signup` | POST `/auth/signup` → "check your email" confirmation |
   | `OtpLoginPage` | `/login` | Two-step: initiate → show OTP input → verify → store JWT + redirect to dashboard |
   | `DashboardPage` | `/dashboard` | GET `/accounts/me` — shows `available` + `held` balance |
   | `TransactionListPage` | `/transactions` | GET `/transactions?page=&size=20&type=&status=` with pagination |
   | `DepositPage` | `/deposit` | POST `/transactions {type:DEPOSIT}` → redirect to `metadata.paymentUrl` (mock payment UI) |
   | `DepositReturnPage` | `/deposit/return` | Rendered at `?status=&transactionId=` (return_url from mock) → polls for final status |
   | `WithdrawPage` | `/withdraw` | Standard form |
   | `InternalTransferPage` | `/transfer/internal` | Standard form |
   | `ExternalTransferPage` | `/transfer/external` | Polling UI after submission |

5. **`usePollTransaction.js` hook** — React Query `useQuery` with `refetchInterval: 3000`; stops polling when status is `COMPLETED`, `FAILED`, or `EXPIRED`

6. **`nginx.conf`** — serve SPA build; `try_files $uri /index.html` for client-side routing

7. **`Dockerfile`** — multi-stage:
   - Stage 1: `node:20-alpine` → `npm run build`
   - Stage 2: `nginx:alpine` → copy build output

### Key Design Decisions
- **JWT in React state only** — survives SPA navigation but clears on browser close (acceptable security trade-off)
- **Idempotency key generated once per form mount** — prevents accidental double-charge on rapid double-click
- React Query handles caching + polling cleanly without manual `setInterval` management

### ✅ Phase 10 Tests
- **Unit (Vitest + React Testing Library):** `AuthContext` state transitions, form validation (empty fields, negative amounts), `usePollTransaction` stops refetching on terminal status

---

## Phase 11 — Observability, Hardening & Full Integration Testing

### What is Being Built
Structured JSON logging with MDC correlation IDs across all services, Actuator health checks, Docker Compose finalization, internal secret enforcement, and the complete integration test suite.

### Why Last
Cross-cutting concerns are retrofitted cleanly once all features work. Hardening before all features exist creates unnecessary coupling.

### Step-by-Step Tasks

#### Observability

1. Add `net.logstash.logback:logstash-logback-encoder` to all Java services. Create `logback-spring.xml` in each service using `LogstashEncoder`:
   ```json
   {"timestamp":"...","level":"INFO","service":"ledger-service","correlationId":"...","userId":"...","message":"..."}
   ```

2. Add **`MdcFilter`** to each service:
   - Extract `X-Correlation-Id` + `X-User-Id` from incoming request
   - `MDC.put("correlationId", ...)` + `MDC.put("userId", ...)`
   - Clear in `finally` block

3. Confirm all services expose `GET /actuator/health` with DB + Kafka liveness indicators

4. **account-service:** every balance mutation logs `accountId`, `operation`, `amount`, `balanceBefore`, `balanceAfter` at `INFO`

5. **ledger-service:** every state transition logs `transactionId`, `fromStatus`, `toStatus`, `durationMs` at `INFO`

6. **webhook-service:** every outbox publish attempt logs `webhookEventId`, `attempt`, `kafkaTopic`, `success/failure`

#### Hardening

7. All internal service endpoints validate `X-Internal-Secret` header — prevents bypass even within the Docker bridge network

8. Review all `@Transactional` boundaries — ensure **no transaction spans an HTTP call** (holding a DB connection during `RestClient` calls causes connection pool exhaustion under load)

9. Kafka ledger consumer — verify `ack-mode=MANUAL`, `enable-auto-commit=false`; explicit ACK only after DB commit

10. Gateway: add global response headers:
    - `X-Content-Type-Options: nosniff`
    - `X-Frame-Options: DENY`

#### Docker Compose Finalization

11. Uncomment all service containers; add `depends_on: condition: service_healthy` chains; mount `./keys` as read-only volume into `auth-service`; inject all secrets via `.env`

12. Add `restart: on-failure` to all application containers

#### Full Integration Test Suite

| Test | Services Used | What is Verified |
|---|---|---|
| Auth E2E | Testcontainers: Postgres + Kafka; WireMock for account-service | signup → verify email → OTP → JWT; account-service called; `mail.otp` Kafka event published |
| Account concurrency | Testcontainers: Postgres | 100 concurrent credits → correct final balance; bidirectional transfers → no deadlock, no negative balance |
| Deposit async E2E | Testcontainers: Postgres + Kafka; WireMock for mock + account | POST deposit → PENDING → publish `DEPOSIT_SUCCESS` webhook event → consume in ledger → COMPLETED, account credited |
| External transfer Saga | Testcontainers: Postgres + Kafka | Initiate → hold reserved → publish `TRANSFER_FAILURE` → hold released, txn FAILED |
| Expiry job | Testcontainers: Postgres | Insert `PROCESSING_EXTERNAL` > 24h old → trigger job → assert EXPIRED + hold released |

---

## 🗺️ Service Communication Map

| From | To | Protocol | Trigger |
|---|---|---|---|
| Frontend | API Gateway | HTTP | All user actions |
| Frontend (browser) | auth-service | HTTP redirect (via gateway route) | Start Google OAuth2 login (`/oauth2/authorization/google`) |
| auth-service | Google OAuth2 Provider | HTTPS | Authorization code flow: auth request + token/userinfo exchange |
| Google OAuth2 Provider | auth-service | HTTPS redirect | OAuth2 callback (`/login/oauth2/code/google`) |
| API Gateway | auth-service | HTTP (route) | `/auth/**` |
| API Gateway | ledger-service | HTTP (route) | `/transactions/**` |
| API Gateway | webhook-service | HTTP (route, HMAC verified) | `/webhooks/**` |
| **auth-service** | **account-service** | **HTTP (REST)** | After email verification → create account |
| **auth-service** | **mail-service** | **Kafka `mail.otp`** | Signup + OTP events |
| **ledger-service** | **account-service** | **HTTP (REST)** | Every balance operation |
| **ledger-service** | **mock-service** | **HTTP (REST)** | Create payment session, initiate transfer |
| **ledger-service** | **mock-service** | **HTTP (callback)** | Exponential-backoff partner callback |
| **ledger-service** | **mail-service** | **Kafka `mail.transaction-notification`** | COMPLETED / FAILED terminal states |
| **webhook-service** | **Kafka `webhook.incoming`** | **Kafka (Outbox producer)** | Outbox publisher every 5s |
| **ledger-service** | **Kafka `webhook.incoming`** | **Kafka (consumer)** | Process async results |
| **mail-service** | **Kafka `mail.otp` + `mail.transaction-notification`** | **Kafka (consumer)** | Email delivery |
| **mock-service** | **API Gateway** | **HTTP (webhook + HMAC)** | Payment/transfer result callbacks |

---

## 📦 Spring Boot Dependency Quick Reference (start.spring.io)

### Core — Select for all services with a DB
> Spring Web · Spring Data JPA · PostgreSQL Driver · Spring Security · Spring Boot Actuator · Validation · Lombok · Flyway Migration

### Per-Service Selection Guide

| Service | Add These | Remove These from Core |
|---|---|---|
| `api-gateway` | Gateway, Spring Reactive Web, OAuth2 Resource Server, Spring Data Reactive Redis | Spring Web, JPA, PostgreSQL Driver, Flyway, Security |
| `auth-service` | OAuth2 Resource Server, OAuth2 Client, Spring for Apache Kafka | — |
| `account-service` | *(core only)* | — |
| `ledger-service` | Spring for Apache Kafka | — |
| `webhook-service` | Spring for Apache Kafka | — |
| `mail-service` | Spring for Apache Kafka, Java Mail Sender, Thymeleaf | Spring Web, JPA, PostgreSQL Driver, Flyway, Security |
| `mock-service` | Thymeleaf | Spring Security |
| `common` | Lombok only — plain Maven module, NOT a Spring Boot app | All starters |

### Add Manually to `pom.xml` (not on start.spring.io)

| Library | Services |
|---|---|
| `org.mapstruct:mapstruct` + `mapstruct-processor` | account-service, ledger-service |
| `net.logstash.logback:logstash-logback-encoder` | All Java services |
| `org.springframework.retry:spring-retry` | ledger-service (for `@Retryable` callbacks) |

---

*This plan is designed to be followed phase-by-phase. Each phase produces a runnable, testable increment. Do not skip phases — each one is a dependency for the next.*

