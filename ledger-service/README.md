# Ledger Service (Phase 8 + Phase 9)

This module now includes synchronous + asynchronous ledger orchestration.

## What is implemented

- Transaction persistence in `ledger_db` with Flyway migrations.
- Strict transaction state machine with allowed transitions and immutable audit events.
- Idempotent `POST /transactions` using unique `idempotency_key`.
- Synchronous flows:
  - `WITHDRAW` -> debit account -> `COMPLETED` (or `FAILED`).
  - `TRANSFER_INTERNAL` -> atomic transfer via account-service -> `COMPLETED` (or `FAILED`).
  - `DEPOSIT` leg-1 -> create mock payment session and keep transaction pending.
- Asynchronous flows:
  - `TRANSFER_EXTERNAL_OUT` -> reserve hold -> mock initiate -> `PROCESSING_EXTERNAL`.
  - Kafka consumer for `webhook.incoming` with manual acknowledgment.
  - Webhook processing for `DEPOSIT_SUCCESS`, `DEPOSIT_FAILURE`, `TRANSFER_SUCCESS`, `TRANSFER_FAILURE`, `INCOMING_TRANSFER`.
  - Saga compensation on transfer failure via hold release.
  - Notification producer to `mail.transaction-notification` for terminal statuses.
  - Expiry and reconciliation scheduled jobs.
- Query APIs:
  - `GET /transactions`
  - `GET /transactions/{id}`
  - `GET /transactions/{id}/status`

## API Notes

- Protected endpoints require authentication (resource server configured via JWKS URI).
- Requests are scoped by `X-User-Id` header (set by gateway).
- `POST /transactions` requires `Idempotency-Key`.
- Duplicate idempotency requests return `200 OK` with existing transaction.

Example: create an external transfer (select partner)

```bash
curl -X POST "http://localhost:8081/transactions" \
  -H "Content-Type: application/json" \
  -H "X-User-Id: <user-uuid>" \
  -H "Idempotency-Key: some-unique-key" \
  -d '{
    "type": "TRANSFER_EXTERNAL_OUT",
    "amount": 10.00,
    "currency": "INR",
    "description": "Transfer to external bank",
    "externalAccountRef": "ext-ref-123",
    "partnerCode": "mock-bank"
  }'
```

Notes:
- `partnerCode` is optional. If supplied, the ledger stores it in `transaction.metadata.partnerCode` and will resolve the partner callback URL from `app.partners` config when the transaction reaches a terminal state. If omitted, no partner callbacks will be attempted.

## Quick Run

```powershell
Push-Location "D:\Programming\Java Backend Live\SpringProjects\banking-app"
mvn -pl ledger-service spring-boot:run
Pop-Location
```

## Run Tests

```powershell
Push-Location "D:\Programming\Java Backend Live\SpringProjects\banking-app"
mvn -pl ledger-service test
Pop-Location
```

## Detailed Sequence Diagrams & Explanations

Below are sequence diagrams that explain the exact path taken by each transaction type, and the reason for splitting synchronous vs asynchronous steps.

### Withdraw (synchronous immediate)

```mermaid
sequenceDiagram
    participant Frontend
    participant Gateway
    participant Ledger
    participant Account

    Frontend->>Gateway: POST /transactions {type=WITHDRAW, amount}
    Gateway->>Ledger: create withdraw txn
    Ledger->>Account: debit(accountId, amount)
    alt Account has sufficient balance
        Account-->>Ledger: 200 OK
        Ledger->>Ledger: transition txn -> COMPLETED, append events
        Ledger->>Mail: publish transaction-notification
    else Insufficient balance
        Account-->>Ledger: 422 Unprocessable Entity
        Ledger->>Ledger: transition txn -> FAILED
    end
```

Explanation:
- Withdraw is synchronous and returns immediately to the frontend with the final transaction status.
- The account-service uses `SELECT ... FOR UPDATE` to atomically check balance and debit, preventing overspend.
- If balance is insufficient, account-service returns 422 and ledger marks the transaction FAILED.
- If successful, funds are deducted immediately and transaction becomes COMPLETED.

### Deposit (two-phase)

```mermaid
sequenceDiagram
    participant Frontend
    participant Gateway
    participant Ledger as ledger-service
    participant Mock as mock-service
    participant Webhook as webhook-service
    participant Kafka

    Frontend->>Gateway: POST /transactions {type:DEPOSIT}
    Gateway->>Ledger: forward create deposit
    Ledger->>Mock: POST /mock/payment/create-session
    Mock-->>Frontend: {paymentUrl}
    note right of Frontend: User opens payment URL
    Mock->>Gateway: HMAC POST /webhooks/deposit-callback (async)
    Gateway->>Webhook: forward HMAC-verified webhook
    Webhook->>Webhook: persist WebhookEvent + OutboxEvent (DB TX)
    Webhook->>Outbox: OutboxPublisher polls and sends -> Kafka
    Kafka->>Ledger: ledger consumes webhook.incoming
    Ledger->>Account: accountServiceClient.credit(accountId, amount)
    Ledger->>Ledger: transition txn -> COMPLETED, append events
    Ledger->>Mock: POST callback to partner (exponential retry on failure)
```

Explanation:
- Phase 1 returns quickly to frontend with paymentUrl; ledger marks transaction PENDING so no funds are changed yet.
- Phase 2 is triggered by external webhook which is durably stored in `webhook-service` using the Outbox pattern before the event is published to Kafka. The ledger consumes the published event, performs the idempotent credit, and then marks the transaction COMPLETED.
- Important: OutboxPublisher is implemented to wait for Kafka ACK before marking the DB row as published. This prevents DB claiming the event is published while the broker did not acknowledge it.

### Internal Transfer (synchronous atomic)

```mermaid
sequenceDiagram
    participant Frontend
    participant Gateway
    participant Ledger
    participant Account

    Frontend->>Gateway: POST /transactions {type=TRANSFER_INTERNAL, targetUserId}
    Gateway->>Ledger: create txn + validate
    Ledger->>Account: POST /internal/accounts/transfer (single atomic call)
    Account-->>Ledger: 200 OK (balances updated)
    Ledger->>Ledger: transition txn -> COMPLETED, append events
    Ledger->>Mail: publish transaction-notification
```

Explanation:
- Internal transfers are executed via the `account-service` which performs a deterministic-locking, pessimistic `SELECT FOR UPDATE` transfer. This keeps the whole balance mutation atomic and short-lived.

### External Transfer (reserve + webhook-driven finalize)

```mermaid
sequenceDiagram
    participant Frontend
    participant Gateway
    participant Ledger
    participant Account
    participant Mock
    participant Webhook
    participant Kafka

    Frontend->>Gateway: POST /transactions {type=TRANSFER_EXTERNAL_OUT, callbackUrl}
    Gateway->>Ledger: create txn
    Ledger->>Account: reserve(amount) (available -> held)
    Ledger->>Mock: POST /mock/bank/transfer/initiate
    Mock->>Gateway: HMAC webhook after delay
    Gateway->>Webhook: persist + outbox
    Outbox->>Kafka: publish
    Kafka->>Ledger: consume transfer callback
    Ledger->>Account: finalizeHold() OR releaseHold()
    Ledger->>Ledger: transition -> COMPLETED or FAILED
    Ledger->>Callback: POST partner callback with status (retry on failure)
```

Explanation:
- The ledger reserves funds during initiation to prevent overspend. External bank decision (success/failure) arrives asynchronously and is processed deterministically: finalizeHold deducts the held funds (COMPLETED) and releaseHold refunds them (FAILED).

### Incoming Transfer (external bank -> our account)

```mermaid
sequenceDiagram
    participant MockBank
    participant Gateway
    participant Webhook
    participant Kafka
    participant Ledger
    participant Account

    MockBank->>Gateway: HMAC POST /webhooks/transfer-callback (INCOMING_TRANSFER)
    Gateway->>Webhook: persist + outbox
    Outbox->>Kafka: publish
    Kafka->>Ledger: ledger consumes
    Ledger->>Account: credit(accountId, amount)
    Ledger->>Ledger: create TRANSFER_EXTERNAL_IN txn -> COMPLETED
    Ledger->>MockBank: POST acknowledgement callback
```

Explanation:
- For incoming transfers the webhook payload must include a `toAccountRef` that the backend can resolve to an internal user/account. The service now validates `toAccountRef` and raises a clear BusinessException if it's malformed (non-UUID) rather than failing with an uncaught IllegalArgumentException. If you want to allow account references other than userId UUIDs, implement a lookup endpoint on `account-service` and call it from the ledger when parsing non-UUID refs.
 
 Note on partner routing for external transfers:
 - When creating external transfers (`TRANSFER_EXTERNAL_OUT`/`TRANSFER_EXTERNAL_IN`) callers may optionally include `partnerCode` in the create request to select the registered partner (configured under `app.partners` in application properties). The ledger will store this value in transaction metadata and use it to resolve the partner callback URL when the transaction reaches a terminal state. If no `partnerCode` is supplied no partner callback will be attempted (there is no hardcoded default anymore).

---
