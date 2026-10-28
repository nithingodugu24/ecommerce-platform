# Local operations

## Start a fresh demo

Run `./scripts/setup.ps1`, optionally set `DEMO_SEED_ENABLED=true` in `.env`, then run `docker compose -p ecommerce-resume up --build -d`. The project name creates a separate volume namespace from earlier development stacks. Optional seeding creates `admin@example.test`; its generated password is in the ignored `.env`.

Existing Hibernate-managed databases are not automatically baselined. Back them up and compare schemas before preparing an explicit migration/baseline. A fresh Compose project is the recommended demo setup; existing volumes are preserved.

For metrics, tracing and collected logs:

```powershell
docker compose -p ecommerce-resume -f docker-compose.yml -f docker-compose.observability.yml --profile observability up --build -d
```

Grafana: `http://localhost:3001`, user `admin`, generated password in `.env`. The Commerce operations dashboard is provisioned automatically. Prometheus: `http://localhost:9090`; Jaeger: `http://localhost:16686`; Kibana: `http://localhost:5601`.

## Stripe test mode

Set `STRIPE_SECRET_KEY` and `STRIPE_WEBHOOK_SECRET` in `.env`. Never commit keys. Forward Stripe CLI test events to `localhost:8080/payments/webhook` and configure its signing secret. Open an owned pending order and prepare secure checkout. Complete provider test checkout, then refresh order history. Only a verified callback confirms payment; the return URL does not.

Cancel an order and inspect payment/refund state until reconciliation completes. Test duplicate callbacks, failed payments and signature rejection. Live keys and live webhook events are rejected. Real provider verification needs your Stripe test account; mock-provider tests alone do not verify that account integration.

## Diagnose a stuck order

1. Find its persisted state and correlate its request ID in logs/traces.
2. Inspect outbox pending/failed counts, consumer lag, the relevant DLT, and processed-event markers.
3. Restore the failing dependency and allow retries. Database row claims release when a worker's connection terminates.
4. For exhausted retries, fix the cause and use the owning service's private ADMIN endpoint: `/admin/outbox/{service-name}/{row-id}/replay`. It requires trusted service credentials and ADMIN identity and is intentionally absent from public gateway routes.
5. Replay preserves event identity. Verify order, payment and inventory convergence afterward.

Failed refunds can be retried through the private ADMIN endpoint `/admin/refunds/{payment-id}/retry` after reviewing the failure. A terminal provider failure starts a new numbered idempotency attempt; uncertain/pending results keep their original key.

DLT records need explicit review and replay with their original event ID. No public replay UI is supplied.

## Tests and measurements

Run `mvn -B -ntp -Pintegration verify`. Tests use PostgreSQL containers when `TEST_DATABASE_URL` is absent. The local fallback uses an isolated loopback-only PostgreSQL cluster, user `ecommerce`, and dedicated `inventory_test` plus `{service_name}_test` databases. Fixtures modify test data: never point the variable at valuable data.

Inside `frontend`, run `npm ci`, `npm run lint`, `npm test`, `npm run build`, `npx playwright install chromium`, and `npm run test:e2e`. Browser tests intercept API responses; they supplement full-stack verification.

`node scripts/benchmark.mjs` records a GET baseline. Configure `BENCHMARK_URL`, `REQUESTS`, `CONCURRENCY`, and `BENCHMARK_OUTPUT`. Retain dataset, cache state, tested revision and resource settings alongside the JSON. This closed-loop workload is not a production capacity claim.

Optional `scripts/checkout.k6.js` tests checkout retry and cancellation with `BASE_URL`, `ACCESS_TOKEN` and `PRODUCT_ID`. Use isolated data and sufficient stock. Its initial threshold is a test criterion, not an achieved result. The script is not run automatically because it creates orders.

## Deployment boundary

Business services and dependencies have no host-published ports. Before public hosting, configure trusted HTTPS termination, set `APP_SITE_URL` and `COOKIE_SECURE=true`, protect secrets and review resource limits. Local single-node dependencies do not demonstrate high availability. The gateway's in-memory rate limit is per process.

`docker compose -p ecommerce-resume stop` preserves data. Normal setup and stop commands do not remove volumes.
