# Webhook Service (Phase 9)

This service ingests signed webhook callbacks and publishes normalized events to Kafka using the outbox pattern.

## Implemented

- `POST /webhooks/deposit-callback`
- `POST /webhooks/transfer-callback`
- Atomic ingest transaction: `webhook_events` + `outbox_events` in one DB transaction
- Scheduled outbox publisher (`fixedDelay` configurable) to topic `webhook.incoming`
- Retry tracking and terminal `FAILED` status when max retries are exceeded

## Data Model

- `webhook_events`: source, event type, raw payload, signature, status, retry count
- `outbox_events`: Kafka topic + payload + publish flags

## Run

```powershell
Push-Location "D:\Programming\Java Backend Live\SpringProjects\banking-app"
mvn -pl webhook-service spring-boot:run
Pop-Location
```

## Test

```powershell
Push-Location "D:\Programming\Java Backend Live\SpringProjects\banking-app"
mvn -pl webhook-service test
Pop-Location
```

