# Implementation verification

Date: 28 October 2026. This report separates implemented code, executed tests and environment-dependent checks.

## Implemented

- Root Maven build, CI workflows, complete cart/container wiring, same-origin frontend hosting, optional observability stack and generated local secrets.
- Flyway schemas for six business databases, decimal monetary values, request constraints, bounded pagination and OpenAPI documentation.
- Durable checkout intent, user/request-bound idempotency, inventory reservation rollback, serialized release/finalization, expiry compensation and product deactivation events.
- Transaction-scoped outbox claims, bounded retry/backoff, private replay endpoints, stable event identity, transactional inboxes and Kafka dead-letter recovery.
- Trusted service-request credentials, gateway identity sanitation, ownership checks, per-process rate limiting, refresh rotation, origin checks and session revocation on password change.
- Stripe test-mode checkout, raw-body signature verification, callback deduplication, cancellation/refund compensation, pending-refund reconciliation and private retry of terminal refund failures.
- Truthful connected-mode UI, explicit demo catalog, memory-only access tokens, server cart synchronization, idempotent guest-cart merge, delivery-address snapshots, product images/filtering, admin edits and accessible dialogs.
- Prometheus metrics/Grafana dashboard, tracing/logging overlay, operations guide, benchmark scripts and saved catalog baseline.

## Executed checks

Final results: **37 backend tests, 5 frontend API-client tests and 8 desktop/mobile browser checks passed**, with zero backend failures or skipped tests. Frontend lint/build also passed. [Machine-readable test summary](test-results.json).


- Maven integration verification against a new isolated native PostgreSQL 18.1 cluster. Tests normally support Testcontainers; the container path itself was not exercised here.
- Startup/security smoke tests for all six business services, with external discovery, tracing and listener startup disabled in those tests.
- Migration/entity compatibility checks, concurrent reservation/release tests, multi-item rollback, request replay, order ownership and cancelled-order transition checks.
- PostgreSQL-backed outbox retry, row-claim rollback and inbox transaction/deduplication tests.
- Real embedded Kafka broker delivery with stable event headers.
- Stripe signature tests and database-backed late-payment/refund tests using a mocked provider; these do not call a Stripe account.
- Gateway identity-header sanitation, auth login/refresh/logout/origin checks.
- Frontend lint, five API-client tests, production build, and eight browser checks across desktop/mobile. Browser checks use intercepted backend responses.
- Both base and observability Compose configurations parse successfully.
- A real product-service GET benchmark against 1,000 synthetic products. See [conditions and raw results](benchmarks/README.md).

## Remaining verification and account work

1. Docker Desktop fails during its local inference-manager startup. No factory reset or user-data removal was attempted. Full Compose startup, Redis cache integration, provisioned dashboards, collected logs and cross-container end-to-end behavior remain unverified on this machine.
2. Stripe test keys were not supplied. Provider API/account permissions, a real signed test callback, test payment and test refund still need to be checked with the user's account. Add keys through the ignored `.env`, not chat or Git.
3. CI workflows are written and their commands were run locally. Hosted CI results and required branch checks need a push and repository access; no push was requested or performed.
4. The benchmark is short, local and directly targets the product service with in-process caching. No Redis comparison, sustained checkout load, outage recovery-time measurement or production capacity result is claimed.
5. No public hosting was requested after clarification: deployment is prepared locally. A live demo recording and an incident trace from the complete running stack remain follow-up evidence work.

## Resume wording

Supported by the implemented code and automated checks:

> Built a Java/Spring Boot commerce platform with durable checkout intent, idempotent requests, guarded PostgreSQL stock updates and recoverable Kafka outboxes; tested concurrent buyers, duplicate cancellation and payment/cancellation races.

> Added transactional consumer deduplication, signed Stripe test-mode callback handling and refund compensation, with database-backed recovery tests and desktop/mobile UI checks.

Do not describe mock-provider verification as a completed Stripe account integration or present the catalog smoke benchmark as production throughput.

## Preserved work

The pre-existing edit to `ProductTests.java` remains outside these commits. The prior README, including its pre-existing local additions, is retained in [previous-readme.md](previous-readme.md); the current README has been revised for the implemented behavior.
