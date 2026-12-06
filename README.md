# payment_service

A small payment service built with Spring Boot and PostgreSQL. Payment creation is idempotent: a client can safely retry a request with the same `Idempotency-Key`, and only one payment is created.

## Requirements

- JDK 25
- Docker (to run PostgreSQL locally and to run the tests)

## Configuration

Configuration is read from environment variables. For local development, copy `.example.env` to `.env` and adjust the values. The application and Docker Compose both read `.env`. Values must not be quoted.

| Variable      | Default     | Description                |
|---------------|-------------|----------------------------|
| `PORT`        | `8080`      | HTTP port                  |
| `DB_HOST`     | `localhost` | PostgreSQL host            |
| `DB_PORT`     | `5432`      | PostgreSQL port            |
| `DB_NAME`     | `payments`  | Database name              |
| `DB_USER`     | `postgres`  | Database user              |
| `DB_PASSWORD` | `postgres`  | Database password          |

Idempotency settings are in `src/main/resources/application.yaml`:

| Property                           | Default          | Description                                    |
|------------------------------------|------------------|------------------------------------------------|
| `payments.idempotency.ttl`         | `24h`            | How long an idempotency key is remembered      |
| `payments.idempotency.cleanup-cron`| `0 */15 * * * *` | How often expired keys are deleted             |

Database migrations are applied automatically on startup by Flyway.

## Running

Everything in Docker:

```sh
cp .example.env .env
docker compose up --build
```

Only the database in Docker and the application from Gradle:

```sh
docker compose up -d postgres
./gradlew bootRun
```

The API is then available on `http://localhost:8080`, with Swagger UI at `/swagger` and the OpenAPI document at `/api-docs`.

The Docker image is a multi-stage build. The runtime image contains only a JRE and the application, and runs as a non-root `app` user. The image defines a `HEALTHCHECK` against the readiness probe, so `docker ps` shows whether the service is healthy.

## Monitoring

Spring Boot Actuator exposes operational endpoints under `/actuator`:

| Path                          | Description                                                       |
|-------------------------------|-------------------------------------------------------------------|
| `/actuator/health`            | Overall status (`UP` or `DOWN`), without component details        |
| `/actuator/health/liveness`   | Is the process alive. A failure means it should be restarted      |
| `/actuator/health/readiness`  | Can it serve traffic. Includes the database check, returns `503` when the database is unreachable |
| `/actuator/info`              | Build information (artifact, version, build time)                 |

Other actuator endpoints such as `env`, `beans` and `metrics` are not exposed, because the service has no authentication yet.

## API

| Method | Path             | Description                                        |
|--------|------------------|----------------------------------------------------|
| `POST` | `/payments`      | Create a payment (requires `Idempotency-Key`)      |
| `GET`  | `/payments/{id}` | Get a payment by id                                |
| `GET`  | `/payments`      | List payments, newest first                        |

### Create a payment

```sh
curl -i -X POST localhost:8080/payments \
  -H 'Idempotency-Key: 6f1c2a90-order-42' \
  -H 'Content-Type: application/json' \
  -d '{"amount": 1000, "currency": "USD"}'
```

- `amount` is a positive integer in minor units (for example cents).
- `currency` is an uppercase ISO 4217 code.

### Idempotency

The `Idempotency-Key` header is required, with a length of 1 to 255 characters. The service stores a hash of the request together with the response.

| Situation                                          | Result                                                         |
|----------------------------------------------------|----------------------------------------------------------------|
| First request with a key                           | `201 Created`, payment is created                              |
| Same key, same payload                             | Original response is returned with `Idempotent-Replayed: true` |
| Same key, different payload                        | `422` with error `IDEMPOTENCY_KEY_REUSED`                      |
| Concurrent requests with the same key              | One payment is created, the others receive the replay          |
| Request rejected by validation or failed with 500  | Key is not stored, the request can be retried with the same key |
| Key older than the TTL                             | Treated as a new request                                       |

### Listing

`GET /payments` accepts the optional query parameters `status` (`PENDING`, `SUCCEEDED`, `FAILED`), `currency`, `page` (from 0) and `size` (1 to 100, default 20).

```json
{
  "content": [ { "id": "...", "amount": 1000, "currency": "USD", "status": "PENDING", "createdAt": "...", "updatedAt": "..." } ],
  "page": 0,
  "size": 20,
  "totalElements": 1,
  "totalPages": 1
}
```

### Errors

Every error uses the same response body:

```json
{
  "timestamp": "2026-12-06T10:00:00Z",
  "status": 400,
  "error": "VALIDATION_FAILED",
  "message": "Validation failed",
  "path": "/payments",
  "fieldErrors": [
    { "field": "currency", "message": "must be an uppercase ISO-4217 currency code" }
  ]
}
```

`fieldErrors` is present only for validation errors. Possible `error` values:

- `400`: `VALIDATION_FAILED`, `MALFORMED_REQUEST`, `MISSING_HEADER`
- `404`: `NOT_FOUND`
- `405`: `METHOD_NOT_ALLOWED`
- `409`: `IDEMPOTENCY_REQUEST_IN_PROGRESS`
- `415`: `UNSUPPORTED_MEDIA_TYPE`
- `422`: `IDEMPOTENCY_KEY_REUSED`
- `500`: `INTERNAL_ERROR`

## Development

```sh
./gradlew test                             # unit and integration tests (Docker must be running)
./gradlew checkstyleMain checkstyleTest    # lint
./gradlew check                            # lint and tests
```

Integration tests start PostgreSQL with Testcontainers, so no local database setup is needed.

GitHub Actions (`.github/workflows/ci.yml`) runs lint, tests and a Docker image build on every push and pull request.

## Project layout

```
src/main/java/io/github/yatoenough/payment_service
  common/config     clock and scheduling configuration
  common/error      ErrorResponse, error codes, global exception handler
  idempotency       idempotency key storage, request hashing, cleanup job
  payments          controller, service, entity, repository
  payments/dto      request and response records
  payments/validation  ISO 4217 currency constraint
src/main/resources/db/migration   Flyway migrations
```
