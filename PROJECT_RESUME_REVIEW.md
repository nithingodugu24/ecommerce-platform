# E-commerce platform: resume and engineering review

Reviewed: 27 October 2026. Intended audience: a student or early-career engineer targeting Java backend or backend-focused full-stack roles. This role assumption follows the project's emphasis; no resume or target job description was supplied.

## 1. Assessment

**This is already a substantial portfolio foundation. Its next improvement should be correctness and evidence, followed by deployment and presentation.** More service names will add less value than demonstrating that one checkout survives duplicate requests, concurrent buyers, Kafka outages, and delayed payments.

The strongest positioning is: **a reliable order-processing platform demonstrating distributed transactions, inventory concurrency, and recovery from failures**. E-commerce supplies a familiar business setting; the engineering of checkout should supply the distinction.

At present, the repository demonstrates considerable architectural breadth, but its production-readiness claims exceed the available verification. A reviewer can see meaningful implementation, yet several defects undermine the main transaction flow. Fixing these provides excellent material for interviews: the failure, the invariant, the design decision, and the test that proves it.

This is a qualitative assessment, not a hiring score or guarantee.

## 2. Review coverage and verification

I inventoried the whole project tree and reviewed all service boundaries, frontend workflows, shared contracts, build manifests, test files, Compose configuration, database initialization, and logging/tracing setup. Detailed inspection focused on controllers, authentication, business services, inventory SQL, Kafka listeners, outbox publishers/schedulers, and browser/API integration. Generated bundles, dependency directories, and Maven wrapper binaries were not treated as application source. This is a repository review, not a completed penetration test or runtime audit.

The Java modules contain 226 files under `src/main` and 11 test files. There are six business services, a gateway, a discovery service, and a shared library, plus a React storefront.

| Check performed | Result | What it establishes |
| --- | --- | --- |
| Frontend `npm run build` | Passed | Vite can produce a production bundle; does not establish browser/API correctness |
| `mvn -B -ntp -o -f <service>/pom.xml test-compile`, all eight services | Passed | Application/test compilation using locally cached dependencies; some modules used incremental outputs |
| `mvn -B -ntp -f common-lib/pom.xml verify` | Passed | Shared library build; no test sources found there |
| Test inspection | Mostly empty context-load tests; empty product test classes; cache test prints output without assertions | No convincing automated evidence of business correctness |
| Docker engine availability | Unavailable | Full-stack startup, integration tests, UI behavior, security exploits, and load tests were not executed |

Compilation used Maven's configured Java 19 runtime with source/release 17 settings; `java` on PATH reported Java 21. Container builds target Java 17. A documented, consistent toolchain would improve reproducibility.

Existing edits to README and `ProductTests.java` were preserved. No application fixes were made as part of this report.

## 3. Existing strengths worth retaining

| Existing work | Why it is useful evidence | What would make it convincing |
| --- | --- | --- |
| Product, order, inventory, payment, auth, and cart ownership | Shows domain decomposition beyond CRUD | Explain boundaries and the operational cost of separating them |
| Server-side pricing and order price snapshots | Demonstrates that checkout does not trust browser prices | Persist all monetary values consistently and test catalog price changes |
| Conditional inventory update | Strong starting point for preventing overselling | Prove multi-item atomicity and concurrent reservation/release behavior |
| Transactional outbox records | Addresses a real database/message dual-write problem | Demonstrate retries, process crashes, and duplicate handling |
| Kafka-driven payment/order/cancellation processing | Shows eventual consistency and compensation concepts | Define valid transitions and test late or reordered events |
| Redis cache with mutation eviction | More complete than adding a cache annotation to one GET | Measure hit/miss latency and verify invalidation |
| Hashed refresh-token secrets and rotation | Meaningful authentication implementation | Finish browser refresh integration and concurrent rotation behavior |
| Request IDs, structured logs, trace propagation and outbox trace links | Shows attention to diagnosis across asynchronous boundaries | Capture a trace of a failure and its eventual recovery |
| React storefront and admin interactions | Makes backend work easier to demonstrate | Ensure displayed success reflects persisted backend state |

## 4. Fix these before presenting a live demo

The following are findings from source inspection. Their consequences follow the code paths; they have not been reproduced against running services in this review. P0 means a main-flow, integrity, or access-control issue to resolve before public demonstration. P1 means the next reliability/completeness work.

### P0: payment arguments are reversed

`PaymentsController.pay` calls `paymentService.pay(userId, orderId)`, while the interface and implementation expect the order identifier first. Both parameters are strings, so compilation cannot catch this. The implementation then sends the swapped identifiers to order validation. The circuit-breaker fallback also takes only one string argument, whereas the guarded method takes two.

**Change:** align the contract and caller; consider a named request object or identifier types where positional confusion is likely. Fix the fallback signature. **Acceptance:** a controller-to-client test proves the authenticated user and requested order arrive in the correct positions, including dependency failure. See [PaymentsController](C:/Users/nithi/Desktop/ecommerce-platform/payment-service/src/main/java/com/nithingodugu/ecommerce/paymentservice/controller/PaymentsController.java:19) and [PaymentServiceImpl](C:/Users/nithi/Desktop/ecommerce-platform/payment-service/src/main/java/com/nithingodugu/ecommerce/paymentservice/service/impl/PaymentServiceImpl.java:50).

### P0: the UI reports successful commerce operations after failure

Checkout creates a synthetic order on any API error and then clears the cart. Payment initiation substitutes a fake payment session on failure; webhook failure still sets `paymentSuccess` to true. Order history substitutes sample orders on fetch failure. Product listing substitutes mock data even when a real query returns no results. These behaviors can hide backend bugs and produce a misleading demo.

**Change:** make demo mode an explicit, isolated application setting. In connected mode, show errors, retain the cart after failed checkout, distinguish payment initiation from confirmation, and poll/read persisted order status before declaring confirmation. A browser cannot know that Kafka processed an event merely because a webhook returned 202. The displayed `payment.completed` topic also differs from the implemented `payment.authorized` topic.

**Acceptance:** simulate a 401, 409, 503, timeout, and successful empty response. None should silently become a successful purchase or fabricated account history. See [CheckoutModal](C:/Users/nithi/Desktop/ecommerce-platform/frontend/src/components/CheckoutModal.jsx:49), [PaymentModal](C:/Users/nithi/Desktop/ecommerce-platform/frontend/src/components/PaymentModal.jsx:25), and [App](C:/Users/nithi/Desktop/ecommerce-platform/frontend/src/App.jsx:59).

### P0: partial inventory reservation can commit on failure

The transactional reservation method updates stock item by item. If a later item cannot be reserved, it returns an out-of-stock response normally. Earlier updates can therefore commit even though no reservation record is saved.

**Change:** roll back the entire local transaction when any item fails; translate the domain failure into an HTTP response outside that transaction. Normalize duplicate product lines and use a consistent locking/update order.

**Acceptance:** reserve available item A followed by unavailable item B; verify both stock rows and reservation records remain unchanged. See [InventoryServiceImpl](C:/Users/nithi/Desktop/ecommerce-platform/inventory-service/src/main/java/com/nithingodugu/ecommerce/inventoryservice/service/impl/InventoryServiceImpl.java:44).

### P0: payment webhook accepts client-asserted success

The public webhook accepts a payment ID, success flag, and reference without provider signature verification. The browser directly sends these values. The handler also lacks terminal-state guards, so duplicate or late callbacks can overwrite payment states and create additional outbox events. Refund processing currently changes local status under a `DO REFUND` comment; it does not call a payment provider.

**Change:** integrate one provider in test mode, verify signatures against the raw body, record provider event IDs transactionally, and enforce allowed state transitions. Keep any manual simulator confined to an explicit local demo profile. Verify amount/currency/order mapping where applicable and model provider refund completion.

Stripe documents signature verification, duplicate events, and ordering considerations in its [webhook guide](https://docs.stripe.com/webhooks). These are useful acceptance requirements even if another provider is chosen.

**Acceptance:** invalid signatures cannot alter state; repeated events cause one logical transition; late authorization cannot revive a refunded payment. See [WebhookController](C:/Users/nithi/Desktop/ecommerce-platform/payment-service/src/main/java/com/nithingodugu/ecommerce/paymentservice/controller/WebhookController.java:20) and [PaymentServiceImpl](C:/Users/nithi/Desktop/ecommerce-platform/payment-service/src/main/java/com/nithingodugu/ecommerce/paymentservice/service/impl/PaymentServiceImpl.java:97).

### P0: order/payment state transitions allow contradictory outcomes

Payment success only rejects an already-confirmed order, so it can confirm a cancelled or failed order. Payment failure only rejects an already-failed order, so it can fail a confirmed order. Internal payment validation checks ownership/existence but does not return a payable business state. Repeated payment initiation attempts insert a new row despite a unique order ID, rather than returning an existing session through an idempotent contract.

**Change:** write an explicit transition table; guard transitions atomically using optimistic locking or conditional updates. Define cancellation versus authorization races, including refund compensation for a payment arriving after cancellation. Treat duplicates as successful no-ops where appropriate.

**Acceptance:** concurrent cancellation and authorization converge to a documented valid outcome with one stock disposition and, when needed, one refund. See [order transitions](C:/Users/nithi/Desktop/ecommerce-platform/order-service/src/main/java/com/nithingodugu/ecommerce/orderservice/service/impl/OrderServiceImpl.java:361).

### P0: stock release can race or subtract below zero

Release reads a reservation status and later increments stock without a reservation lock/version or atomic status claim. Two concurrent cancellation events can both observe `RESERVED`. The release SQL lacks a sufficient-reserved-quantity predicate. The service logs failed releases or missing inventory and still marks the reservation released.

**Change:** claim the reservation transition atomically, enforce stock invariants in SQL/database constraints, and roll back failed release work. **Acceptance:** concurrent duplicate cancellation increases available stock exactly once; inconsistent inventory cannot be silently marked successfully released. See [InventoryRepository](C:/Users/nithi/Desktop/ecommerce-platform/inventory-service/src/main/java/com/nithingodugu/ecommerce/inventoryservice/repository/InventoryRepository.java:15).

### P0: finish authorization boundaries

Downstream services trust `X-USER-ID` and `X-USER-ROLE`; their HTTP rules broadly permit requests and rely on method annotations for selected endpoints. Compose does not publish the business-service ports, which reduces direct exposure locally, but a Docker network alone does not authenticate callers. Public gateway paths are forwarded before identity-header sanitation. Payment lookup takes only `paymentId`, with no owner check, and its controller method is private, making reliance on method-security proxies especially inappropriate.

**Change:** strip external identity headers at the edge on every request, use explicit HTTP authorization rules, authenticate internal callers, and preferably validate JWTs in services using an appropriate resource-server setup. Enforce payment ownership using the authenticated principal; make controller handlers public. Restrict credentialed CORS to known origins and add login/checkout rate limits.

**Acceptance:** user A cannot read user B's payment; forged identity headers cannot grant privileges; internal APIs reject unauthorized callers. Object ownership is a central concern in [OWASP API1](https://api-security.owasp.org/editions/2023/en/0xa1-broken-object-level-authorization/).

### P1: recover outbox work after failure and restart

The payment scheduler sets an event to `PROCESSING`, but `markFailed` does not reset it to `PENDING` below the retry limit. The polling query selects only pending rows, so the first publish failure can strand the event. Product/order schedulers do reset pending status, but all three lack an evident lease/recovery path for a process dying after claiming a row. Selection and claiming also need coordination before running multiple replicas.

**Change:** use transactional claims with locking or compare-and-set, a lease timestamp, reclaiming of expired work, bounded exponential backoff, and an operator replay path. Put transaction helper methods in a separate proxied bean or use `TransactionTemplate`; same-instance calls to annotated helpers do not establish the intended transaction boundary under ordinary Spring proxying.

**Acceptance:** stop the worker immediately after claiming; restart it; verify eventual publication. Run two workers and inject duplicate delivery. The [AWS outbox guidance](https://docs.aws.amazon.com/prescriptive-guidance/latest/cloud-design-patterns/transactional-outbox.html) explicitly calls for idempotent consumers because duplicates remain possible. See [payment scheduler](C:/Users/nithi/Desktop/ecommerce-platform/payment-service/src/main/java/com/nithingodugu/ecommerce/paymentservice/scheduler/OutboxEventScheduler.java:106).

### P1: complete the reservation lifecycle and checkout compensation

Inventory reserves before the order is saved. If the order write fails or its response is lost, reserved stock needs recovery. Reservations have `expiresAt`, but no inventory expiry worker was found. There is no inventory consumer that finalizes reservations on `order.confirmed`; the status enum has no consumed/committed state. Payment expiry handles existing pending payment rows, leaving orders where payment was never initiated outside that mechanism.

**Change:** define a small, durable checkout saga: create/persist intent, reserve with an idempotent key, pay, finalize, compensate or expire. A relational state machine is sufficient; a workflow platform is optional. Add order expiry, orphan reconciliation, and a distinction between reserved and sold stock.

**Acceptance:** a timeout after reservation never permanently leaks stock; abandoned orders expire; confirmed orders cannot later be released by an expiry worker.

### P1: circuit-breaker annotations do not protect self-invoked helpers

Order creation directly calls annotated pricing/reservation methods on the same service instance; cart operations do the same for pricing and order creation. Under standard Spring AOP proxying, those calls bypass advice. Gateway breakers do not replace dependency-specific timeouts or recover a stock reservation whose outcome is uncertain.

**Change:** move dependency calls to separate components, configure explicit connect/read timeouts, and test breaker behavior. Retry only operations with established idempotency. Spring explains the self-invocation limitation in its [proxy documentation](https://docs.spring.io/spring-framework/reference/core/aop/proxying.html).

### P1: make Kafka failure handling explicit

Listeners catch deserialization and unexpected errors and return without consistently propagating failures to a configured recovery strategy. Some acknowledge missing entities. With manual immediate acknowledgment, simply omitting an acknowledgment is not a complete retry policy; later offset commits and database commit timing also need consideration. Outbox event IDs exist in tables but are not carried as a consistent event envelope for durable consumer deduplication.

**Change:** use an envelope containing event ID, aggregate ID/version, event type, schema version, and timestamp; commit a processed-event marker with the business update. Configure retries, dead-letter topics, and replay. Acknowledge only after durable processing, and define missing-entity handling deliberately. Follow the version-appropriate [Spring Kafka error-handling documentation](https://docs.spring.io/spring-kafka/reference/kafka/annotation-error-handling.html).

### P1: complete deployment and catalog consistency

- Gateway routes `/cart`, but Compose has no cart service, the cart module has no Dockerfile, and `db-init/init.sql` creates no cart database. The frontend also runs separately. Add both to the documented startup path.
- Product deletion hard-deletes the row without writing the advertised `product.deleted` event. Inventory has a consumer for that event, so state can diverge. Use soft deletion with an outbox event in the same transaction and define behavior for existing reservations.
- Main product listing uses `findAll`, whereas search filters active products; align public catalog visibility rules.
- The README mixes gateway port 8080 with frontend instructions targeting 8000 and describes event flows that differ from the implementation. Rewrite it from verified behavior.

## 5. Highest-value additions

### A. A business-focused automated test suite and CI

Create fast unit tests for transition rules and calculations, PostgreSQL/Kafka/Redis integration tests with Testcontainers, and a small browser suite for real checkout. Testcontainers provides an official [Kafka listener testing example](https://testcontainers.com/guides/testing-spring-boot-kafka-listener-using-testcontainers/).

The first acceptance scenarios should be:

1. A multi-item reservation fails without changing any stock.
2. Many buyers compete for the last few units; successful purchases never exceed stock.
3. Duplicate and concurrent cancellation releases inventory once.
4. A payment callback is duplicated, delayed, or delivered after cancellation.
5. Kafka is unavailable during publication and later recovers.
6. An outbox worker dies after claim or after send but before marking success.
7. A checkout response is lost; retry returns the original order under the same idempotency key.
8. User A cannot read/cancel user B's order or read their payment.
9. Refresh, logout, and expired access tokens work through the browser.
10. Product creation/deactivation reaches inventory and invalidates caches.

Run compilation, meaningful tests, frontend lint/build, dependency review, and an integration job in CI. Report business-invariant coverage as well as line coverage; a high percentage alone does not prove safe checkout. Dockerfile test skipping is acceptable if a required CI job already verifies the same revision.

### B. One real payment provider in test mode

Support test checkout, verified callbacks, failure, retry, and refund. Keep a provider interface if it aids testing, but implement only one provider well. This is more persuasive than displaying a success button that writes an internal payment status.

### C. Reproducible deployment

Provide a minimal Compose profile and an optional observability profile. Add health/readiness checks and documented seed data. Pin mutable image tags such as Kafka `latest` and Redis's unversioned image. Use non-root application containers and small build contexts. Establish one root build or a script that builds shared contracts before dependents.

Deploy a controlled demo with HTTPS, a public gateway, private dependencies, test accounts, and documented reset instructions. Choose hosting only after measuring memory/CPU needs; this review does not assume the entire stack fits a free tier. Record actual resource use and cost. Terraform is useful if the deployment needs repeatability; Kubernetes should follow an actual orchestration requirement or target role.

### D. Measured performance and recovery evidence

Create a reproducible k6 workload covering catalog traffic, search, checkout, and a hot product. Record machine/container limits, dataset size, duration, concurrency/arrival rate, cache state, throughput, error rate, p50/p95/p99 latency, and stock correctness.

Compare cached versus uncached catalog access under the same conditions. Separately measure order-confirmation lag and time to drain an outbox after Kafka recovery. Set thresholds after collecting a baseline; [k6 thresholds](https://grafana.com/docs/k6/latest/using-k6/thresholds/) can make these checks fail automatically. Do not invent traffic figures or translate a local benchmark into a claim about real users.

### E. Complete the domain model and API contracts

- Use `BigDecimal`/fixed decimal storage or integer minor units consistently, with currency and rounding rules. Catalog and order-line prices currently use `Double`, although totals use `BigDecimal`.
- Add Flyway or Liquibase migrations and database checks for nonnegative stock, positive quantities, and monetary values. Use schema validation in deployed profiles. Spring documents supported [database initialization mechanisms](https://docs.spring.io/spring-boot/how-to/data-initialization.html).
- Add missing DTO constraints and controller validation for cart, inventory, catalog, and internal requests. `@Valid` on a constraint-free DTO is insufficient. Apply bounds to list sizes and pagination too.
- Finish browser session handling: cross-origin fetches currently omit `credentials: 'include'`, and no refresh endpoint flow is implemented in the API client. Prefer a same-origin proxy or deliberately configured credentialed requests; configure cookie settings for the deployment. Keep access tokens out of persistent browser storage where feasible. Recheck user status during refresh and revoke appropriate sessions after password changes.
- Make cart state authoritative and user-scoped. The current browser cart is local and best-effort synced, without loading/merging the server cart on sign-in or isolating local items by account.
- Persist an order's delivery-address snapshot; the checkout form collects an address but sends only items.
- Generate OpenAPI contracts and browser client types. Fix known payload mismatches: inventory update sends `quantity`, while the backend expects `availableQuantity`; password change sends `currentPassword`, while the backend expects `oldPassword`.
- Standardize error bodies/statuses: validation currently maps to 404 in the order exception handler; out-of-stock generally needs a documented business-conflict response. Avoid leaking raw exception messages.
- Review dependency compatibility together. The gateway uses Boot 3.2.5 while business modules use 4.0.2/4.0.3. Independent services may run different versions, but the choice should be intentional. Product service declares springdoc 2.3.0 with Boot 4; [springdoc's compatibility guidance](https://springdoc.org/) maps Boot 4 to springdoc 3.x. Duplicate Maven declarations also need cleanup.

### F. Observability that explains business outcomes

Retain the existing tracing/logging investment. Add a compact dashboard for order success/failure, confirmation delay, inventory reservation expiry, outbox backlog/oldest age, Kafka consumer lag, and payment/refund outcomes. Supply one saved trace and an incident walkthrough. Keep labels low-cardinality; order IDs belong in logs/traces rather than metric labels.

Tracing is already present, so merely adding another monitoring tool is lower value than proving an operator can locate and recover a stuck order.

## 6. Frontend improvements after transaction correctness

The UI is suitable as a starting demonstration surface. Prioritize truthful state and completed flows, then improve polish:

- Add product images to the catalog model and replace fabricated default ratings/review counts and discounts with real data or remove those indicators.
- Move category filtering into the backend query before pagination; current filtering applies only to the downloaded page.
- Add order/payment status progress with retry and cancellation actions based on valid backend transitions.
- Add keyboard navigation, dialog focus trapping/restoration, accessible icon-button names, associated form labels, and an automated accessibility check.
- Handle empty, offline, unauthorized, loading, conflict, and retry states distinctly.
- Consider TypeScript and generated API types to prevent payload drift. A framework rewrite is unnecessary.
- Add image loading/error handling, request cancellation for stale searches, and a responsive browser smoke test.

Avoid exposing service ports and Kafka implementation details throughout shopper screens; put architecture explanations in a separate developer/demo view.

## 7. Suggested implementation sequence

These are planning estimates for one developer already familiar with the code. They are not delivery promises; adjust after fixing the initial defects.

| Stage | Focus | Concrete deliverable | Approximate effort |
| --- | --- | --- | --- |
| 1 | Demo blockers | Correct payment call/fallback, honest UI errors, cart deployment, contract fixes | 2–4 focused days |
| 2 | Commerce invariants | Atomic reservation/release, valid states, idempotent checkout/payment, expiry/compensation | 5–8 days |
| 3 | Event recovery | Outbox claim/reclaim, durable deduplication, retry/DLT/replay, crash tests | 4–7 days |
| 4 | Security and data | Owner checks, internal auth, browser refresh, validation, money types, migrations | 4–7 days |
| 5 | Proof and presentation | CI, payment sandbox, deployment, benchmark, architecture notes, demo video | 5–8 days |

Write regression tests alongside stages 1–4, rather than postponing testing to stage 5. Some work overlaps. For a short deadline, complete stages 1–2 and a small CI/deployment/documentation package before adding features.

If only five improvements fit, choose: **honest working checkout; tested inventory concurrency; recoverable outbox and idempotent events; CI with failure tests; a reproducible demo with measured results.**

## 8. How to package it for a resume

The README should let a reviewer understand the project in roughly two minutes and reproduce the core scenario without guessing. Include:

1. A concise problem statement and the main correctness guarantees.
2. A screenshot, short demo video, and live demo link if available.
3. An accurate component diagram and checkout/failure sequence diagrams.
4. Verified startup commands, prerequisite versions, `.env.example`, seed/reset procedure, and demo accounts.
5. CI status and links to behavioral tests and benchmark methodology/results.
6. Three short design decisions: service boundaries versus a modular monolith; synchronous reservation versus event-driven reservation; outbox duplicates/recovery versus the limits of exactly-once claims.
7. Known limitations, payment test-mode details, and deployment resource use.

The current README repeats the architecture heading, omits cart from key lists, contains outdated routes/ports and event descriptions, and claims deletion/refund behavior more broadly than implemented. Correctness of documentation is part of the engineering signal. Expand `.gitignore` beyond `.env`, and normally keep generated `frontend/dist` out of source control unless its inclusion serves a documented deployment purpose.

**A defensible description today:**

> Built a Java/Spring Boot e-commerce platform with six business services, a React storefront, PostgreSQL, Redis caching, and Kafka-based payment/order workflows; implemented transactional outbox records and distributed trace propagation.

**Stronger bullets after implementing and verifying the recommended work:**

> Engineered idempotent checkout and inventory reservation workflows; verified [N] concurrent buyers against [S] units with zero overselling in a reproducible PostgreSQL integration test.

> Implemented recoverable transactional outbox publishing and durable consumer deduplication; demonstrated recovery from [failure scenario] within [measured time] without duplicate business effects.

> Deployed a containerized commerce demo with CI integration tests and tracing; measured [p95 latency] at [workload] on [specified resources].

Bracketed values are placeholders, not measured results. Do not claim production traffic, high availability, real payment processing, completed refunds, or exactly-once end-to-end execution until there is evidence for the specific claim.

For backend roles, emphasize correctness, database concurrency, recovery, testing, and operational evidence. For full-stack roles, additionally complete cart/session behavior, address persistence, accessibility, and typed API integration.

## 9. Research and hiring relevance

The sources checked support prioritizing depth of implementation and delivery. An [Amazon India SDE II posting](https://amazon.jobs/en/jobs/10555781/software-development-engineer-ii) describes end-to-end ownership, reliability, cost efficiency, testing, documentation, delivery, and maintenance. A [Wipro Bengaluru Java/Kafka/AWS/GCP posting](https://careers.wipro.com/job/Bengaluru-JAVA%20Kafka%20-AWS-GCP-IND-560035/200204-en_US/) likewise includes integration, testing, implementation stability, and documentation. These are illustrative employer examples, not a statistical survey or a statement of entry-level requirements; the Amazon role is an experienced position.

My inference for this project is that a smaller set of verified guarantees will provide better interview evidence than a longer list of technologies. The official engineering references linked beside the findings supply practical implementation/acceptance guidance. Job availability and library guidance may change after the review date.

## 10. Defer these additions

Recommendation engines, AI chatbots, GraphQL, Elasticsearch product search, Kubernetes/service meshes, additional microservices, and extra payment providers are optional later work. Add one only when it serves a specific target role or a demonstrated product/operational need.

The project already has enough architecture to support a strong resume entry. The remaining work is to make the core guarantees true, prove them automatically, and make the evidence easy to inspect.

