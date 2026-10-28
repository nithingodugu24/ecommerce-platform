# Checkout and recovery

```mermaid
sequenceDiagram
  participant UI as Storefront
  participant O as Orders
  participant I as Inventory
  participant P as Payments
  participant S as Stripe test mode
  participant K as Kafka
  UI->>O: Items, address, idempotency key
  O->>O: Commit CREATED intent and price snapshot
  O->>I: Reserve using stable order ID
  I-->>O: Atomic reservation or conflict
  O->>O: Commit PENDING
  O-->>UI: Persisted order
  UI->>P: Start payment for owned order
  P->>S: Create checkout with provider idempotency key
  S-->>P: Checkout URL
  S->>P: Signed callback
  P->>P: Inbox marker, payment state and outbox transaction
  P->>K: payment.authorized
  K->>O: Deduplicated payment event
  O->>O: CONFIRMED and confirmation outbox transaction
  O->>K: order.confirmed
  K->>I: Finalize reserved stock
```

## Decisions and limits

- Separate services demonstrate ownership and distributed failure handling. A modular monolith would be simpler to operate at this scale; this split is educational rather than evidence of a scaling requirement.
- Pricing and reservation use bounded synchronous calls. Durable order intent precedes reservation. Retries use the same order ID, and expiry compensates unfinished intents.
- PostgreSQL transaction-scoped advisory locks serialize aggregate operations, including the first insert. Guarded stock SQL and deterministic product ordering protect inventory.
- Publishers hold a PostgreSQL row lock during a bounded Kafka send. A process crash releases the claim. A successful send followed by a lost database commit can deliver a duplicate; stable event IDs and transactional inboxes protect business effects.
- Consumer database transactions commit before listener return and record-offset acknowledgment. Poison messages retry and move to dead-letter topics for operator review.
- Cancellation and confirmation serialize by order. A late payment on a closed order triggers refund compensation. Inventory treats release as terminal and ignores delayed confirmation.
- Expiry runs from durable order intent rather than an independent inventory clock. This avoids releasing sold stock because confirmation is delayed. An order-service outage can therefore delay stock release.
- Private service requests use a shared credential. The gateway strips untrusted identity headers; services authenticate the caller and enforce resource ownership. This local deployment has a wider credential blast radius than mTLS or independently scoped service credentials.
- Money is decimal INR with two fractional digits. Tax calculation, multi-currency settlement and production payment availability are outside this implementation.
