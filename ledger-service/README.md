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
