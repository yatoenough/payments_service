# payment_service

A small payment service built with Spring Boot and PostgreSQL.

- Clients authenticate with API keys and only see their own payments.
- Payment creation is idempotent: a client can safely retry a request with the same `Idempotency-Key`, and only one payment is created.
- Payments are charged asynchronously through a simulated payment processor with random latency and occasional failures.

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
| `DEMO_API_KEY` | (empty)    | API key of a demo client created on startup; no client is created when empty |
| `DEMO_CLIENT_NAME` | `demo` | Name of the demo client    |

Further settings are in `src/main/resources/application.yaml`:

| Property                           | Default          | Description                                    |
|------------------------------------|------------------|------------------------------------------------|
| `payments.idempotency.ttl`         | `24h`            | How long an idempotency key is remembered      |
| `payments.idempotency.cleanup-cron`| `0 */15 * * * *` | How often expired keys are deleted             |
| `payments.processor.failure-rate`  | `0.1`            | Share of charges the simulated processor declines |
| `payments.processor.min-latency`   | `100ms`          | Minimum simulated processor latency            |
| `payments.processor.max-latency`   | `1500ms`         | Maximum simulated processor latency            |
| `payments.processor.recovery-after`| `2m`             | Age after which a still pending payment is retried |
| `payments.processor.recovery-interval` | `60s`        | How often the recovery job looks for stuck payments |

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

## Demo frontend

`frontend/` contains a small Streamlit app that showcases the API. It talks to the service over HTTP with the demo client's key and has four tabs:

- **Create and track**: create a payment and watch its status change from PENDING to SUCCEEDED or FAILED, with timings.
- **Idempotency**: send the same request again (replay) or a different payload with the same key (422).
- **Concurrency**: fire up to 30 identical requests at once and see that only one payment is created.
- **Live board**: create a batch of payments and watch them settle in real time.

With Docker Compose it starts together with the API at `http://localhost:8501` (set `FRONTEND_PORT` to change it). `DEMO_API_KEY` must be set in `.env`.

To run it locally, with [uv](https://docs.astral.sh/uv/):

```sh
cd frontend
uv sync
API_URL=http://localhost:8080 DEMO_API_KEY=<your key> uv run streamlit run app.py
uv run pytest            # tests
uv run ruff check .      # lint
```

## Monitoring

Spring Boot Actuator exposes operational endpoints under `/actuator`:

| Path                          | Description                                                       |
|-------------------------------|-------------------------------------------------------------------|
| `/actuator/health`            | Overall status (`UP` or `DOWN`), without component details        |
| `/actuator/health/liveness`   | Is the process alive. A failure means it should be restarted      |
| `/actuator/health/readiness`  | Can it serve traffic. Includes the database check, returns `503` when the database is unreachable |
| `/actuator/info`              | Build information (artifact, version, build time)                 |

Other actuator endpoints such as `env`, `beans` and `metrics` are not exposed, because the service has no authentication yet.

## Authentication

Every endpoint except health, info and the API docs requires an API key:

```
Authorization: Bearer <api key>
```

Keys are stored only as SHA-256 hashes. For local use, set `DEMO_API_KEY` in `.env` and a client with that key is created on startup. A missing or unknown key returns `401` with error `UNAUTHORIZED`.

Each payment and each idempotency key belongs to the client that created it. Requesting another client's payment returns `404`, and the same `Idempotency-Key` used by two clients creates two independent payments.

Responses do not include the client: every payment you can see belongs to the client whose key you sent. Clients are managed in the database (`clients` table). There is no API for listing or creating them; the demo client is created from `DEMO_API_KEY` on startup.

## API

| Method | Path             | Description                                        |
|--------|------------------|----------------------------------------------------|
| `POST` | `/payments`      | Create a payment (requires `Idempotency-Key`)      |
| `GET`  | `/payments/{id}` | Get a payment by id                                |
| `GET`  | `/payments`      | List payments, newest first                        |

### Create a payment

```sh
curl -i -X POST localhost:8080/payments \
  -H "Authorization: Bearer $DEMO_API_KEY" \
  -H 'Idempotency-Key: 6f1c2a90-order-42' \
  -H 'Content-Type: application/json' \
  -d '{"amount": 1000, "currency": "USD"}'
```

- `amount` is a positive integer in minor units (for example cents).
- `currency` is an uppercase ISO 4217 code.

### Payment lifecycle

A new payment is returned as `PENDING`. After the creating transaction commits, a background worker charges it through the payment processor and moves it to its final status:

```
PENDING --> SUCCEEDED
        \-> FAILED   (failureReason: card_declined | insufficient_funds | processor_unavailable)
```

Poll `GET /payments/{id}` to see the outcome. The processor in this project is simulated: each charge takes a random time between `min-latency` and `max-latency`, and a share of charges given by `failure-rate` is declined. A status, once final, is never changed again.

If the service stops before a payment is charged, a recovery job picks up payments that are still `PENDING` after `recovery-after` and charges them.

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

A replay returns the response exactly as it was first sent, so it shows the payment as `PENDING` even if it has been processed since. Use `GET /payments/{id}` for the current status.

### Listing

`GET /payments` accepts the optional query parameters `status` (`PENDING`, `SUCCEEDED`, `FAILED`), `currency`, `page` (from 0) and `size` (1 to 100, default 20).

```json
{
  "content": [ { "id": "...", "amount": 1000, "currency": "USD", "status": "PENDING", "failureReason": null, "createdAt": "...", "updatedAt": "..." } ],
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
- `401`: `UNAUTHORIZED`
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

GitHub Actions (`.github/workflows/ci.yml`) runs lint and tests for the API and the frontend, and builds both Docker images, on every push and pull request.

## Project layout

```
src/main/java/io/github/yatoenough/payment_service
  clients           clients, API key generation and hashing, demo client seeder
  common/config     clock, scheduling and async configuration
  common/error      ErrorResponse, error codes, global exception handler
  idempotency       idempotency key storage, request hashing, cleanup job
  payments          controller, service, entity, repository
  payments/dto      request and response records
  payments/validation  ISO 4217 currency constraint
  processing        payment processor interface, simulated processor, async processing, recovery job
  security          API key authentication filter and security configuration
src/main/resources/db/migration   Flyway migrations
frontend/                         Streamlit demo app (uv project)
```

## License

MIT, see [LICENSE](LICENSE).
