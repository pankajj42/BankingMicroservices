# Mock Service

Mock Service simulates:

- payment gateway session creation and browser payment UI
- external bank transfer initiation with delayed async callback
- HMAC-signed webhook callbacks sent to API Gateway

## Endpoints

- `POST /mock/payment/create-session`
- `GET /mock/payment/{sessionId}`
- `POST /mock/payment/{sessionId}/pay`
- `POST /mock/payment/{sessionId}/cancel`
- `POST /mock/bank/transfer/initiate`
- `POST /mock/bank/transfer/incoming`
- `POST /mock/callback`

## Local Run

```bash
cd mock-service
mvn spring-boot:run
```

## Test

```bash
cd mock-service
mvn test
```

