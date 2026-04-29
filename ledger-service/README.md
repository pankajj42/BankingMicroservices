# Ledger Service (Phase 8)

This module implements Phase 8 synchronous ledger flows for the banking app.

## What is implemented

- Transaction persistence in `ledger_db` with Flyway migrations.
- Strict transaction state machine with allowed transitions and immutable audit events.
- Idempotent `POST /transactions` using unique `idempotency_key`.
- Synchronous flows:
  - `WITHDRAW` -> debit account -> `COMPLETED` (or `FAILED`).
  - `TRANSFER_INTERNAL` -> atomic transfer via account-service -> `COMPLETED` (or `FAILED`).
  - `DEPOSIT` (leg 1) -> create mock payment session -> remains `PENDING` with `metadata.paymentUrl`.
- Query APIs:
  - `GET /transactions`
  - `GET /transactions/{id}`
  - `GET /transactions/{id}/status`

## API Notes

- Protected endpoints require authentication (resource server configured via JWKS URI).
- Requests are scoped by `X-User-Id` header (injected by gateway after JWT validation).
- `POST /transactions` requires `Idempotency-Key` header.
- Duplicate idempotency requests return `200 OK` with the existing transaction.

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

