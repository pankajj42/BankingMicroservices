# mail-service

`mail-service` is the asynchronous email delivery worker for the banking platform.

It consumes Kafka events, renders HTML templates, and sends email through either SMTP (MailHog in local/dev) or the Brevo transactional email API (production).

## Responsibilities

- Consume OTP and verification mail events from `mail.otp`.
- Consume transaction notification events from `mail.transaction-notification`.
- Render email templates with Thymeleaf.
- Send MIME HTML email through Spring Mail (`JavaMailSender`).
- Route failed Kafka messages to dead-letter topics (DLT).

## Out of Scope

- User authentication and token issuance (owned by `auth-service`).
- Account or ledger business logic.
- HTTP API serving (this service runs as a background worker).

## Architecture

1. Producer services publish events to Kafka.
2. `mail-service` listeners deserialize events from `common` DTOs.
3. `MailService` maps event payload to Thymeleaf templates.
4. Rendered HTML is sent via the configured delivery provider.
5. Listener failures are retried and then published to `<topic>.DLT`.

## Delivery Providers

- `smtp`
  - Default for local development.
  - Works with MailHog via `MAIL_HOST` / `MAIL_PORT`.
- `brevo`
  - Intended for production transactional delivery.
  - Uses Brevo's transactional email HTTP API at `POST /v3/smtp/email`.
  - Authenticated with the `api-key` header.

## Topics

- `mail.otp`
  - Event: `OtpMailEvent`
  - Supported `emailType`: `OTP_LOGIN`, `VERIFY_EMAIL`
- `mail.transaction-notification`
  - Event: `TransactionNotificationEvent`
- DLT topics
  - `mail.otp.DLT`
  - `mail.transaction-notification.DLT`

## Retry and Error Handling

Kafka listener error handling is configured in `KafkaConsumerConfig`:

- Retry policy: 3 retries after the initial attempt (`FixedBackOff(1000ms, 3)`).
- After retries, message is published to `<original-topic>.DLT`.

## Code Structure

- `src/main/java/com/banking/mail/MailServiceApplication.java`
  - Spring Boot entry point.
- `src/main/java/com/banking/mail/config/MailProperties.java`
  - Binds `app.mail.from`.
- `src/main/java/com/banking/mail/config/KafkaConsumerConfig.java`
  - Typed consumer factories, DLT recoverer, error handler.
- `src/main/java/com/banking/mail/consumer/MailEventConsumer.java`
  - Handles `mail.otp` and routes by `emailType`.
- `src/main/java/com/banking/mail/consumer/TransactionNotificationConsumer.java`
  - Handles `mail.transaction-notification`.
- `src/main/java/com/banking/mail/service/MailService.java`
  - Template rendering and SMTP send logic.
- `src/main/resources/templates/*.html`
  - Email templates (`otp-email`, `verify-email`, `transaction-notification`).

## Configuration

Primary runtime properties are in `src/main/resources/application.yml`.

| Variable | Default | Purpose |
|---|---|---|
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:29092` | Kafka bootstrap servers |
| `MAIL_PROVIDER` | `smtp` | Delivery provider: `smtp` or `brevo` |
| `MAIL_HOST` | `localhost` | SMTP host |
| `MAIL_PORT` | `1025` | SMTP port |
| `MAIL_USERNAME` | empty | SMTP username (if auth enabled) |
| `MAIL_PASSWORD` | empty | SMTP password (if auth enabled) |
| `MAIL_SMTP_AUTH` | `false` | Enable SMTP auth |
| `MAIL_SMTP_STARTTLS` | `false` | Enable STARTTLS |
| `MAIL_FROM` | `no-reply@banking.local` | Sender address |
| `MAIL_FROM_NAME` | `Banking App` | Sender display name |
| `BREVO_BASE_URL` | `https://api.brevo.com` | Brevo API base URL |
| `BREVO_API_KEY` | empty | Brevo transactional email API key |

## Build and Test

From repository root:

```powershell
mvn -pl mail-service -am clean test
```

Integration coverage includes Kafka + MailHog API verification (`/api/v2/messages`) in:

- `src/test/java/com/banking/mail/integration/MailDeliveryIntegrationTest.java`

## Local Run (Docker Compose)

From repository root:

```powershell
docker compose up -d --build zookeeper kafka mailhog kafka-init mail-service
docker compose ps
docker compose logs kafka-init
docker compose logs mail-service
```

MailHog UI: `http://localhost:8025`

## Production Delivery with Brevo

To switch the service to Brevo API delivery, set:

- `MAIL_PROVIDER=brevo`
- `MAIL_FROM=<verified-brevo-sender>`
- `MAIL_FROM_NAME=<sender-display-name>`
- `BREVO_API_KEY=<secret>`

The rest of the Kafka and template flow remains unchanged.

## Manual Smoke Test

With the compose stack running in default SMTP mode, publish an OTP mail event into Kafka and verify it in MailHog:

```powershell
$recipient = "smoke-mail@example.com"
$json = '{"userId":"smoke-user-1","email":"' + $recipient + '","emailType":"OTP_LOGIN","otpCode":"654321","expiresAt":"2026-12-31T23:59:59Z"}'
docker exec banking-kafka /bin/bash -lc "printf '%s\n' '$json' | kafka-console-producer --bootstrap-server kafka:9092 --topic mail.otp"

Invoke-RestMethod -Uri "http://localhost:8025/api/v2/messages"
```

Expected result:

- `mail-service` logs show the event was consumed.
- MailHog returns a message addressed to `smoke-mail@example.com`.
- The email subject is `Your Banking OTP` and the body contains `654321`.

## Kafka Topic Pre-Creation Strategy

For production systems, explicit topic management is the common standard.

- Preferred: pre-create topics via infrastructure automation (Terraform, Helm, platform operator jobs, or admin scripts).
- Avoid relying on broker auto-create in production (`auto.create.topics.enable=true`) because it can hide typos and create inconsistent topic configs.
- For local developer convenience, auto-create can be acceptable, but deterministic teams usually still pre-create topics.

This repository follows the deterministic approach with `kafka-init` and `KAFKA_AUTO_CREATE_TOPICS_ENABLE: "false"` in `docker-compose.yml`.

