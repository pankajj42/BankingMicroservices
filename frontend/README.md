# Frontend (Phase 10)

TypeScript React frontend for two user experiences:

1. Banking app portal (`/app/**`) for signup, OTP login, account dashboard, transactions, and transfer flows.
2. Mock external bank portal (`/mock-bank/**`) for simulating outgoing and incoming bank transfers.

## Stack

- Vite + React 18 + TypeScript
- Tailwind CSS + Material UI
- Zustand (auth + idempotency form key state; auth token mirrored to sessionStorage for redirect continuity)
- TanStack React Query (API cache, async polling)
- Axios (typed API clients)
- Vitest + Testing Library

## Environment

Copy `.env.example` to `.env` and update URLs if needed:

- `VITE_GATEWAY_BASE_URL` (default `http://localhost:8080`)
- `VITE_MOCK_BASE_URL` (default `http://localhost:8090`)

## Run Locally

```bash
npm install
npm run dev
```

## Validate

```bash
npm run typecheck
npm run test
npm run build
```

## Routes

### Banking Portal

- `/app/signup`
- `/app/verify-email`
- `/app/login`
- `/app/dashboard`
- `/app/transactions`
- `/app/deposit`
- `/app/deposit/return`
- `/app/withdraw`
- `/app/transfer/internal`
- `/app/transfer/external`

### Mock Bank Portal

- `/mock-bank/transfer/initiate`
- `/mock-bank/transfer/incoming`

## Notes on Mock Approval Flow

The current `mock-service` backend exposes initiation-style APIs (`/mock/bank/transfer/initiate`) with `forcedStatus` to simulate approve/reject outcomes. A separate manual approval queue API is not currently exposed in backend controllers, so the mock portal models approval as forced status selection.

