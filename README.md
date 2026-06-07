# 🏦 Banking App — Microservices Banking System

A production-grade, microservices-based banking platform built with **Spring Boot**, **Spring Cloud Gateway**, **Apache Kafka**, and **PostgreSQL**. The system supports user authentication (email + OTP), single account per user, strongly consistent internal transactions, asynchronous external payment flows, an immutable ledger, and secure HMAC-signed webhooks.

---

## 📑 Table of Contents

1. [Architecture Overview](#architecture-overview)
2. [Services Breakdown](#services-breakdown)
3. [Tech Stack](#tech-stack)
4. [Security Design](#security-design)
5. [Full Workflow Descriptions](#full-workflow-descriptions)
6. [Database Schema Summary](#database-schema-summary)
7. [Kafka Topics Reference](#kafka-topics-reference)
8. [Concurrency Control](#concurrency-control)
9. [Cron Jobs](#cron-jobs)
10. [Project Structure](#project-structure)
11. [Prerequisites](#prerequisites)
12. [Quick Start](#quick-start)
13. [Environment Variables Reference](#environment-variables-reference)
14. [API Reference](#api-reference)
15. [Testing Strategy](#testing-strategy)
16. [Design Patterns & Decisions](#design-patterns--decisions)
17. [Observability](#observability)

---

## Architecture Overview

```
                        ┌─────────────────────────────┐
                        │   bank-service (Frontend)   │
                        │        React SPA            │
                        └──────────────┬──────────────┘
                                       │  HTTP
                                       ▼
                   ┌───────────────────────────────────┐
                   │           API Gateway             │
                   │  (Spring Cloud Gateway / WebFlux) │
                   │  • JWT Validation (RSA Public Key)│
                   │  • HMAC Webhook Verification      │
                   │  • Rate Limiting (Redis)          │
                   │  • Correlation ID injection       │
                   │  • Request Routing                │
                   └──────┬────────────────────────────┘
                          │
                          │
                          │        ┌──────────────────┐
                          │        │  mock-service    │
                          │        │  • Payment UI    │
                          │        │  • External Bank │
                          │        │  • HMAC Signer   │
                          │        └─────────┬────────┘
                          │                  │ (webhook routes)
                          │                  ▼
          ┌───────────────┼────────────────────────────────┐
          │               │                │               │
          ▼               ▼                ▼               ▼
  ┌──────────────┐ ┌──────────────┐ ┌──────────────┐ ┌──────────────┐
  │ auth-service │ │account-svc   │ │ledger-service│ │webhook-svc   │
  │              │ │              │ │              │ │              │
  │ • Signup     │ │• Balances    │ │• Transactions│ │• Outbox Pat. │
  │ • OTP Login  │ │• available   │ │• State FSM   │ │• Retry Kafka │
  │ • JWT Issue  │ │  balance     │ │• Idempotency │ │• HMAC audit  │
  │ • JWKS       │ │• held_balance│ │• Sagas       │ └──────┬───────┘
  │ • Email Vfy  │ │• PESSIMISTIC │ │• Cron jobs   │        │ Kafka
  └──────┬───────┘ │  WRITE lock  │ │• Callbacks   │        ▼
         │ Kafka   └──────────────┘ └──────┬───────┘ ┌──────────────┐
         ▼                                 │ Kafka   │ mail-service │
  ┌──────────────┐                         ▼         │              │
  │ mail-service │◄────────────────────────┘         │• OTP emails  │
  │              │                                   │• Txn alerts  │
  │ • Thymeleaf  │                                   │• Thymeleaf   │
  │ • SMTP       │                                   └──────────────┘
  └──────────────┘

Infrastructure:
  PostgreSQL × 5 (one DB per service)
  Apache Kafka + Zookeeper
  Redis (gateway rate limiting)
  Mailhog (dev SMTP) / Brevo (prod email delivery)
```

---

## Services Breakdown

### 🌐 Public-Facing Services

#### 1. `bank-service` (Frontend)
- **Type:** React 18 SPA (Vite + Tailwind CSS)
- **Purpose:** All user-facing screens
- **Screens:** Signup → Email verification → OTP login → Dashboard (balance) → Transaction history → Deposit → Withdraw → Internal transfer → External transfer
- **Key Behaviour:**
  - Generates `Idempotency-Key` (UUID) per transaction form submit
  - Polls `/transactions/{id}/status` every 3s for async flows
  - JWT stored in memory (AuthContext), not localStorage
  - Redirected to mock payment UI for deposits; returns with `?status=&transactionId=`

#### 2. `api-gateway`
- **Type:** Spring Cloud Gateway (Reactive / Netty)
- **Purpose:** Single entry point; authentication, verification, routing
- **Responsibilities:**
  - Route all traffic to appropriate internal services
  - Validate RSA JWTs via JWK Set URI auto-fetched from auth-service
  - Verify HMAC signatures on all `/webhooks/**` routes
  - Apply Redis-backed rate limiting per user/IP
  - Inject `X-Correlation-Id`, strip untrusted internal headers from external clients
  - Enrich authenticated requests with `X-User-Id`, `X-User-Email` headers
- **No business logic, No DB access**

#### 3. `mock-service`
- **Type:** Spring Boot Web + Thymeleaf
- **Purpose:** Simulate both a payment gateway and an external bank
- **Responsibilities:**
  - Create payment sessions with a browser-accessible pay/cancel UI
  - On pay/cancel, sign body with HMAC and call gateway webhook endpoints
  - Simulate external bank transfers (async, 3–5s delay, then webhook)
  - Simulate incoming transfers from external bank
  - Receive ledger callback at `POST /mock/callback`
- **Port:** 8090 (host-exposed for browser testing)

---

### 🔒 Internal Services

#### 4. `auth-service`
- **Type:** Spring Boot Web
- **Port:** 8081
- **Purpose:** Identity management and token issuance
- **Responsibilities:**
  - User signup with email + BCrypt-hashed password
  - Email verification via UUID token link (expires 24h)
  - OTP login: generate 6-digit OTP (BCrypt-hashed in DB), publish to `mail.otp` Kafka topic
  - OTP rate limiting: max 5 OTP requests per 15 min per user
  - Issue RSA-signed JWTs (`sub`=userId, `email`, `iat`, `exp`)
  - Expose JWK Set at `GET /.well-known/jwks.json` for gateway
  - After email verification: REST call to account-service to provision account
- **DB:** `auth_db` (users, email_verification_tokens, otp_codes)

#### 5. `account-service`
- **Type:** Spring Boot Web
- **Port:** 8082 (internal only)
- **Purpose:** The single source of truth for user balances
- **Responsibilities:**
  - Create account per user (1:1)
  - Track `available_balance` and `held_balance` separately
  - Enforce `available_balance >= 0` at both application and DB CHECK constraint level
  - All balance mutations use `SELECT ... FOR UPDATE` (pessimistic write lock)
  - Deadlock prevention: always lock accounts in consistent UUID-order for multi-account operations
  - Operations: `debit`, `credit`, `reserve` (→ hold), `release` (hold → available), `finalize` (hold → gone), `transfer` (atomic debit+credit)
- **DB:** `account_db` (accounts)

#### 6. `ledger-service`
- **Type:** Spring Boot Web + Kafka Consumer
- **Port:** 8083 (internal)
- **Purpose:** Core financial brain; owns the transaction lifecycle
- **Responsibilities:**
  - Create and manage all transactions with a strict state machine
  - Enforce idempotency via `Idempotency-Key` header + DB UNIQUE constraint
  - Orchestrate all payment flows (deposit, withdraw, transfer)
  - Consume `webhook.incoming` Kafka events to complete async flows
  - Run Saga compensation (release hold on external transfer failure)
  - Publish `mail.transaction-notification` on terminal states
  - POST to partner `callback_url` with exponential backoff retry
  - CRON: expire stale `PROCESSING_EXTERNAL` transactions; daily reconciliation
- **DB:** `ledger_db` (transactions, transaction_events)
- **Immutable ledger:** `transaction_events` table — INSERT only, never UPDATE/DELETE

#### 7. `webhook-service`
- **Type:** Spring Boot Web + Kafka Producer
- **Port:** 8085 (internal)
- **Purpose:** Reliable webhook ingestion with Outbox Pattern
- **Responsibilities:**
  - Receive HMAC-verified webhook calls from gateway
  - Persist `WebhookEvent` + `OutboxEvent` in a single DB transaction (atomicity guarantee)
  - Scheduled Outbox Publisher polls every 5s, sends to `webhook.incoming` Kafka topic, marks published
  - Retry Kafka publish up to 10 times before marking event FAILED
  - Store original HMAC signature for audit
- **DB:** `webhook_db` (webhook_events, outbox_events)

#### 8. `mail-service`
- **Type:** Spring Boot (no web server needed)
- **Purpose:** Async email delivery
- **Responsibilities:**
  - Consume `mail.otp` events → send OTP or verification emails
  - Consume `mail.transaction-notification` events → send transaction alerts
  - Thymeleaf HTML templates for all email types
  - Dead-Letter Topic (DLT) for failed deliveries after 3 retries
  - **Dev SMTP:** Mailhog (all emails visible at http://localhost:8025)
  - **Prod delivery:** Brevo transactional email API

---

## Tech Stack

| Layer | Technology |
|---|---|
| **Language** | Java 21 |
| **Framework** | Spring Boot 3.3.x |
| **Service Mesh** | Spring Cloud 2023.0.x |
| **Gateway** | Spring Cloud Gateway (WebFlux / Netty) |
| **Security** | Spring Security + OAuth2 Resource Server (JWT / RSA) |
| **Messaging** | Apache Kafka (confluent 7.6) + Zookeeper |
| **Database** | PostgreSQL 16 |
| **ORM** | Spring Data JPA (Hibernate) |
| **Migrations** | Flyway |
| **DTO Mapping** | MapStruct |
| **Build** | Maven (multi-module monorepo) |
| **Containerisation** | Docker + Docker Compose |
| **Frontend** | React 18 + Vite + Tailwind CSS + React Query |
| **Testing** | JUnit 5, Mockito, Testcontainers, WireMock |
| **Logging** | Logback (ledger-service includes `logstash-logback-encoder` dependency; structured JSON logging is available where configured) |
| **Rate Limiting** | Redis 7 (via Spring Data Reactive Redis) |
| **Dev Email** | Mailhog |
| **Prod Email** | Brevo Transactional Email API |

---

## Security Design

### 🔑 A. JWT — RSA-Based Authentication

```
Auth Service                   API Gateway
─────────────────────────────────────────────────────
[Private Key]  →  signs JWT    [Public Key / JWKS]
                                    │
                               Verifies:
                               • RSA signature
                               • exp (expiry)
                               • iss (issuer)
                                    │
                               Injects headers:
                               X-User-Id: {uuid}
                               X-User-Email: {email}
                                    │
                               Downstream services
                               trust X-User-Id header
                               (private network only)
```

- **Why RSA?** No shared secret between gateway and auth-service. Private key never leaves auth-service. Public key auto-fetched via JWK Set URI.
- **Key generation:** `openssl genrsa -out private.pem 2048` + `openssl rsa -in private.pem -pubout -out public.pem`
- **JWT Claims:** `sub` (userId), `email`, `iat`, `exp` (1h default), `iss`
- **Spoofing prevention:** Gateway strips `X-User-Id` and `X-User-Email` from any incoming external request before applying its own headers.

### 🔐 B. Webhook Security — HMAC-SHA256

```
Mock Service                   API Gateway
─────────────────────────────────────────────────────
Body: { ... }                  X-Webhook-Signature
HMAC-SHA256(secret, body) →    header received
as hex string                       │
                               Recompute HMAC
                               MessageDigest.isEqual()  ← constant-time comparison
                               (prevents timing attacks)
                                    │
                               ✓ Match  → forward to webhook-service
                               ✗ Mismatch → 401 Unauthorized
```

- **Secret:** Shared via env var `WEBHOOK_HMAC_SECRET`. Never hardcoded.
- **Header format:** `X-Webhook-Signature: sha256={hex_digest}`
- **Body caching:** Gateway caches request body before HMAC check so it can be re-streamed downstream.

### 🛡️ Security Boundaries

```
INTERNET
    │
    ▼
API Gateway  ←── HMAC ──► Mock Service
    │
    │  JWT-protected routes
    ▼
INTERNAL NETWORK (Docker bridge)
  auth-service
  account-service      ← network-isolated, no gateway route
  ledger-service       ← network-isolated, no gateway route
  webhook-service      ← only reachable via gateway webhook routes
  mail-service         ← no HTTP, Kafka only
```

### 🔒 C. Password & OTP Security
- **Passwords:** BCrypt hashed (strength 12)
- **OTP codes:** BCrypt hashed before storage — even with DB access, codes cannot be reversed
- **Verification tokens:** `UUID.randomUUID()` — 128-bit cryptographically random

---

## Full Workflow Descriptions

### 🔐 0. Authentication Flows

#### Signup + email verification
```mermaid
sequenceDiagram
    participant Frontend
    participant Gateway
    participant Auth as auth-service
    participant Mail as mail-service
    participant Account as account-service

    Frontend->>Gateway: POST /auth/signup
    Gateway->>Auth: forward request
    Auth->>Mail: publish VERIFY_EMAIL event (Kafka)
    Mail-->>Frontend: verification email

    Frontend->>Gateway: GET /auth/verify-email?token=...
    Gateway->>Auth: forward request
    Auth->>Account: provision account
    Auth-->>Frontend: verified
```

#### OTP login + logout (access-token-only)
```mermaid
sequenceDiagram
    participant Frontend
    participant Gateway
    participant Auth as auth-service
    participant Mail as mail-service

    Frontend->>Gateway: POST /auth/login/initiate
    Gateway->>Auth: forward request
    Auth->>Mail: publish OTP_LOGIN event (Kafka)
    Mail-->>Frontend: OTP email

    Frontend->>Gateway: POST /auth/login/verify-otp
    Gateway->>Auth: forward request
    Auth-->>Frontend: {accessToken, tokenType, expiresIn}

    Frontend->>Gateway: POST /auth/logout
    Gateway->>Auth: forward request
    Auth-->>Frontend: 200 logged out
```

### 💰 1. Deposit (via Payment Gateway)

```
Frontend ──POST /transactions (type=DEPOSIT)──► Gateway ──► Ledger
    │                                                           │
    │                                                   Create PENDING txn
    │                                                   Call mock-service:
    │                                                   POST /mock/payment/create-session
    │                                                           │
    │◄──────── { paymentUrl: /mock/payment/{sessionId} } ──────┘
    │
    │  Opens paymentUrl in browser
    ▼
Mock Payment UI (browser)
    │  User clicks "Pay Now"
    ▼
Mock Service ──HMAC-signed POST /webhooks/deposit-callback──► Gateway
                                                                    │
                                                           webhook-service
                                                           (saves + outbox)
                                                                    │ Kafka
                                                                    ▼
                                                           ledger-service
                                                           (WebhookEventConsumer)
                                                                    │
                                                           Account.credit(amount)
                                                           Transaction → COMPLETED
                                                           Publish mail notification
                                                           POST callback to mock-service
```

The deposit flow is intentionally split into two legs to isolate external uncertainty from internal consistency. In leg 1, `ledger-service` creates a `PENDING` transaction and returns a payment URL, so the client can redirect immediately without waiting on external payment confirmation. In leg 2, completion happens only after an HMAC-verified webhook is durably stored by `webhook-service` and published to Kafka via outbox. `ledger-service` then credits the account and transitions the transaction to `COMPLETED`, ensuring balances only change after a reliable callback path.

### 💸 2. Withdrawal

```
Frontend ──POST /transactions (type=WITHDRAW)──► Gateway ──► Ledger
                                                                 │
                                                        Account.debit(amount)
                                                              │ success
                                                        Transaction → COMPLETED
                                                        Publish mail notification
```

Withdraw remains synchronous because all dependencies are internal and strongly consistent. `ledger-service` calls `account-service`, which acquires a row lock (`SELECT ... FOR UPDATE`), validates available funds, and updates balance in one DB transaction. If debit succeeds, transaction status becomes `COMPLETED`; if `available_balance < amount`, `account-service` returns 422 and `ledger-service` marks it `FAILED`. This gives immediate user feedback while preventing overspending.

### 🔁 3. Same-Bank Internal Transfer

```
Frontend ──POST /transactions (type=TRANSFER_INTERNAL, targetUserId=X)──► Ledger
                                                                                │
                                                                  Account.transfer(from, to, amount)
                                                                  (single @Transactional, PESSIMISTIC_WRITE
                                                                   on both accounts, lower UUID locked first)
                                                                                │
                                                                  Transaction → COMPLETED (both sides)
                                                                  Publish mail notification
```

Internal transfer is executed as one atomic operation in `account-service`. Both source and destination accounts are locked in deterministic UUID order to avoid deadlocks in concurrent opposite-direction transfers. Debit and credit happen inside the same transaction, so either both persist or both roll back. `ledger-service` records the lifecycle in `transaction_events`, while `account-service` remains the source of truth for balances.

### 🌍 4. Other-Bank Transfer (Async Saga)

**Phase 1 — Initiation:**
```
Frontend ──POST /transactions (type=TRANSFER_EXTERNAL_OUT)──► Ledger
                                                                    │
                                                       Account.reserve(amount)  ← available→held
                                                       Call mock-service:
                                                       POST /mock/bank/transfer/initiate
                                                                    │
                                                       Transaction → PROCESSING_EXTERNAL
                                                                    │
                                               ◄── { referenceId } ─┘
                                           (Client polls /transactions/{id}/status)
```

In the initiation phase, `ledger-service` does not immediately debit final funds. It first reserves money (`available -> held`) through `account-service`, then starts the external transfer with `mock-service`, and marks the transaction `PROCESSING_EXTERNAL`. This prevents double spending while waiting for an external system that may respond later or fail.

**Phase 2 — Webhook Result:**
```
Mock Service ──(async, 3-5s delay)──► HMAC POST /webhooks/transfer-callback
                                                    │
                                          webhook-service (outbox)
                                                    │ Kafka
                                                    ▼
                                          ledger-service consumer
                                                    │
                              ┌─────────────────────┴──────────────────────┐
                              │ SUCCESS                                FAILURE/TIMEOUT
                              │                                             │
                   Account.finalizeHold()                    Account.releaseHold()
                   (held → gone, deducted)                   (held → available, refunded)
                   Transaction → COMPLETED                   Transaction → FAILED
                   POST callback → mock-service              POST callback → mock-service
```

In the webhook phase, the event is HMAC-verified at gateway, persisted with outbox in `webhook-service`, and consumed by `ledger-service` from Kafka. On success, `finalizeHold` makes the reservation permanent and transaction becomes `COMPLETED`; on failure, `releaseHold` refunds held funds and transaction becomes `FAILED`. This is a Saga pattern: no distributed XA transaction, but deterministic compensation on failure.

### 🏦 5. Incoming Transfer (External Bank → Our System)

```
Mock Bank ──HMAC POST /webhooks/transfer-callback (eventType=INCOMING_TRANSFER)──► Gateway
                                                                                         │
                                                                               webhook-service (outbox)
                                                                                         │ Kafka
                                                                                         ▼
                                                                               ledger-service consumer
                                                                                         │
                                                                               Validate target account
                                                                               Account.credit(amount)
                                                                               Create TRANSFER_EXTERNAL_IN txn → COMPLETED
                                                                               POST callback → mock-service (ACK)
                                                                               Publish mail notification
```

Incoming transfer processing is asynchronous so external callers get a fast acknowledgment path while reliability is preserved. `webhook-service` stores the event first, then publishes to Kafka; `ledger-service` validates account and idempotency, credits via `account-service`, and creates an internal `TRANSFER_EXTERNAL_IN` transaction. Final callback maps external and internal transaction IDs for partner traceability.

### 📞 6. Partner Callback (Ledger → Mock Service)

```
ledger-service ──POST {callbackUrl} {status, internalTxnId, externalTxnId}──►
                                                                              │ if fails:
                                                                              retry exponential backoff
                                                                              attempts: 1s, 2s, 4s, 8s, 16s
                                                                              max 5 attempts → log FAILED
```

Partner callback is treated as a reliability concern, not a blocking business step. `ledger-service` sends final status after terminal state and retries with exponential backoff for transient network failures. Each attempt is logged with correlation and transaction IDs, and after max retries the callback is marked failed for operational follow-up without rolling back financial state.

---

## Database Schema Summary

### auth_db

**`users`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | `gen_random_uuid()` |
| `email` | VARCHAR(255) UNIQUE | |
| `password_hash` | VARCHAR(255) | BCrypt strength 12 |
| `email_verified` | BOOLEAN | DEFAULT FALSE |
| `created_at` | TIMESTAMPTZ | DEFAULT NOW() |
| `updated_at` | TIMESTAMPTZ | DEFAULT NOW() |
| `version` | INTEGER | Optimistic lock, DEFAULT 0 |

**`email_verification_tokens`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `user_id` | UUID FK→users | ON DELETE CASCADE |
| `token` | VARCHAR(255) UNIQUE | `UUID.randomUUID()` |
| `expires_at` | TIMESTAMPTZ | +24h from creation |
| `used` | BOOLEAN | DEFAULT FALSE |
| `created_at` | TIMESTAMPTZ | |

**`otp_codes`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `user_id` | UUID FK→users | ON DELETE CASCADE |
| `code_hash` | VARCHAR(255) | BCrypt hash of 6-digit code |
| `expires_at` | TIMESTAMPTZ | +10 min |
| `used` | BOOLEAN | DEFAULT FALSE |
| `attempts` | INTEGER | DEFAULT 0; max 5 before invalidation |
| `created_at` | TIMESTAMPTZ | |

---

### account_db

**`accounts`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `user_id` | UUID UNIQUE | 1:1 with user |
| `available_balance` | DECIMAL(19,2) | CHECK >= 0 |
| `held_balance` | DECIMAL(19,2) | CHECK >= 0 |
| `currency` | VARCHAR(3) | DEFAULT 'INR' |
| `status` | VARCHAR(20) | ACTIVE / SUSPENDED / CLOSED |
| `created_at` | TIMESTAMPTZ | |
| `updated_at` | TIMESTAMPTZ | |
| `version` | INTEGER | Optimistic lock, DEFAULT 0 |

---

### ledger_db

**`transactions`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `idempotency_key` | VARCHAR(255) UNIQUE | From `Idempotency-Key` header |
| `account_id` | UUID | Logical FK (no DB constraint) |
| `user_id` | UUID | |
| `type` | VARCHAR(30) | DEPOSIT / WITHDRAW / TRANSFER_INTERNAL / TRANSFER_EXTERNAL_OUT / TRANSFER_EXTERNAL_IN |
| `status` | VARCHAR(30) | PENDING / PROCESSING / PROCESSING_EXTERNAL / COMPLETED / FAILED / EXPIRED |
| `amount` | DECIMAL(19,2) | CHECK > 0 |
| `currency` | VARCHAR(3) | DEFAULT 'INR' |
| `description` | VARCHAR(500) | |
| `target_account_id` | UUID | For internal transfers |
| `partner_reference_id` | VARCHAR(255) | External bank / mock session reference |
| `callback_url` | VARCHAR(500) | Partner callback URL |
| `metadata` | JSONB | paymentUrl, session IDs, etc. |
| `created_at` | TIMESTAMPTZ | |
| `updated_at` | TIMESTAMPTZ | |
| `version` | INTEGER | Optimistic lock, DEFAULT 0 |

**`transaction_events`** *(immutable — INSERT only)*
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | |
| `transaction_id` | UUID FK | |
| `event_type` | VARCHAR(50) | CREATED / STATUS_CHANGED / ACCOUNT_DEBITED / HOLD_RESERVED / HOLD_RELEASED / HOLD_FINALIZED / COMPLETED / FAILED / EXPIRED |
| `from_status` | VARCHAR(30) | |
| `to_status` | VARCHAR(30) | |
| `payload` | JSONB | Additional context |
| `created_at` | TIMESTAMPTZ | All columns `updatable=false` in JPA |

---

### webhook_db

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

Index on `(published, created_at)` for efficient outbox polling.

---

### mock_db

**`payment_sessions`**
| Column | Type | Notes |
|---|---|---|
| `id` | UUID PK | Session ID, in payment URL |
| `amount` | DECIMAL(19,2) | |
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
| `amount` | DECIMAL(19,2) | |
| `currency` | VARCHAR(3) | |
| `status` | VARCHAR(20) | PENDING / SUCCESS / FAILED |
| `created_at` | TIMESTAMPTZ | |

---

## Kafka Topics Reference

| Topic | Producer | Consumer(s) | Payload Type | Purpose |
|---|---|---|---|---|
| `mail.otp` | auth-service | mail-service | `OtpMailEvent` | OTP + email verification emails |
| `mail.transaction-notification` | ledger-service | mail-service | `TransactionNotificationEvent` | Transaction status emails |
| `webhook.incoming` | webhook-service (Outbox) | ledger-service | `WebhookReceivedEvent` | Payment gateway / bank callbacks |

### Payload Schemas (shared `common` module)

**`OtpMailEvent`**
```json
{
  "userId": "uuid",
  "email": "user@example.com",
  "emailType": "OTP_LOGIN | VERIFY_EMAIL",
  "otpCode": "123456",
  "verificationLink": "https://...",
  "expiresAt": "2026-04-12T10:30:00Z"
}
```

**`TransactionNotificationEvent`**
```json
{
  "userId": "uuid",
  "email": "user@example.com",
  "transactionId": "uuid",
  "type": "DEPOSIT",
  "amount": "500.00",
  "currency": "INR",
  "status": "COMPLETED",
  "timestamp": "2026-04-12T10:30:00Z"
}
```

**`WebhookReceivedEvent`**
```json
{
  "webhookEventId": "uuid",
  "source": "MOCK_PAYMENT_GATEWAY | MOCK_EXTERNAL_BANK",
  "eventType": "DEPOSIT_SUCCESS | TRANSFER_SUCCESS | TRANSFER_FAILURE | INCOMING_TRANSFER",
  "rawPayload": "{...original JSON body...}"
}
```

---

## Concurrency Control

### Account Service Strategy

**Primary: Pessimistic Write Locking**
```java
@Lock(LockModeType.PESSIMISTIC_WRITE)
@Query("SELECT a FROM Account a WHERE a.id = :id")
Optional<Account> findByIdForUpdate(@Param("id") UUID id);
```
Translates to `SELECT ... FOR UPDATE` in PostgreSQL. Every balance mutation acquires an exclusive row lock within the transaction.

**Secondary: Optimistic Locking**
```java
@Version
private int version;
```
`@Version` field acts as a final safety net — catches any concurrent modifications that bypass the pessimistic lock.

**Deadlock Prevention (Multi-Account Operations)**
```
// For internal transfer: always lock accounts in UUID lexicographic order
if (fromId.compareTo(toId) < 0) {
    lock(from); lock(to);
} else {
    lock(to); lock(from);
}
```
This prevents deadlock when two concurrent threads attempt `A→B` and `B→A` transfers simultaneously.

**DB-Level Safety Net**
```sql
available_balance DECIMAL(19,2) NOT NULL CHECK (available_balance >= 0),
held_balance      DECIMAL(19,2) NOT NULL CHECK (held_balance >= 0)
```
Even a bug in application logic cannot produce a negative balance.

---

## Cron Jobs

### Ledger Service

| Job | Schedule | Action |
|---|---|---|
| `TransactionExpiryJob` | Every 5 minutes | Find `PROCESSING_EXTERNAL` transactions older than 24h → call `account-service.releaseHold()` → mark `EXPIRED` → append `TransactionEvent` → send mail notification |
| `ReconciliationJob` | Daily at 02:00 | Find `PENDING` transactions stuck > 2h → log alert / send admin notification |

### Webhook Service

| Job | Schedule | Action |
|---|---|---|
| `OutboxPublisher` | Every 5 seconds | Find `outbox_events` where `published=false` → `KafkaTemplate.send()` → mark `published=true` → update `webhook_events.status=PUBLISHED`. On Kafka failure: increment `retry_count`; after 10 failures → `FAILED` |

---

## Project Structure

```
banking-app/
├── pom.xml                          # Maven parent POM (multi-module)
├── docker-compose.yml               # Full-stack local development
├── .env.example                     # All environment variables (template)
├── .gitignore
├── scripts/
│   └── generate-keys.sh             # Generates RSA keypair for auth-service
├── keys/                            # RSA PEM files (gitignored, mounted as volume)
│   ├── private.pem
│   └── public.pem
│
├── common/                          # Shared library (Kafka event POJOs, DTOs)
│   └── src/main/java/.../common/
│       ├── event/
│       │   ├── OtpMailEvent.java
│       │   ├── TransactionNotificationEvent.java
│       │   └── WebhookReceivedEvent.java
│       ├── dto/
│       │   └── ApiResponse.java
│       └── exception/
│           ├── ResourceNotFoundException.java
│           └── BusinessException.java
│
├── api-gateway/
│   ├── src/main/java/.../gateway/
│   │   ├── config/
│   │   │   ├── GatewayRoutesConfig.java
│   │   │   ├── SecurityConfig.java
│   │   │   └── RateLimiterConfig.java
│   │   └── filter/
│   │       ├── JwtAuthenticationFilter.java
│   │       ├── HmacVerificationFilter.java
│   │       ├── CorrelationIdFilter.java
│   │       └── LoggingFilter.java
│   ├── src/main/resources/application.yml
│   └── Dockerfile
│
├── auth-service/
│   ├── src/main/java/.../auth/
│   │   ├── config/
│   │   │   └── RsaKeyConfig.java      # Loads RSA keypair, exposes JwtEncoder + JWKSet beans
│   │   ├── entity/
│   │   │   ├── User.java
│   │   │   ├── EmailVerificationToken.java
│   │   │   └── OtpCode.java
│   │   ├── service/
│   │   │   ├── AuthService.java
│   │   │   ├── TokenService.java      # JWT issuance (NimbusJwtEncoder)
│   │   │   ├── OtpService.java
│   │   │   └── EmailVerificationService.java
│   │   ├── controller/
│   │   │   ├── AuthController.java
│   │   │   └── JwksController.java    # GET /.well-known/jwks.json
│   │   └── kafka/
│   │       └── MailEventProducer.java
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/
│   │       ├── V1__create_users_table.sql
│   │       ├── V2__create_email_verification_tokens_table.sql
│   │       └── V3__create_otp_codes_table.sql
│   └── Dockerfile
│
├── account-service/
│   ├── src/main/java/.../account/
│   │   ├── entity/Account.java
│   │   ├── repository/AccountRepository.java
│   │   ├── service/AccountService.java
│   │   ├── controller/AccountController.java  # /internal/accounts/**
│   │   └── mapper/AccountMapper.java          # MapStruct
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/
│   │       ├── V1__create_accounts_table.sql
│   │       └── V2__add_accounts_indexes.sql
│   └── Dockerfile
│
├── ledger-service/
│   ├── src/main/java/.../ledger/
│   │   ├── entity/
│   │   │   ├── Transaction.java
│   │   │   └── TransactionEvent.java       # @Column(updatable=false) — immutable
│   │   ├── enums/
│   │   │   ├── TransactionType.java
│   │   │   └── TransactionStatus.java
│   │   ├── service/
│   │   │   ├── TransactionService.java     # State machine
│   │   │   ├── DepositService.java
│   │   │   ├── WithdrawalService.java
│   │   │   ├── InternalTransferService.java
│   │   │   ├── ExternalTransferService.java
│   │   │   ├── WebhookProcessingService.java
│   │   │   ├── CallbackService.java        # Exponential backoff
│   │   │   ├── TransactionExpiryJob.java   # @Scheduled
│   │   │   └── ReconciliationJob.java      # @Scheduled
│   │   ├── client/
│   │   │   ├── AccountServiceClient.java
│   │   │   └── MockServiceClient.java
│   │   ├── kafka/
│   │   │   ├── WebhookEventConsumer.java
│   │   │   └── TransactionEventProducer.java
│   │   └── controller/
│   │       └── TransactionController.java  # /transactions/**
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/
│   │       ├── V1__create_transactions_table.sql
│   │       ├── V2__create_transaction_events_table.sql
│   │       └── V3__add_transactions_indexes.sql
│   └── Dockerfile
│
├── webhook-service/
│   ├── src/main/java/.../webhook/
│   │   ├── entity/
│   │   │   ├── WebhookEvent.java
│   │   │   └── OutboxEvent.java
│   │   ├── service/
│   │   │   └── WebhookIngestionService.java  # @Transactional save both entities
│   │   ├── kafka/
│   │   │   ├── OutboxPublisher.java           # @Scheduled
│   │   │   └── WebhookEventProducer.java
│   │   └── controller/
│   │       └── WebhookController.java         # /webhooks/**
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/
│   │       ├── V1__create_webhook_events_table.sql
│   │       └── V2__create_outbox_events_table.sql
│   └── Dockerfile
│
├── mail-service/
│   ├── src/main/java/.../mail/
│   │   ├── consumer/
│   │   │   ├── MailEventConsumer.java
│   │   │   └── TransactionNotificationConsumer.java
│   │   └── service/
│   │       └── MailService.java
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── templates/
│   │       ├── otp-email.html
│   │       ├── verify-email.html
│   │       └── transaction-notification.html
│   └── Dockerfile
│
├── mock-service/
│   ├── src/main/java/.../mock/
│   │   ├── service/
│   │   │   ├── PaymentService.java
│   │   │   ├── TransferService.java
│   │   │   ├── HmacSigningService.java
│   │   │   └── WebhookNotificationService.java
│   │   └── controller/
│   │       ├── PaymentController.java
│   │       ├── TransferController.java
│   │       └── CallbackController.java
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── templates/payment.html
│   └── Dockerfile
│
└── frontend/
    ├── src/
    │   ├── context/AuthContext.jsx
    │   ├── api/
    │   │   ├── authApi.js
    │   │   └── transactionApi.js
    │   ├── pages/
    │   │   ├── SignupPage.jsx
    │   │   ├── OtpLoginPage.jsx
    │   │   ├── DashboardPage.jsx
    │   │   ├── TransactionListPage.jsx
    │   │   ├── DepositPage.jsx
    │   │   ├── WithdrawPage.jsx
    │   │   ├── InternalTransferPage.jsx
    │   │   └── ExternalTransferPage.jsx
    │   └── hooks/
    │       └── usePollTransaction.js
    ├── nginx.conf
    ├── package.json
    └── Dockerfile
```

---

## Prerequisites

- Docker Desktop (with Docker Compose v2)
- Java 21 (for local development without Docker)
- Maven 3.9+ (for local builds)
- Node.js 20+ (for frontend development)
- `openssl` (for RSA key generation)

---

## Quick Start

```bash
# 1. Clone the repository
git clone <repo-url>
cd banking-app

# 2. Generate RSA keypair for auth-service
./scripts/generate-keys.sh
# Keys saved to ./keys/private.pem and ./keys/public.pem

# 3. Copy environment file and fill in secrets
cp .env.example .env
# Edit .env — set WEBHOOK_HMAC_SECRET to a random string

# 4. Start all services
docker-compose up --build

# Services available:
# Frontend:      http://localhost:3000
# API Gateway:   http://localhost:8080
# Auth Service:  http://localhost:8081
# Mock Service:  http://localhost:8090
# Mailhog UI:    http://localhost:8025
# Kafka:         localhost:9092
# PostgreSQL:    localhost:5432
```

---

## Environment Variables Reference

Runtime loading model:
- `docker-compose.yml` reads root `.env` automatically.
- `auth-service/src/main/resources/application.yml` imports `.env` using `spring.config.import` (root-aware for both monorepo-root and module-root runs).
- `application.yml` placeholders (`${...}`) map env vars into Spring properties, and `app.*` is bound to `AppProperties` in code.

```env
# PostgreSQL
POSTGRES_USER=banking
POSTGRES_PASSWORD=secret

# Per-service DB URLs
AUTH_DB_URL=jdbc:postgresql://postgres:5432/auth_db
ACCOUNT_DB_URL=jdbc:postgresql://postgres:5432/account_db
LEDGER_DB_URL=jdbc:postgresql://postgres:5432/ledger_db
WEBHOOK_DB_URL=jdbc:postgresql://postgres:5432/webhook_db
MOCK_DB_URL=jdbc:postgresql://postgres:5432/mock_db

# Auth Service
JWT_RSA_PRIVATE_KEY_PATH=/keys/private.pem
JWT_RSA_PUBLIC_KEY_PATH=/keys/public.pem
JWT_EXPIRY_SECONDS=3600

# API Gateway
JWKS_URI=http://auth-service:8081/.well-known/jwks.json
REDIS_HOST=redis
REDIS_PORT=6379

# Webhook Security (shared between api-gateway and mock-service)
WEBHOOK_HMAC_SECRET=<generate-random-32-char-string>

# Kafka
KAFKA_BOOTSTRAP_SERVERS=kafka:9092

# Service URLs (for inter-service communication)
ACCOUNT_SERVICE_URL=http://account-service:8082
LEDGER_SERVICE_URL=http://ledger-service:8083
WEBHOOK_SERVICE_URL=http://webhook-service:8085
MOCK_SERVICE_URL=http://mock-service:8090
GATEWAY_URL=http://api-gateway:8080

# Mail (Mailhog in dev)
MAIL_HOST=mailhog
MAIL_PORT=1025
MAIL_FROM=noreply@bankingapp.local

# Internal Service Security
INTERNAL_SECRET=<generate-random-32-char-string>
```

---

## API Reference

### Auth Service (`/auth/**` via Gateway)

| Method | Path | Auth | Body | Response |
|---|---|---|---|---|
| `POST` | `/auth/signup` | Public | `{email, password}` | `201 {message}` |
| `GET` | `/auth/verify-email?token=` | Public | — | `200 {message}` |
| `POST` | `/auth/login/initiate` | Public | `{email}` | `200 {message: "OTP sent"}` |
| `POST` | `/auth/login/verify-otp` | Public | `{email, otpCode}` | `200 {accessToken, tokenType, expiresIn}` |
| `POST` | `/auth/logout` | Public | — | `200 {message}` |
| `GET` | `/.well-known/jwks.json` | Public | — | JWK Set JSON |

### Ledger Service (`/transactions/**` via Gateway)

| Method | Path | Auth | Body / Query | Response |
|---|---|---|---|---|
| `POST` | `/transactions` | JWT + `Idempotency-Key` header | `{type, amount, currency, description, targetUserId?, externalAccountRef?, partnerCode?, returnUrl?}` | `201 TransactionResponse` (includes `paymentUrl` for DEPOSIT) |
| `GET` | `/transactions` | JWT | `?page=0&size=20&type=&status=` | `200 Page<TransactionResponse>` |
| `GET` | `/transactions/{id}` | JWT | — | `200 TransactionResponse` |
| `GET` | `/transactions/{id}/status` | JWT | — | `200 {id, status, updatedAt}` |

### Transaction Types & Required Fields

| Type | Required Extra Fields |
|---|---|
| `DEPOSIT` | `amount`, `currency` |
| `WITHDRAW` | `amount`, `currency` |
| `TRANSFER_INTERNAL` | `amount`, `currency`, `targetUserId` |
| `TRANSFER_EXTERNAL_OUT` | `amount`, `currency`, `externalAccountRef`, (optional) `partnerCode` |

### Transaction State Machine

```
PENDING ──────────────────────────────► FAILED
   │
   ▼
PROCESSING ───────────────────────────► FAILED
   │                    │
   ▼                    ▼
COMPLETED       PROCESSING_EXTERNAL ──► FAILED
                        │               │
                        ▼               ▼
                    COMPLETED        EXPIRED
```

### Webhook Endpoints (via Gateway, HMAC-verified)

| Method | Path | Caller | Body |
|---|---|---|---|
| `POST` | `/webhooks/deposit-callback` | mock-service | `{sessionId, status, amount, currency, timestamp}` |
| `POST` | `/webhooks/transfer-callback` | mock-service | `{referenceId, status, amount, currency, timestamp}` |

---

## Testing Strategy

### Unit Tests
- **Auth:** Signup validation, OTP generation, OTP rate limiting, OTP BCrypt comparison, JWT claims structure, token expiry
- **Account:** Debit success/failure, credit, reserve, release, finalize, MapStruct mapping
- **Ledger:** State machine valid/invalid transitions, idempotency key collision, ExternalTransfer saga compensation
- **Webhook:** Outbox save atomicity, HMAC audit storage
- **Gateway:** HMAC constant-time comparison, JWT filter pass/reject scenarios
- **Mock:** HMAC signing correctness (known input → expected output)

Run unit tests only (fast, no external dependencies):
```bash
mvn -pl auth-service test -Dgroups='!integration'
mvn -pl account-service test -Dgroups='!integration'
mvn -pl ledger-service test -Dgroups='!integration'
mvn -pl webhook-service test -Dgroups='!integration'
```

### Integration Tests (Testcontainers)
**REQUIRES DOCKER:** These tests spin up real Postgres and Kafka containers via Testcontainers.

- **Auth:** Full signup → verify email → login → OTP verify → JWT flow against real Postgres
- **Account:** Concurrent balance mutations (100 threads), final balance correctness, deadlock-free multi-account transfer
- **Ledger + Account:** Deposit flow (PENDING → webhook → COMPLETED), Internal transfer atomicity
- **Webhook + Kafka:** Outbox publisher fires events to real Kafka; ledger consumer processes them
- **Expiry Job:** Insert aged transaction, run job, assert EXPIRED + hold released
- **E2E (optional Phase 10):** Playwright/Cypress full user journey

Run all tests including integration (requires Docker to be running):
```bash
mvn -pl auth-service test
mvn -pl account-service test
mvn -pl ledger-service test
mvn -pl webhook-service test
```

---

## Design Patterns & Decisions

| Pattern | Applied In | Rationale |
|---|---|---|
| **Outbox Pattern** | webhook-service | Guarantee exactly-once Kafka publish even when Kafka is down; webhook ACK immediately returns 200 |
| **Saga (Choreography)** | External transfer flow | Distributed transaction across account-service + mock bank + ledger; compensate (release hold) on failure |
| **Pessimistic Write Lock** | account-service | `SELECT FOR UPDATE` prevents concurrent balance corruption |
| **Optimistic Lock** | All JPA entities | `@Version` field catches unexpected concurrent modifications |
| **Idempotency Key** | ledger-service | `Idempotency-Key` header + UNIQUE DB constraint; duplicate requests return existing transaction |
| **Immutable Ledger** | transaction_events table | `updatable=false` on all columns; append-only audit trail; no financial event ever deleted |
| **State Machine** | ledger-service | Explicit allowed-transitions map; `IllegalStateTransitionException` on invalid moves |
| **RSA JWT** | auth-service / api-gateway | No shared secret; private key isolated to auth-service; scales horizontally |
| **HMAC-SHA256** | mock-service / api-gateway | Webhook request authenticity; constant-time comparison prevents timing attacks |
| **Deadlock-Free Transfer** | account-service | Always acquire row locks in consistent UUID order for multi-account operations |
| **Correlation ID** | All services | UUID propagated via `X-Correlation-Id` header; set in MDC for log tracing |
| **Common Module** | All Java services | Shared Kafka event POJOs prevent duplication; no Spring beans in common to avoid coupling |

---

## Observability

### Logging
Every service uses Spring Boot's default Logback logging with message-level logging. Key patterns:
- All services log at INFO, WARN, and ERROR levels to provide operational insight
- Log messages are human-readable and include context about the operation
- Gateway logs request/response details using filters
- Services log business events (transaction state changes, callback attempts, etc.)

Example log messages:
- Account Service: `"Balance operation accountId={} operation={} amount={} balanceBefore={} balanceAfter={}"`
- Ledger Service: `"Transaction status changed transactionId={} fromStatus={} toStatus={}"`
- Webhook Service: `"Outbox publish success webhookEventId={} attempt={} kafkaTopic={}"`
- Mail Service: `"Received mail.otp event type={} email={} userId={}"`

### Health Checks
All services expose `GET /actuator/health` with database connectivity check. Used by Docker Compose `healthcheck` directives to enforce startup order (services wait for dependencies to be healthy before starting).

### Correlation IDs
- Gateway generates `X-Correlation-Id` UUID for requests missing this header
- All downstream REST calls forward the header
- All Kafka message headers include `correlationId` (passed through headers)
- Logs reference transaction IDs, user IDs, and correlation IDs for traceability

**Future Enhancement:** For production deployments, integrate logstash-logback-encoder and ship structured logs to ELK stack or other log aggregation system for centralized monitoring and analysis.

---

## Key Design Principles

| Concern | Approach |
|---|---|
| **Consistency** | SYNC (REST) for internal operations; ASYNC (Kafka) for external |
| **Safety** | Reserve → never direct debit for external flows; DB CHECK constraints as last line of defense |
| **Reliability** | Outbox pattern for webhook→Kafka; exponential backoff for partner callbacks |
| **Security** | JWT RSA for identity; HMAC for webhook integrity; constant-time comparison; secrets in env only |
| **Scalability** | Stateless services; Redis rate limiting; Kafka partitions for consumer scaling |
| **Auditability** | Immutable `transaction_events` table; structured logs with correlation IDs |
| **Testability** | Testcontainers for all integration tests; no mocked infrastructure in integration layer |
