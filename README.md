# E-Commerce Platform

A distributed e-commerce platform built with Java 17, Spring Boot, PostgreSQL, Apache Kafka, Redis, and React. It implements authoritative pricing, atomic stock reservation, idempotent checkout, a leased transactional outbox, signed Stripe test-mode webhooks, refund reconciliation, and end-to-end observability.

## Architecture

```mermaid
flowchart LR
  UI["React Storefront (Nginx)"] --> GW["API Gateway"]
  GW --> AUTH["Auth Service"]
  GW --> PROD["Product Service"]
  GW --> CART["Cart Service"]
  GW --> ORD["Order Service"]
  GW --> PAY["Payment Service"]
  GW -. "service discovery" .-> EUR["Discovery Service (Eureka)"]

  CART -- "Feign (pricing, order)" --> PROD
  CART -- "Feign" --> ORD
  ORD -- "Feign (pricing, reserve)" --> PROD
  ORD -- "Feign" --> INV["Inventory Service"]
  PAY -- "Feign (order lookup)" --> ORD
  PAY -- "Checkout & refunds" --> STRIPE["Stripe (Test Mode)"]

  PROD <--> REDIS["Redis Cache"]
  PROD <--> KAFKA["Apache Kafka"]
  ORD <--> KAFKA
  INV <--> KAFKA
  PAY <--> KAFKA
```

| Service | Responsibility |
| --- | --- |
| `api-gateway` | JWT verification, trusted identity header injection, per-IP rate limiting, CORS, request ID propagation, and routing |
| `discovery-service` | Eureka service registry with actuator health probes |
| `auth-service` | User registration, RBAC (`USER` / `ADMIN`), BCrypt credentials, rotating HTTP-only refresh tokens, and account status management |
| `product-service` | Product catalog, authoritative batch pricing, Redis read-through caching with PostgreSQL fallback, and catalog lifecycle events |
| `cart-service` | User-scoped carts, duplicate item merging, price snapshots, and checkout orchestration |
| `inventory-service` | Atomic stock reservation, finalization, release, and expired reservation cleanup |
| `order-service` | Durable checkout intent, idempotent order creation, state machine transitions, cancellation, and unpaid order expiry |
| `payment-service` | Stripe test-mode Checkout Sessions, raw-body HMAC webhook verification, idempotent payment tracking, and automated refund reconciliation |
| `common-lib` | Shared DTOs, Kafka topic constants, event contracts, and unified `ApiError` responses |
| `frontend` | React + Vite + Tailwind storefront with guest-to-user cart merge, checkout, payment status polling, order management, account settings, and admin console |

Each business service owns an isolated PostgreSQL database managed with Flyway migrations. State changes and outgoing domain events are persisted atomically via a transactional outbox, while Kafka consumers enforce idempotency through transactional inbox markers and dead-letter topics (`.DLT`).

Detailed guides: [Architecture & Design](docs/architecture.md) | [Operations & Recovery](docs/operations.md) | [Catalog Baseline](docs/benchmarks/README.md)

## Quick Start

Prerequisites: JDK 17+, Maven 3.9+, Node 22+, Docker with Linux containers, and PowerShell 7 (Windows) or Bash (Linux/macOS).

```powershell
# Windows (PowerShell)
./scripts/setup.ps1
```

```bash
# Linux / macOS
./scripts/setup.sh
```

The setup script generates strong local secrets in an ignored `.env` file without overwriting existing configuration. Optionally set `DEMO_SEED_ENABLED=true` and Stripe test keys (`STRIPE_SECRET_KEY`, `STRIPE_WEBHOOK_SECRET`) in `.env`.

Start the platform:

```bash
docker compose -p ecommerce up --build -d
```

- Storefront: `http://localhost:3000`
- API Gateway: `http://localhost:8080`

When `DEMO_SEED_ENABLED=true`, initial sample products and an admin account (`admin@example.test`, password in `.env`) are seeded on startup. Inventory becomes available once the product creation events are processed by `inventory-service`.

To include Prometheus, Grafana, Jaeger, Fluent Bit, Elasticsearch, and Kibana:

```bash
docker compose -p ecommerce -f docker-compose.yml -f docker-compose.observability.yml --profile observability up --build -d
```

For frontend hot-reload development:

```bash
cd frontend
npm ci
npm run dev
```

Vite proxies API traffic to `http://localhost:8080`. Access tokens remain in memory and refresh tokens are stored in `HttpOnly` cookies.

## Verification

Run the full backend unit and integration test suite (Flyway schema validation, PostgreSQL concurrency and outbox recovery, Embedded Kafka consumer & DLT delivery, and security filters):

```bash
mvn -B -ntp -Pintegration verify
```

Integration tests start PostgreSQL containers automatically via Testcontainers, or use an isolated local PostgreSQL cluster when `TEST_DATABASE_URL` is configured (see [docs/operations.md](docs/operations.md)).

Run frontend lint, unit tests, production build, and Playwright end-to-end tests across desktop and mobile viewports:

```bash
cd frontend
npm ci
npm run lint
npm test
npm run build
npx playwright install chromium
npm run test:e2e
```

## Benchmarks

- `node scripts/benchmark.mjs` records a closed-loop HTTP GET workload as structured JSON.
- `scripts/checkout.k6.js` provides an optional k6 workload covering checkout retries and cancellation.

See [docs/benchmarks/README.md](docs/benchmarks/README.md) for methodology and recorded baseline measurements.

## Operational Scope

- Local Docker Compose deploys single-node PostgreSQL, Kafka, and Redis instances for development and verification rather than multi-node high availability.
- Payments run exclusively in Stripe test mode (`sk_test_` keys and test-mode webhooks are enforced).
- Gateway rate limiting is tracked per gateway instance in memory.
- Internal operator endpoints (outbox inspection/replay, failed refund retry) require trusted internal credentials and `ADMIN` identity and are intentionally excluded from public gateway routes.
