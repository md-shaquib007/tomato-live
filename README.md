# Tomato Live

Production-quality Java 21 / Spring Boot 3.x backend for food-order dispatch and live rider tracking.

## Project Overview

Tomato Live implements an end-to-end food-order lifecycle:
- **JWT Authentication & RBAC** (`CUSTOMER`, `RESTAURANT`, `RIDER`, `ADMIN`) with BCrypt password hashing and correlation IDs (`X-Trace-Id`).
- **Idempotent Order Creation** (`Idempotency-Key` scoped per customer) with server-side total calculation and strict state machine transitions.
- **Signed Payment Webhooks** (`X-Signature: t=<unix-seconds>,v1=<hex-hmac-sha256>`) with raw-body HMAC-SHA256 verification, constant-time comparison, timestamp tolerance, and external-event-ID replay protection.
- **Asynchronous Dispatch** via Transactional Outbox + RabbitMQ, Redis GEO (`GEORADIUS`/`GEOSEARCH`) candidate selection, 30-second offer expiry/failover, and pessimistic DB locking + optimistic versioning for race-free offer acceptance.
- **Live Rider Tracking** with Redis GEO + TTL heartbeats, asynchronous relational location history, transparent Haversine ETA calculation, and Server-Sent Events (SSE).
- **Grounded AI Support** (`POST /api/support/ask`) backed by live database/Redis tools (`get_order_status`, `get_latest_rider_location`, `calculate_order_eta`, `classify_delay_reason`).

## Architecture

```
Controller -> Application Service -> Domain Service / State Machine -> DAO Interfaces -> DAO Implementations -> PostgreSQL / Redis / RabbitMQ
```

See [ARCHITECTURE.md](ARCHITECTURE.md) for Mermaid diagrams, concurrency proofs, ETA formulas, and the 50,000 orders/day scaling plan.

## Prerequisites

- Java 21
- Maven 3.9+ (or included `./mvnw` / `.\mvnw.cmd`)
- Docker & Docker Compose (for PostgreSQL, Redis, RabbitMQ, and Testcontainers)

## Environment Variables

Copy `.env.example` to `.env` for local configuration (never commit `.env`):

| Variable | Default | Description |
|---|---|---|
| `SERVER_PORT` | `8080` | HTTP port |
| `DATABASE_URL` | `jdbc:postgresql://localhost:5432/tomato` | PostgreSQL JDBC URL |
| `DATABASE_USERNAME` | `tomato` | DB username |
| `DATABASE_PASSWORD` | `tomato` | DB password |
| `REDIS_HOST` | `localhost` | Redis host |
| `REDIS_PORT` | `6379` | Redis port |
| `RABBITMQ_HOST` | `localhost` | RabbitMQ host |
| `RABBITMQ_PORT` | `5672` | RabbitMQ AMQP port |
| `JWT_SECRET` | (dev default) | HMAC signing key for JWTs (>= 32 bytes) |
| `JWT_EXPIRATION_SECONDS` | `3600` | Access token TTL |
| `PAYMENT_WEBHOOK_SECRET` | `whsec_aiopen_r2_test` | HMAC-SHA256 webhook secret |
| `EVAL_MODE` | `false` | Enables `POST /api/eval/actors` when `true` |
| `DISPATCH_RADIUS_METERS` | `5000` | Nearby rider search radius |
| `OFFER_TIMEOUT_SECONDS` | `30` | Dispatch offer TTL |
| `RIDER_OFFLINE_SECONDS` | `60` | Heartbeat timeout before offline |
| `AVERAGE_RIDER_SPEED_KMH` | `25` | Speed used for ETA calculation |
| `SPRING_PROFILES_ACTIVE` | `local` | Active Spring profile |

## Local Setup & Docker Compose

Start PostgreSQL, Redis, RabbitMQ, and the application:

```bash
docker compose up --build
```

Or start infrastructure only and run Spring Boot locally:

```bash
docker compose up -d postgres redis rabbitmq
./mvnw spring-boot:run
```

## Database Migrations

Flyway runs automatically on startup using `src/main/resources/db/migration/V1__create_users.sql` through `V7__add_user_security_and_password_reset.sql`. Hibernate `ddl-auto` is set to `validate`.

## Running Tests

Unit tests (no Docker required):
```bash
./mvnw clean test
```

Full test suite including Testcontainers integration tests (requires Docker):
```bash
./mvnw verify
```

Specific integration tests:
```bash
./mvnw test -Dtest=DispatchRaceIntegrationTest
./mvnw test -Dtest=PaymentWebhookIntegrationTest
```

## Running the Simulator

Run the 100-rider / 200-order dispatch simulator:
```bash
./mvnw verify -Dit.test=SimulatorIntegrationTest
```

Or against a running database/Redis/RabbitMQ stack:
```bash
./mvnw spring-boot:run -Dspring-boot.run.arguments="--tomato.simulator.enabled=true"
```

## Swagger / OpenAPI

- Swagger UI: `http://localhost:8080/docs`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`
- Health: `http://localhost:8080/actuator/health`
- Metrics: `http://localhost:8080/actuator/metrics`

## API Authentication Examples

Register and login:
```bash
curl -X POST http://localhost:8080/api/auth/register \
  -H "Content-Type: application/json" \
  -d '{"email":"cust1@tomato.local","password":"password123","role":"CUSTOMER","name":"Alice"}'

curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"cust1@tomato.local","password":"password123"}'
```

## Evaluation Mode

Set `EVAL_MODE=true` and call `POST /api/eval/actors` to provision test riders, restaurants, and customers with JWT tokens:
```bash
curl -X POST http://localhost:8080/api/eval/actors \
  -H "Content-Type: application/json" \
  -d '{"riders":10,"restaurants":2,"customers":10,"near":{"lat":12.9716,"lng":77.5946},"rider_capacity":2}'
```

## Webhook Signing Example

```bash
BODY='{"id":"evt_1","type":"payment.succeeded","data":{"order_id":"<ORDER_UUID>","amount":25.00}}'
TS=$(date +%s)
SIG=$(printf "%s.%s" "$TS" "$BODY" | openssl dgst -sha256 -hmac "whsec_aiopen_r2_test" | awk '{print $2}')
curl -X POST http://localhost:8080/api/payments/webhook \
  -H "Content-Type: application/json" \
  -H "X-Signature: t=$TS,v1=$SIG" \
  -d "$BODY"
```

## SSE Tracking Example

Using `curl`:
```bash
curl -N -H "Authorization: Bearer <CUSTOMER_JWT>" http://localhost:8080/api/orders/<ORDER_UUID>/track
```

Using JavaScript `EventSource` (with token via proxy/fetch-event-source or custom headers):
```js
// Using @microsoft/fetch-event-source or standard EventSource if cookie/proxy auth is used:
const es = new EventSource("/api/orders/<ORDER_UUID>/track");
es.addEventListener("order-status", (e) => console.log("Status:", JSON.parse(e.data)));
es.addEventListener("rider-location", (e) => console.log("Location:", JSON.parse(e.data)));
es.addEventListener("eta-update", (e) => console.log("ETA:", JSON.parse(e.data)));
es.addEventListener("dispatch-update", (e) => console.log("Dispatch:", JSON.parse(e.data)));
```

## Smoke Test

Run the end-to-end smoke test script against a running instance (`EVAL_MODE=true`):
```powershell
.\scripts\smoke-test.ps1 -BaseUrl http://localhost:8080
```
Or on Linux/macOS:
```bash
./scripts/smoke-test.sh http://localhost:8080
```

## Feature Status & Known Limitations

- **Implemented**: All core endpoints, JWT/RBAC, Flyway migrations, idempotent orders, signed payment webhooks, Redis GEO + RabbitMQ async dispatch, pessimistic-lock offer acceptance, SSE tracking, Haversine ETA, grounded support tools, simulator, and unit/integration/contract tests.
- **Known Limitations**:
  - Rate limiting uses an in-memory per-instance sliding window; for multi-instance deployments, swap to Redis-backed rate limiting.
  - AI Support uses deterministic tool-driven synthesis when no external LLM key is configured.

## Deployment Instructions (100% Free Tier)

> **Note on Vercel**: Vercel only runs serverless Node.js/Python/Go functions and does not host Java 21 Spring Boot JARs or persistent background workers/SSE. Deploy the provided `Dockerfile` on **Render** (Free Web Service) or **Koyeb** (Free Nano) to get a live HTTPS URL.

### Option A: Single-Database Free Tier (`db-only` mode — $0, no Redis/RabbitMQ required)
If you only have a free PostgreSQL database (e.g. **Neon** or **Supabase**):
1. Deploy this repo as a Docker Web Service on Render/Koyeb.
2. Set environment variables:
   - `SPRING_PROFILES_ACTIVE=db-only`
   - `DATABASE_URL=jdbc:postgresql://<host>:5432/<db>?sslmode=require`
   - `DATABASE_USERNAME=<user>`
   - `DATABASE_PASSWORD=<password>`
   - `JWT_SECRET=<at-least-32-char-random-secret>`
   - `PAYMENT_WEBHOOK_SECRET=whsec_aiopen_r2_test`
   - `ADMIN_EMAIL=admin@tomato.local`
   - `ADMIN_PASSWORD=<strong-admin-password>`
   - `EVAL_MODE=true` (when running evaluator tests)

### Option B: Full Managed Free Tier (Neon + Upstash Redis + CloudAMQP)
1. **PostgreSQL**: Neon (`sslmode=require`)
2. **Redis**: Upstash Redis (`REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `REDIS_SSL=true`)
3. **RabbitMQ**: CloudAMQP Little Lemur (`RABBITMQ_HOST`, `RABBITMQ_PORT=5671`, `RABBITMQ_USERNAME`, `RABBITMQ_PASSWORD`, `RABBITMQ_VIRTUAL_HOST`, `RABBITMQ_SSL=true`)
4. Leave `SPRING_PROFILES_ACTIVE=local` (or `prod`) and `TOMATO_INFRA_MODE=full`.

## Seeded Admin & Security Endpoints

- **Initial Admin**: Seeded on startup via `ADMIN_EMAIL` / `ADMIN_PASSWORD` (`admin@tomato.local` / `Admin@Tomato123` in `local`/`test`).
- **Registration**: `POST /api/auth/register` defaults to `CUSTOMER`, blocks `ADMIN`, and creates `RIDER`/`RESTAURANT` profiles as `active=false` until verified by an `ADMIN` via `POST /api/admin/riders/{id}/verify` or `POST /api/admin/restaurants/{id}/verify`.
- **Password & Session Security**:
  - `POST /api/auth/change-password` (authenticated) — updates password and revokes prior JWTs
  - `POST /api/auth/forgot-password` (public, enumeration-safe) — issues 15-min SHA-256-hashed reset token
  - `POST /api/auth/reset-password` (public) — resets password and revokes prior JWTs
  - `POST /api/auth/logout-all` (authenticated) — revokes all active JWTs via `token_version`

## AI Usage Log

- Used AI coding assistant to scaffold Maven/Spring Boot 3.4 project structure, Flyway migrations, DAO interfaces/implementations, state machine, dispatch locking, SSE tracking, and test suites. All domain rules, concurrency locks, and API contracts were verified against the specification and unit tests.
