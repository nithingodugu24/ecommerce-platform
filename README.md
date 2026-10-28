# E-commerce platform

A Java/Spring Boot commerce project with six business services and a React storefront. The core work covers authoritative pricing, concurrent stock reservations, idempotent checkout, recoverable Kafka publication and Stripe test-mode callbacks.

## Run locally

Prerequisites: PowerShell 7, JDK 17, Maven 3.9+, Node 22 and Docker with Linux containers.

```powershell
./scripts/setup.ps1
# Optional: set DEMO_SEED_ENABLED=true and Stripe test keys in the ignored .env
mvn -B -ntp verify
docker compose -p ecommerce-resume up --build -d
```

Storefront: `http://localhost:3000`. Gateway: `http://localhost:8080`. Register a user to shop. Optional seeding creates two products and `admin@example.test`; its generated password is in `.env`. Inventory becomes available after product events are consumed.

For frontend development, run `npm ci` and `npm run dev` inside `frontend`. Vite proxies requests through the gateway. Access tokens stay in memory and refresh tokens use HTTP-only cookies.

Use a fresh Compose project namespace for databases created before Flyway migrations. Existing databases need a reviewed migration/baseline; they are never reset automatically.

## Architecture

| Component | Responsibility |
| --- | --- |
| Gateway / Eureka | JWT validation, identity-header sanitation, routing and discovery |
| Auth | Users, roles, passwords and rotating refresh tokens |
| Products | Catalog, pricing, Redis caching and lifecycle events |
| Orders | Durable checkout intent, idempotency, order state and expiry |
| Inventory | Atomic reservation, finalization and release |
| Payments | Stripe test checkout, signed callbacks and refund reconciliation |
| Cart | User-scoped carts and price snapshots |
| Common library | Shared request and event contracts |

Each business service owns a PostgreSQL database on one local server. Kafka carries domain events. Local database changes and outgoing events share a transaction; PostgreSQL locks and transactional inboxes protect duplicate/concurrent processing. Delivery remains at least once.

[Architecture and tradeoffs](docs/architecture.md) | [Setup and recovery](docs/operations.md) | [Roadmap](IMPLEMENTATION_ROADMAP.md) | [Original review](PROJECT_RESUME_REVIEW.md)

## Verify

```powershell
mvn -B -ntp -Pintegration verify
cd frontend
npm ci
npm run lint
npm test
npm run build
npx playwright install chromium
npm run test:e2e
```

Database tests cover migration/schema compatibility, reservation rollback, competing buyers, duplicate release, checkout idempotency and state transitions. Unit tests cover webhook signatures and outbox retries. Browser tests cover truthful connected-mode errors and keyboard interaction at desktop/mobile sizes. See [the verification report](docs/verification.md) for executed checks and their limits.

## Observability and benchmarks

The optional observability overlay supplies Prometheus/Grafana, Jaeger and Fluent Bit/Elasticsearch/Kibana. Operational gauges cover order states, pending/failed outbox work, reserved inventory and refunds. Commands are in [operations](docs/operations.md).

`node scripts/benchmark.mjs` records a GET workload as JSON. `scripts/checkout.k6.js` supplies an optional mutating checkout workload. Publish results together with dataset, service resources and cache conditions. No production traffic or capacity is claimed.

## Scope

This is a portfolio deployment with single-node dependencies. Stripe operates in test mode only. Account verification needs test credentials; public hosting and HTTPS remain operational work. Operator replay is private. Rate limits are per gateway process. Intercepted browser fixtures do not replace full-stack verification.

Previous README text, including pre-existing local edits, is retained in [the earlier README](docs/previous-readme.md).
