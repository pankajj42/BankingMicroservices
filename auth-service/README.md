# auth-service

`auth-service` is the identity and token-issuing service for the banking platform.

It handles local signup, email verification, OTP login, Google OAuth2 login/linking, and JWT issuance (`RS256`) with JWKS exposure for downstream verification.

## Responsibilities

- Register local users and send verification link events.
- Verify email ownership before allowing login.
- Generate and verify one-time login OTPs (Redis-backed, rate-limited).
- Issue access JWTs signed with RSA private key.
- Expose public keys at `/.well-known/jwks.json`.
- Link or create users from Google OAuth2 login.
- Publish mail intents to Kafka topic `mail.otp`.

## Service Boundaries

### In scope

- Authentication and token issuance.
- Identity provider handling (`LOCAL`, `GOOGLE`).
- Email verification + OTP orchestration.

### Out of scope

- Email delivery (handled by `mail-service`).
- Account balances/transactions.
- JWT validation in downstream services.
- Refresh-token lifecycle (access token only).

## High-Level Architecture

1. **API Layer** (`controller/`): request validation, HTTP contract.
2. **Domain Services** (`service/`): signup, verification, OTP, token issuance.
3. **Persistence** (`entity/`, `repository/`, Flyway migrations): PostgreSQL user and verification-token state.
4. **Integration** (`kafka/`, `client/`, `security/`): mail events, account provisioning, OAuth2 success handling.
5. **Security & Crypto** (`config/`, `controller/JwksController`): security rules, RSA key loading, JWKS publication.

## Code Structure

```text
auth-service/
  src/main/java/com/banking/auth/
    AuthServiceApplication.java
    client/
      AccountServiceClient.java
    config/
      AppProperties.java
      RsaKeyConfig.java
      SecurityConfig.java
    controller/
      AuthController.java
      JwksController.java
    dto/
      request/
      response/
    entity/
      User.java
      EmailVerificationToken.java
      AuthProvider.java
    exception/
      GlobalExceptionHandler.java
    kafka/
      MailEventProducer.java
    repository/
      UserRepository.java
      EmailVerificationTokenRepository.java
    security/
      GoogleOAuth2SuccessHandler.java
    service/
      AuthService.java
      EmailVerificationService.java
      OtpService.java
      TokenService.java
  src/main/resources/
    application.yml
    db/migration/
      V1__create_users_table.sql
      V2__create_email_verification_tokens_table.sql
  src/test/java/com/banking/auth/
    service/
    integration/
```

## Authentication Flows

### Local signup and OTP login

1. `POST /auth/signup` creates a `LOCAL` user (`email_verified=false`), stores verification token, publishes `VERIFY_EMAIL` event.
2. `GET /auth/verify-email?token=...` validates token, marks token used, marks user verified, attempts account provisioning.
3. `POST /auth/login/initiate` generates OTP, stores BCrypt hash in Redis with TTL, publishes `OTP_LOGIN` event.
4. `POST /auth/login/verify-otp` validates OTP and returns access token.

### Google OAuth2 login

- User starts flow at `/oauth2/authorization/google`.
- On callback, `GoogleOAuth2SuccessHandler` links/creates user and redirects frontend with access token.

## API Endpoints

### Public auth APIs

- `POST /auth/signup`
- `GET /auth/verify-email?token=...`
- `POST /auth/login/initiate`
- `POST /auth/login/verify-otp`
- `POST /auth/logout`

### Key discovery

- `GET /.well-known/jwks.json`

### OAuth2 endpoints

- `GET /oauth2/authorization/google`
- `GET /login/oauth2/code/google`

## Security Model

- Access tokens are RSA-signed (`RS256`) via `TokenService`.
- Public key set is served from `/.well-known/jwks.json` for verifier services.
- OTP plaintext is never stored in DB/Redis; only BCrypt hash is stored in Redis.
- OTP is one-time use and rate-limited per user.
- Spring Security allows public auth/JWKS/OAuth2 endpoints and protects others.

## Data Model

### `users`

- `id` (UUID, PK)
- `email` (unique)
- `password_hash` (nullable for social login)
- `email_verified`
- `auth_provider` (`LOCAL`/`GOOGLE`)
- `provider_subject_id`
- `created_at`, `updated_at`
- `version` (optimistic locking)

### `email_verification_tokens`

- `id` (UUID, PK)
- `user_id` (FK -> `users`)
- `token` (unique)
- `expires_at`
- `used`
- `created_at`

## Configuration

Primary config file: `src/main/resources/application.yml`

### Required environment variables

- `AUTH_DB_URL`
- `POSTGRES_USER`
- `POSTGRES_PASSWORD`
- `REDIS_HOST`
- `REDIS_PORT`
- `KAFKA_BOOTSTRAP_SERVERS`
- `JWT_RSA_PRIVATE_KEY_PATH`
- `JWT_RSA_PUBLIC_KEY_PATH`
- `JWT_EXPIRY_SECONDS`
- `APP_BASE_URL`
- `FRONTEND_URL`
- `GOOGLE_CLIENT_ID`
- `GOOGLE_CLIENT_SECRET`
- `ACCOUNT_SERVICE_URL`
- `INTERNAL_SECRET`

### OTP tuning (`app.otp.*`)

- `expiry-seconds` (default `600`)
- `rate-limit-window-seconds` (default `900`)
- `rate-limit-max-requests` (default `5`)

## Run and Build

Run from repository root.

```powershell
mvn -pl auth-service spring-boot:run
```

Build only this module:

```powershell
mvn -pl auth-service clean package -DskipTests
```

## Testing

Run all tests for `auth-service`:

```powershell
mvn -pl auth-service test
```

Test coverage includes:
- Unit tests for service logic (`AuthService`, `OtpService`, `TokenService`).
- Integration tests for end-to-end auth and Google OAuth2 behavior using Testcontainers and WireMock.

## Operational Notes

- Health endpoint: `GET /actuator/health`
- Mail events are produced to Kafka topic `mail.otp`.
- Account provisioning failures are logged and do not fail auth flows.
- Current key ID is static (`banking-rsa-1`); key rotation is not yet implemented.
