# Architecture and Design

## Checkout and Settlement Flow

```mermaid
sequenceDiagram
  participant UI as Storefront
  participant GW as API Gateway
  participant O as Order Service
  participant P as Product Service
  participant I as Inventory Service
  participant PAY as Payment Service
  participant S as Stripe (Test Mode)
  participant K as Kafka

  UI->>GW: POST /orders (items, address, idempotencyKey)
  GW->>O: Forward with verified X-USER-ID / X-USER-ROLE
  O->>P: Batch authoritative pricing (outside DB tx)
  P-->>O: Verified unit prices & product names
  O->>O: Tx1: Commit CREATED order intent & price snapshot
  O->>I: Reserve stock with stable orderId (outside DB tx)
  I-->>O: Atomic reservation or 409 conflict
  O->>O: Tx2: Transition CREATED -> PENDING
  O-->>UI: Persisted order

  UI->>PAY: POST /payments (orderId, idempotencyKey)
  PAY->>O: Verify ownership, amount & PENDING state
  PAY->>S: Create Checkout Session (with idempotency key & expiry)
  S-->>PAY: Hosted checkout URL
  S->>PAY: POST /payments/webhook (raw body + Stripe-Signature)
  PAY->>PAY: Verify HMAC, record inbox marker, update payment & outbox
  PAY->>K: payment.authorized
  K->>O: Deduplicated event -> CONFIRMED + outbox
  O->>K: order.confirmed
  K->>I: Finalize reserved stock
```

## Cancellation and Compensation Flow

```mermaid
sequenceDiagram
  participant UI as Storefront
  participant O as Order Service
  participant K as Kafka
  participant I as Inventory Service
  participant PAY as Payment Service
  participant S as Stripe (Test Mode)

  UI->>O: POST /orders/{id}/cancel
  O->>O: Advisory lock -> CANCELLED + outbox
  O->>K: order.cancelled
  K->>I: Release reserved stock (terminal)
  K->>PAY: Mark unpaid payment tombstoned or schedule REFUND_PENDING
  PAY->>S: Submit idempotent refund request
  S-->>PAY: Refund confirmed or webhook delivered
  PAY->>PAY: Transition payment -> REFUNDED
```

## Key Engineering Decisions

### 1. Three-Phase Checkout Saga (No Network I/O Under DB Locks)
- `order-service` fetches authoritative pricing from `product-service`, commits durable `CREATED` intent in a short transaction, calls `inventory-service` to reserve stock outside any database transaction or advisory lock, and transitions the order to `PENDING` in a second short transaction.
- `cart-service` and `payment-service` follow the same discipline: Feign calls and Stripe HTTPS requests never hold open PostgreSQL transactions or advisory locks.
- Client retries with the same `idempotencyKey` reuse the existing order ID and reservation state. Unfinished `CREATED` or unpaid `PENDING` intents are cleaned up by `OrderExpiryScheduler`.

### 2. Two-Phase Leased Transactional Outbox
- Business mutations and outgoing `outbox_events` rows commit in the same PostgreSQL transaction across `product-service`, `order-service`, and `payment-service`.
- `OutboxWorker` uses a two-phase lease loop:
  1. **Claim transaction**: selects due `PENDING` rows (or expired `PROCESSING` leases) using `FOR UPDATE SKIP LOCKED`, marks them `PROCESSING` with a 60-second `next_attempt_at` lease, and commits immediately.
  2. **Broker publish**: sends to Kafka with `acks=all`, `enable.idempotence=true`, and bounded `max.block.ms` outside any database lock, propagating trace context and a stable `eventId` header.
  3. **Finalize transaction**: marks the row `PROCESSED`, schedules exponential backoff retry on transient errors, or marks `FAILED` once retries are exhausted.
- If a worker crashes mid-publish, another instance automatically reclaims the row once its lease expires. Delivery is at-least-once; consumers rely on stable event IDs to guarantee idempotent business effects.

### 3. Transactional Inbox and Dead-Letter Topics
- Kafka consumers (`inventory-service`, `order-service`, `payment-service`) run with `auto.offset.reset=earliest` and persist a unique `event_id` marker inside `processed_events` in the same database transaction as the state transition.
- Transient failures retry with backoff before routing to `<topic>.DLT`. Poison-pill errors (`IllegalArgumentException`, `MessageConversionException`, `DeserializationException`) skip retries and route directly to `.DLT` for operator review.

### 4. Inventory Concurrency and Consistency
- `inventory-service` serializes per-order reservation operations with transaction-scoped PostgreSQL advisory locks, sorts product IDs deterministically to avoid cross-product deadlocks, and enforces stock availability via guarded SQL updates (`available_quantity >= :qty`).
- `ReservationExpiryScheduler` provides a backstop for stale reservations if `order-service` is unavailable during an expiry window. Released reservations are terminal and ignore delayed confirmation events.

### 5. Security and Trust Boundaries
- `api-gateway` validates HS256 JWTs with a cached `SecretKey`, strips any client-supplied `X-USER-ID` / `X-USER-ROLE` / `X-Internal-Key` headers, enforces role-based route boundaries (`401` for unauthenticated, `403` for non-admin access to `/admin/**`), applies rate limits, and attaches `X-Internal-Key` plus `X-Request-ID`.
- Downstream services verify `X-Internal-Key` using constant-time comparison (`MessageDigest.isEqual`) and enforce resource ownership.
- `auth-service` normalizes emails to lowercase, serializes refresh-token rotation under a `PESSIMISTIC_WRITE` row lock, validates the `Origin` header on cookie-authenticated endpoints, and revokes active refresh sessions on logout, password change, or admin account deactivation.

### 6. Caching and Resilience
- `product-service` caches public product reads in Redis and registers a `CacheErrorHandler` so Redis outages degrade gracefully to PostgreSQL without failing shopper requests.
- Product mutations evict cache entries (`@CacheEvict`) rather than blindly repopulating them, preventing deactivated products from lingering in cache.
- Inter-service Feign clients use Resilience4j circuit breakers configured so business `4xx` responses pass through cleanly while `5xx` and transport failures open the circuit.

### 7. Payments and Currency Model
- `payment-service` verifies Stripe webhook signatures against the exact raw request `byte[]` payload, tolerating multiple `v1` signatures during signing-key rotation and rejecting live-mode keys or events.
- Provider calls distinguish permanent client rejections (`4xx`, escalated immediately) from transient upstream failures (`5xx`/timeouts, retried safely).
- `REFUND_FAILED` is treated as terminal for replayed webhooks so duplicate failure callbacks cannot overwrite operator state.
- Monetary values are represented in decimal INR (`NUMERIC(12, 2)`). Tax calculation, multi-currency FX, and live payment processing are outside the current scope.
