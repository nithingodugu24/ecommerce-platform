# Local Operations and Recovery

## Starting the Stack

Generate local secrets in `.env` (existing values are preserved):

```powershell
# Windows (PowerShell)
./scripts/setup.ps1
```

```bash
# Linux / macOS
./scripts/setup.sh
```

Optionally enable initial sample data in `.env` by setting `DEMO_SEED_ENABLED=true`. This seeds sample products and `admin@example.test` (using the generated `DEMO_ADMIN_PASSWORD` in `.env`).

Start core services:

```bash
docker compose -p ecommerce up --build -d
```

Start with the full observability stack (Prometheus, Grafana, Jaeger, Fluent Bit, Elasticsearch, Kibana):

```bash
docker compose -p ecommerce -f docker-compose.yml -f docker-compose.observability.yml --profile observability up --build -d
```

Stop services while preserving database and broker volumes:

```bash
docker compose -p ecommerce stop
```

> Note: Existing databases created prior to Flyway migrations are never reset automatically. Use a fresh Compose project namespace or apply an explicit Flyway baseline after backing up data.

### Local Endpoints

| Service | URL | Notes |
| --- | --- | --- |
| Storefront | `http://localhost:3000` | Public React UI (unprivileged Nginx on container port 8080) |
| API Gateway | `http://localhost:8080` | Public API entry point |
| Grafana | `http://localhost:3001` | User `admin`, password in `.env`; operations dashboard auto-provisioned |
| Prometheus | `http://localhost:9090` | Scrapes gateway + all 6 business services |
| Jaeger | `http://localhost:16686` | Distributed traces (`X-Request-ID` / OTLP) |
| Kibana | `http://localhost:5601` | Structured JSON logs collected via Fluent Bit |

## Stripe Test Mode

1. Set `STRIPE_SECRET_KEY` (`sk_test_...`) and `STRIPE_WEBHOOK_SECRET` (`whsec_...`) in `.env`. Live keys and live webhook events are rejected by `payment-service`.
2. Forward webhook events locally using the Stripe CLI:

```bash
stripe listen --forward-to http://localhost:8080/payments/webhook
```

3. Copy the signing secret output by `stripe listen` into `STRIPE_WEBHOOK_SECRET` and restart `payment-service`.
4. Complete a checkout from an owned `PENDING` order and verify order confirmation arrives via the signed webhook callback (returning to the storefront URL alone never marks an order paid).
5. Cancel a paid order and observe `REFUND_PENDING` -> `REFUNDED` reconciliation.

## Operational Runbook

### Diagnosing a Stuck Order

1. **Correlate the request**: Search Jaeger or Kibana using the `X-Request-ID` returned on the response or the `orderId`.
2. **Inspect service metrics**: Check Grafana/Prometheus gauges for pending/failed outbox counts, reserved inventory, active refunds, and Kafka consumer lag.
3. **Verify outbox health**: Transient broker or downstream outages recover automatically once the dependency returns; crashed worker leases expire after 60 seconds and are reclaimed automatically.
4. **Inspect exhausted outbox rows**: Query the owning service's private admin endpoint (requires `X-Internal-Key` and `X-USER-ROLE: ADMIN`; intentionally not exposed on the public gateway):
   - `GET /admin/outbox/{service-name}/failed`
5. **Replay failed outbox rows** after fixing the root cause:
   - `POST /admin/outbox/{service-name}/{row-id}/replay`
   - Replay preserves the original `eventId`, so downstream transactional inboxes remain idempotent.
6. **Review dead-letter topics**: Inspect `<topic>.DLT` records for poison-pill payloads, fix data/schema issues, and republish with the original `eventId` header if replay is appropriate.

### Retrying Failed Refunds

1. List failed refunds via `payment-service`'s private admin endpoint:
   - `GET /admin/refunds/failed`
2. Investigate the stored provider error and confirm whether funds were already returned in the Stripe Dashboard.
3. Retry safely:
   - `POST /admin/refunds/{payment-id}/retry`
   - Terminal provider failures advance to a new numbered idempotency attempt; uncertain or pending outcomes reuse the existing key to prevent double refunds.

### Disabling a Compromised Account

Admins can disable or re-enable accounts through `auth-service` (`PATCH /users/{userId}/status` with `{"enabled": false}`), which immediately revokes all active refresh tokens for that user.

## Testing and Benchmarking

### Backend Integration Suite

```bash
mvn -B -ntp -Pintegration verify
```

- By default, integration tests launch ephemeral PostgreSQL containers via Testcontainers.
- To run against an isolated local PostgreSQL cluster instead, set `TEST_DATABASE_URL` (for example `jdbc:postgresql://127.0.0.1:55432/inventory_test`) with user `ecommerce` and dedicated `{service_name}_test` databases. Tests truncate tables during execution — never point `TEST_DATABASE_URL` at non-test data.

### Frontend Verification

```bash
cd frontend
npm ci
npm run lint
npm test
npm run build
npx playwright install chromium
npm run test:e2e
```

Playwright E2E tests verify storefront flows across desktop and mobile viewports using deterministic mocked API routes; they complement rather than replace full-stack Docker Compose checks.

### Performance Scripts

- **Catalog GET baseline**:
  ```bash
  BENCHMARK_URL=http://127.0.0.1:8080/products REQUESTS=300 CONCURRENCY=10 node scripts/benchmark.mjs
  ```
- **Checkout k6 workload**:
  ```bash
  k6 run -e BASE_URL=http://127.0.0.1:8080 -e ACCESS_TOKEN=<jwt> -e PRODUCT_ID=<id> scripts/checkout.k6.js
  ```
  Run only against isolated test data with adequate stock.

## Production Deployment Checklist

Business services, databases, Kafka, and Redis do not publish host ports in `docker-compose.yml`. Before exposing the platform publicly:

- Terminate TLS at a reverse proxy/load balancer and set `APP_SITE_URL` to the public HTTPS origin.
- Set `COOKIE_SECURE=true` so refresh cookies are sent exclusively over HTTPS.
- Replace the shared `INTERNAL_SERVICE_KEY` with mTLS or per-service scoped credentials.
- Move gateway rate limiting to a shared store (such as Redis) when running multiple gateway replicas.
- Provision managed multi-AZ PostgreSQL, Kafka, and Redis clusters with automated backups and secret rotation.
