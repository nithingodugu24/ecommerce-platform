# Implementation roadmap

Created: 28 October 2026. Based on [the project review](C:/Users/nithi/Desktop/ecommerce-platform/PROJECT_RESUME_REVIEW.md).

Work through these stages in order. Each stage should leave a working, testable increment. All checkboxes start unchecked: this is a plan, not a claim that the fixes have been implemented. Estimates are focused working days for someone familiar with the repository; revise them after Stage 1.

Tests belong in every stage. Add a regression test when fixing a business defect, and keep CI green before moving on. Keep the application local until the security and payment gates pass.

## Stage overview

| Stage | Outcome | Planning estimate |
| --- | --- | --- |
| 1 | Reproducible development setup and CI | 1–3 days |
| 2 | Working connected flows with truthful errors | 2–4 days |
| 3 | Reliable data model and API contracts | 2–4 days |
| 4 | Correct orders and inventory under concurrency | 4–7 days |
| 5 | Recovery from messaging and checkout failures | 4–7 days |
| 6 | Secure access and complete browser sessions | 3–5 days |
| 7 | Payment provider integration in test mode | 3–5 days |
| 8 | Complete storefront and admin experience | 2–4 days |
| 9 | Deployment, measurements, and resume evidence | 3–5 days |

These are work estimates, not calendar deadlines. Stages 4–5 are the core backend differentiators; their completion gates matter more than the estimates.

## Stage 1 — Make the project reproducible

**Goal:** a fresh checkout can build and start without undocumented machine setup.

- [ ] Pick and document one JDK/toolchain configuration for local builds, CI, and containers.
- [ ] Audit the Spring Boot/Cloud and supporting-library compatibility, including springdoc; resolve duplicate dependencies. Different services can use different versions if intentional and tested.
- [ ] Add a root build or script that builds `common-lib` before dependent services.
- [ ] Add the cart Dockerfile, Compose service, database initialization, and required environment settings.
- [ ] Document frontend startup and API base URL; correct gateway port references.
- [ ] Provide a minimal Compose profile; make Elasticsearch/Kibana/Jaeger an optional observability profile.
- [ ] Add readiness/health checks, pin mutable container tags, and provide deterministic demo data and a safe local reset procedure.
- [ ] Expand `.gitignore` and add `.dockerignore` files as needed. Document whether generated frontend assets belong in Git.
- [ ] Add initial CI for backend build/tests and frontend lint/build. Add Testcontainers support for subsequent integration tests; obtain a green smoke test using PostgreSQL.

**Completion gate:** starting from documented prerequisites and a fresh database, build and start all required components, log in, and fetch the real product catalog. CI passes on the same revision. Record the commands used.

**Suggested commit groups:** build/toolchain cleanup → cart container wiring → seed/setup docs → CI and integration-test harness.

## Stage 2 — Fix broken integration and misleading success

**Goal:** successful screens correspond to actual backend operations.

- [ ] Fix the payment controller/service argument order and fallback signature; test the user/order values passed downstream.
- [ ] Fix inventory update `quantity` versus `availableQuantity` and password change `currentPassword` versus `oldPassword` payloads.
- [ ] Move mock behavior behind an explicit demo setting. Connected mode must never fabricate orders, payments, history, or products following an API failure or valid empty result.
- [ ] Keep cart contents after a failed checkout. Clear them only after a confirmed order-creation response, according to the chosen cart workflow.
- [ ] Show distinct pending, failed, and confirmed states. Read the backend order status before claiming that asynchronous confirmation completed.
- [ ] Correct event-name text in the demo/developer view.
- [ ] Make pricing/reservation/order client calls go through separate proxied components so circuit-breaker advice applies. Configure connect/read timeouts. Do not add automatic mutation retries yet.
- [ ] Test 401, business conflict, 503, timeout, and empty-result behavior in connected mode.

**Completion gate:** a real order appears in real order history; stopping a dependency produces a visible error and never a fake success. Payment simulation, if retained temporarily, is explicitly local and labeled as simulation.

## Stage 3 — Establish reliable data and contracts

**Goal:** invalid inputs and inconsistent money representations cannot undermine later reliability work.

- [ ] Add Flyway or Liquibase migrations, including a baseline strategy for existing development data. Use schema validation in deployed profiles.
- [ ] Use `BigDecimal` with explicit decimal columns or integer minor units throughout catalog, order lines, totals, and payments. Define currency and rounding rules.
- [ ] Validate product prices, quantities, inventory changes, identifiers, nonempty item lists, request sizes, and pagination bounds.
- [ ] Add database constraints for stock and quantity invariants, alongside service validation.
- [ ] Normalize duplicate product lines in requests and define deterministic processing order.
- [ ] Standardize API error shapes and status codes. Avoid exposing raw internal exception messages.
- [ ] Publish accurate OpenAPI contracts. Add contract tests for the frontend/backend payloads already known to have drifted.
- [ ] Test migration from an empty database, monetary calculations, and invalid requests.

**Completion gate:** database creation is reproducible; invalid quantities/prices fail predictably; money is represented consistently without converting through `Double`.

## Stage 4 — Make orders and stock correct

**Goal:** enforce business invariants even when buyers and callbacks act concurrently.

- [ ] Fix multi-item reservation so any unavailable item rolls back all stock changes and the reservation write.
- [ ] Make reservation requests idempotent by order/reservation key. Reusing a key with different items must be rejected.
- [ ] Atomically claim reservation release; concurrent duplicate cancellations must release stock once.
- [ ] Guard release SQL and roll back inconsistent or incomplete releases instead of merely logging success.
- [ ] Define and implement order, payment, and reservation transition tables, including a committed/sold reservation state.
- [ ] Use conditional updates or locking/versioning to enforce transitions under concurrency.
- [ ] Prevent cancelled/expired orders from being revived by late payment events; define the required compensation.
- [ ] Add checkout idempotency: bind keys to the authenticated user and request, return the original result on retry, and reject mismatched payload reuse.
- [ ] Make repeated payment initiation return/reconcile the existing attempt according to a documented retry policy. Plan provider idempotency at the same boundary.
- [ ] Test multi-item rollback, competing buyers, duplicate release, response-loss retry, and cancellation/payment races against PostgreSQL.

**Completion gate:** with a fixed initial stock, concurrent buyers cannot reserve beyond availability; repeated checkout creates one logical order; repeated cancellation restores stock once. Transition tests cover allowed and rejected paths.

**Evidence to retain:** test commands, concurrency parameters, resulting order counts, and before/after stock assertions.

## Stage 5 — Recover safely from failures

**Goal:** outages and restarts do not permanently lose work or leak reserved stock.

- [ ] Fix payment outbox retry status so failed sends return to eligible work below the retry limit.
- [ ] Add transactional outbox claiming, processing leases, expiry/reclaim, backoff, and a terminal-failure replay path.
- [ ] Move transactional helper operations through a separate bean or explicit transaction boundary.
- [ ] Carry stable event IDs and schema/aggregate metadata in event envelopes.
- [ ] Persist consumer deduplication markers in the same local transaction as business changes.
- [ ] Configure explicit Kafka retries, dead-letter handling, replay, and acknowledgment after durable processing. Define missing-entity handling.
- [ ] Complete the durable checkout workflow: persist intent, reserve, confirm/finalize, or compensate. Cover order-write failure after reservation and ambiguous remote outcomes.
- [ ] Add abandoned-order/reservation expiry and orphan reconciliation, coordinated with confirmation so sold stock cannot be released later.
- [ ] Publish product deactivation/deletion through the outbox and keep inventory consistent; align active-product visibility rules.
- [ ] Test Kafka outages, worker crashes after claim and after send, two publisher instances, duplicate/reordered messages, and expiry races.

**Completion gate:** stop Kafka, create pending work, restore it, and verify eventual convergence. Kill/restart a publisher and recover its claimed work. An abandoned checkout releases stock, while a completed order keeps its sold-stock disposition.

**Evidence to retain:** a repeatable failure demonstration and database assertions showing no duplicate business effects. Broker delivery itself can still be duplicated.

## Stage 6 — Secure access and finish sessions

**Goal:** authentication, authorization, and browser sessions work across the complete flow.

- [ ] Strip untrusted identity headers at the gateway for every route, including public routes.
- [ ] Enforce explicit service authorization rules and authenticate internal callers. Configure service JWT validation where appropriate.
- [ ] Enforce authenticated ownership on payment lookup and all order/cart operations. Make controller handlers public and verify method-security coverage.
- [ ] Restrict credentialed CORS to configured origins, and rate-limit login and checkout.
- [ ] Implement browser refresh and logout with deliberate cookie/credential behavior. A same-origin deployment can simplify this.
- [ ] Configure HTTPS cookie behavior; choose access-token storage deliberately and minimize persistent browser token exposure.
- [ ] Test refresh rotation under concurrency, inactive/revoked accounts, password changes, and session invalidation. Add CSRF protection appropriate to cookie-authenticated endpoints.
- [ ] Test forged identity headers, unauthorized internal requests, admin access, and user A accessing user B's resources.

**Completion gate:** expired sessions refresh or end cleanly; logout invalidates refresh access; cross-user and forged-header requests cannot access protected data.

## Stage 7 — Integrate one payment provider

**Goal:** demonstrate a real provider's test-mode checkout, webhook, and refund lifecycle.

- [ ] Choose one provider and implement test-mode payment/session creation using authoritative backend amount and currency.
- [ ] Use provider idempotency keys and reconcile uncertain responses to prevent repeated external operations.
- [ ] Verify webhook signatures using the raw request body and provider requirements.
- [ ] Persist provider event IDs transactionally and enforce the state rules from Stage 4.
- [ ] Handle duplicate, delayed, failed, and reordered callbacks through the Stage 5 recovery mechanisms.
- [ ] Implement refunds with provider references and pending/completed/failed outcomes, including late authorization after cancellation.
- [ ] Remove the browser-controlled success endpoint from deployed profiles; retain a simulator only as an isolated local test facility if useful.
- [ ] Add integration tests for signature rejection, duplicate callbacks, payment failure, refund failure/retry, and callback-before-response races.

**Completion gate:** complete a provider test payment and refund; verify provider and application state agree. Invalid signatures cannot change state, and callback replay creates one logical outcome.

**Scope:** test-mode integration is sufficient for the portfolio. Keep claims accurate about which operations are simulated versus provider-backed.

## Stage 8 — Complete the product experience

**Goal:** the frontend exposes the reliable backend through complete customer and admin workflows.

- [ ] Load the authenticated server cart, define guest-cart merge behavior, and isolate local state between accounts. Surface sync failures.
- [ ] Persist delivery-address snapshots with orders and show them in order details.
- [ ] Implement backend category filtering before pagination; handle stale search requests.
- [ ] Store product image references. Remove fabricated default reviews, ratings, and discount claims unless backed by actual data.
- [ ] Show persisted order/payment progress and valid retry/cancellation actions.
- [ ] Complete admin product edit/deactivation and inventory updates, including validation/conflict errors.
- [ ] Add keyboard support, accessible dialogs/buttons/forms, mobile layouts, and distinct loading/empty/error states.
- [ ] Add a small browser suite covering sign-in, cart, checkout, payment status, cancellation, account switching, and admin access. Use generated API types or TypeScript where they prevent integration drift.

**Completion gate:** the complete customer journey works on desktop and mobile with keyboard access, and account switching cannot display another account's cart or order state.

## Stage 9 — Deploy and collect resume evidence

**Goal:** another person can inspect, run, and verify the engineering claims.

- [ ] Make integration and browser checks required CI jobs. Add dependency/security checks and remove obsolete placeholder tests.
- [ ] Add a compact operational dashboard: order outcomes, confirmation delay, outbox backlog/oldest age, consumer lag, expiry, and payment/refund failures. Keep order IDs in traces/logs rather than metric labels.
- [ ] Capture a request-to-Kafka trace and write a short stuck-order diagnosis/recovery walkthrough.
- [ ] Run reproducible catalog and checkout benchmarks, including a hot product and cache comparisons. Record dataset, resources, duration, offered load, latency percentiles, errors, and stock correctness.
- [ ] Measure recovery time after a Kafka outage; set performance/recovery thresholds from observed baselines.
- [ ] Deploy with HTTPS, private dependencies, protected secrets, non-root containers, test accounts, and seed/reset instructions. Measure resource use before selecting hosting capacity.
- [ ] Rewrite the README with architecture and failure-flow diagrams, verified commands, limitations, CI evidence, benchmark methodology, and demo links.
- [ ] Record a short video showing successful checkout and one failure/recovery scenario.
- [ ] Write resume bullets using actual measurements and link them to evidence in the repository.

**Completion gate:** someone following the README can reproduce the core demo. Every quantified resume claim has a saved test/benchmark result and documented conditions.

## Suggested checkpoints

**After Stage 2:** a credible local integration demo; correctness/security work remains.

**After Stage 5:** the main distributed-systems interview story is implemented and tested locally.

**After Stage 7:** access controls and provider test-mode commerce are ready for deployment verification.

**After Stage 9:** the full portfolio package is ready to share, subject to its documented limitations.

If time is short, reduce Stage 8 polish and Stage 9 hosting scope. Keep the business correctness, recovery, security, and evidence gates. A reproducible local demo plus recorded walkthrough is useful while hosting remains pending.

Defer extra services, Kubernetes/service meshes, AI chat, recommendations, GraphQL, and multiple payment providers until the core stages are complete or a specific target role justifies them.
