# Catalog baseline

`catalog.json` was measured on 28 October 2026 against the actual product service and PostgreSQL, running directly on this Windows machine.

- Dataset: 1,000 synthetic active products, page size 20.
- Workload: 300 GET requests, concurrency 10, closed loop, including initial warm-up.
- Direct URL: loopback port 18081; gateway and network containers were bypassed.
- Product runtime: Java 21. PostgreSQL 18.1. In-process Spring cache (`spring.cache.type=simple`), not Redis. Scheduling, tracing and Eureka were disabled for this isolated measurement.
- No CPU/memory container limits. Other integration tests were running concurrently on the same computer.
- Result: zero HTTP errors; p50 17.22 ms, p95 58.66 ms, p99 1166.86 ms; about 163 requests/second over this short run.

This is a reproducible smoke baseline, not a sustained capacity test, a Redis comparison, or an end-to-end checkout measurement. The high tail includes warm-up. Use a longer isolated run and publish resource limits before making performance claims.

Command: set `BENCHMARK_URL` to the direct URL, `REQUESTS=300`, `CONCURRENCY=10`, and supply the local service credential through `INTERNAL_SERVICE_KEY`; run `node scripts/benchmark.mjs`. The measurement was taken from the implementation working tree before the backend commit; no prior revision comparison is claimed.
