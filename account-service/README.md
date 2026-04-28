# Account Service

Account Service manages user bank accounts, including balance tracking, holds (reserves for pending operations), debits, credits, and transfers. It is an internal-only service (not exposed to public APIs) and uses header-based secret authentication.

## Service Responsibilities

- **Account Lifecycle**: create, retrieve, update status (active/suspended/closed)
- **Balance Management**: available balance tracking, held (reserved) balance for pending operations
- **Funds Movement**: debit (withdraw), credit (deposit), transfer (between accounts)
- **Hold Management**: reserve funds, release hold, finalize hold (used by payment/transaction flows)
- **Concurrency Safety**: pessimistic locking prevents race conditions; deterministic lock ordering eliminates deadlock risk in concurrent transfers
- **Validation**: positive amounts, 2-decimal precision (INR), sufficient available balance for debits/transfers

## API Endpoints

All endpoints require `X-Internal-Secret` header (internal-only service; not for public use).

### Create Account
- **Endpoint**: `POST /internal/accounts/create`
- **Required Header**: `X-Internal-Secret: <secret>`
- **Request Body**:
  ```json
  {
    "userId": "550e8400-e29b-41d4-a716-446655440000"
  }
  ```
- **Response (201 / 200 with data)**:
  ```json
  {
    "success": true,
    "message": "Account created",
    "data": {
      "id": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
      "userId": "550e8400-e29b-41d4-a716-446655440000",
      "availableBalance": 0.00,
      "heldBalance": 0.00,
      "currency": "INR",
      "status": "ACTIVE",
      "createdAt": "2026-04-27T19:17:45.548363Z",
      "updatedAt": "2026-04-27T19:17:45.548404Z",
      "version": 0
    }
  }
  ```
- **Error (400)**: invalid userId
- **Error (409)**: account already exists for this userId

### Get Account by User ID
- **Endpoint**: `GET /internal/accounts/{userId}`
- **Required Header**: `X-Internal-Secret: <secret>`
- **Response (200)**:
  ```json
  {
    "success": true,
    "message": "Account available",
    "data": { /* account object */ }
  }
  ```
- **Error (404)**: account not found for this userId

### Debit (Withdraw)
- **Endpoint**: `POST /internal/accounts/debit`
- **Required Header**: `X-Internal-Secret: <secret>`
- **Request Body**:
  ```json
  {
    "accountId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
    "amount": 50.50
  }
  ```
- **Response (200)**:
  ```json
  {
    "success": true,
    "message": "Debit successful",
    "data": { /* updated account object */ }
  }
  ```
- **Error (422 Unprocessable Entity)**: insufficient available balance
- **Error (400)**: amount ≤ 0 or amount has >2 decimal places

### Credit (Deposit)
- **Endpoint**: `POST /internal/accounts/credit`
- **Required Header**: `X-Internal-Secret: <secret>`
- **Request Body**:
  ```json
  {
    "accountId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
    "amount": 100.25
  }
  ```
- **Response (200)**:
  ```json
  {
    "success": true,
    "message": "Credit successful",
    "data": { /* updated account object */ }
  }
  ```

### Transfer (Between Accounts)
- **Endpoint**: `POST /internal/accounts/transfer`
- **Required Header**: `X-Internal-Secret: <secret>`
- **Request Body**:
  ```json
  {
    "fromAccountId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
    "toAccountId": "550e8400-e29b-41d4-a716-446655440111",
    "amount": 25.00
  }
  ```
- **Response (200)**:
  ```json
  {
    "success": true,
    "message": "Transfer completed",
    "data": {
      "fromAccountId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
      "toAccountId": "550e8400-e29b-41d4-a716-446655440111",
      "amount": 25.00,
      "status": "SUCCESS"
    }
  }
  ```
- **Error (422)**: source account has insufficient available balance
- **Error (404)**: source or destination account not found
- **Error (400)**: amount ≤ 0 or >2 decimals

### Reserve (Place Hold on Funds)
- **Endpoint**: `POST /internal/accounts/reserve`
- **Required Header**: `X-Internal-Secret: <secret>`
- **Request Body**:
  ```json
  {
    "accountId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
    "amount": 50.00,
    "holdId": "hold-txn-12345"
  }
  ```
- **Response (200)**:
  ```json
  {
    "success": true,
    "message": "Funds reserved",
    "data": {
      "accountId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
      "reservedAmount": 50.00,
      "holdId": "hold-txn-12345"
    }
  }
  ```
- **Usage**: called before initiating payments/transfers; moves funds from `availableBalance` to `heldBalance`.

### Release Hold
- **Endpoint**: `POST /internal/accounts/release-hold`
- **Required Header**: `X-Internal-Secret: <secret>`
- **Request Body**:
  ```json
  {
    "accountId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
    "holdId": "hold-txn-12345"
  }
  ```
- **Response (200)**:
  ```json
  {
    "success": true,
    "message": "Hold released",
    "data": { /* updated account object */ }
  }
  ```
- **Usage**: if payment fails; releases hold back to `availableBalance`.

### Finalize Hold
- **Endpoint**: `POST /internal/accounts/finalize-hold`
- **Required Header**: `X-Internal-Secret: <secret>`
- **Request Body**:
  ```json
  {
    "accountId": "f47ac10b-58cc-4372-a567-0e02b2c3d479",
    "holdId": "hold-txn-12345"
  }
  ```
- **Response (200)**:
  ```json
  {
    "success": true,
    "message": "Hold finalized",
    "data": { /* updated account object */ }
  }
  ```
- **Usage**: if payment succeeds; converts hold to actual debit (removes from both `heldBalance` and total).

## Configuration

### Environment Variables
| Variable | Default | Purpose |
|----------|---------|---------|
| `ACCOUNT_DB_URL` | `jdbc:postgresql://postgres:5432/account_db` | PostgreSQL connection string |
| `POSTGRES_USER` | `banking` | database user |
| `POSTGRES_PASSWORD` | `secret` | database password |
| `INTERNAL_SECRET` | `dev-internal-secret` | header-based secret for internal-only access |
| `JPA_SHOW_SQL` | `false` | log all SQL (debug mode) |

### Example `.env`
```bash
ACCOUNT_DB_URL=jdbc:postgresql://postgres:5432/account_db
POSTGRES_USER=banking
POSTGRES_PASSWORD=secret
INTERNAL_SECRET=dev-internal-secret
JPA_SHOW_SQL=false
```

## Security Model

### Internal-Only Access
- Service is **not exposed** to external/public APIs.
- All endpoints require `X-Internal-Secret` header (validated by `InternalSecretFilter`).
- If header is missing or incorrect, request returns **401 Unauthorized**.
- Used only by other backend services (`auth-service` provisioning, `payment-service` holds/debits, etc.).
- Endpoint paths must start with `/internal/` to be protected by the filter.

### Spring Security Hardening
- `UserDetailsServiceAutoConfiguration` is explicitly excluded to prevent accidental default user auto-generation.
- Form login, HTTP basic, and logout handlers are disabled.
- No OAuth2/JWT required for internal calls; simple header-based secret is sufficient.

### Production Recommendations
1. **Secrets Management**: store `INTERNAL_SECRET` in secure vault (AWS Secrets Manager, HashiCorp Vault, etc.), not in `.env`.
2. **Database Credentials**: rotate `POSTGRES_USER` / `POSTGRES_PASSWORD` regularly; use separate read-only principals for analytics if needed.
3. **Network Access**: service should only be reachable from internal VPC/cluster; external traffic blocked via firewall/NSG.
4. **Audit Logging**: consider adding request/response audit logs for compliance (especially for balance mutations).

## Operability

### Health Check
- **Endpoint**: `GET http://localhost:8082/actuator/health`
- **Response**: `{"status":"UP"}` when service is healthy
- **Used by**: Docker Compose healthcheck, Kubernetes liveness/readiness probes

### Logs
Service logs are written to stdout. Look for:
- `INFO: AccountService - Account created for userId=...`
- `INFO: AccountService - Debited ... from account ...`
- `WARN: AccountService - Insufficient funds for account ...`
- `ERROR: AccountService - Database error: ...`

### Database Migrations
Service uses Flyway for automatic schema migrations on startup.
- Migrations are in `src/main/resources/db/migration/`
- All migrations must be idempotent (safe to re-run).
- Migrations run automatically when service starts if `spring.flyway.enabled=true`.

### Common Issues

**Issue: "Unauthorized" (401) when calling endpoint**
- Solution: ensure request includes correct `X-Internal-Secret` header:
  ```bash
  curl -H "X-Internal-Secret: dev-internal-secret" http://localhost:8082/internal/accounts/...
  ```
- Also ensure endpoint path starts with `/internal/`

**Issue: "Database connection refused"**
- Verify PostgreSQL is running and reachable at `ACCOUNT_DB_URL`.
- Check `POSTGRES_USER` and `POSTGRES_PASSWORD` are correct.
- In Compose: ensure `postgres` service is healthy before `account-service` starts.

**Issue: "Account not found" (404) from auth-service signup flow**
- Auth-service calls account-service to provision account after email verification.
- If 404, check that `account-service` is healthy and `INTERNAL_SECRET` matches what auth-service is using.

## Concurrency and Locking

### Pessimistic Locking
Account-service uses **pessimistic write locks** (`PESSIMISTIC_WRITE` in JPA) for all balance mutations:
- When a transfer/debit is initiated, both accounts are locked at the database level.
- This prevents dirty reads and ensures exactly-once semantics for money movements.
- Lock is released when transaction commits.

### Deterministic Lock Ordering
To avoid **deadlock** in bidirectional concurrent transfers:
- Both account UUIDs are sorted alphabetically before acquiring locks.
- All threads always lock in the same order (e.g., smaller UUID first).
- Example: Thread A and Thread B both transferring between accounts X and Y will lock in order X→Y, never Y→X.

### Performance Implications
- Locks block concurrent access to same account; this is intentional (safety > throughput for money).
- For high-frequency accounts, consider application-level queuing (e.g., event-driven debit queue) instead of direct synchronous writes.

## Testing

Run all tests:
```bash
cd account-service
mvn test
```

Test categories:
- **Unit**: `AccountServiceTest` (service layer logic)
- **Integration**: `AccountControllerSecurityTest` (header validation), `ConcurrencyStressTest` (concurrent writes)
- **Database**: via Testcontainers (real PostgreSQL in test)

## Production Checklist

- [ ] Use separate production PostgreSQL database (not shared with auth/mail services)
- [ ] Rotate and secure `INTERNAL_SECRET` (use vault, not `.env`)
- [ ] Enable audit logging for all balance mutations
- [ ] Monitor database query performance (especially transfers under load)
- [ ] Set up automated backups for account data
- [ ] Configure network policies to restrict access to internal VPC only
- [ ] Enable SSL/TLS for inter-service communication (mTLS recommended)
- [ ] Set resource limits (CPU/memory) in Kubernetes/Docker
- [ ] Monitor healthcheck endpoint and alert on failures
- [ ] Test disaster recovery (DB restore, failover scenarios)

## Troubleshooting

### Enable detailed SQL logging
Set `JPA_SHOW_SQL=true` in `.env` to see all SQL queries. Useful for debugging transfer/lock issues.

### Monitor concurrent transactions
Use PostgreSQL activity monitor:
```sql
SELECT pid, usename, state, query FROM pg_stat_activity WHERE datname = 'account_db';
```

### Check for locks
```sql
SELECT * FROM pg_locks WHERE NOT granted;
```

If locks are held too long, it indicates either a slow query or a deadlock. Check service logs for timeout exceptions.

## Links

- **Project Root**: `../../README.md`
- **Mail Service**: `../mail-service/README.md`
- **Auth Service**: `../auth-service/README.md`
- **Common**: `../common/README.md`
- **Architecture**: `../../ARCHITECTURE.md` (if exists)
- **Implementation Plan**: `../../IMPLEMENTATION_PLAN.md`

