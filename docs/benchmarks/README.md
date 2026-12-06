# Catalog Smoke Baseline

`catalog.json` records an isolated HTTP GET smoke baseline captured against `product-service` and PostgreSQL.

## Test Configuration

- **Dataset**: 1,000 synthetic active products, page size 20 (`GET /products?page=0&size=20`).
- **Workload**: 300 closed-loop GET requests at concurrency 10 (including initial warm-up).
- **Target**: Direct loopback URL (`http://127.0.0.1:18081`), bypassing the API gateway and container networking.
- **Runtime**: PostgreSQL 18.1, in-process Spring cache (`spring.cache.type=simple`) without Redis, Eureka, or tracing enabled, and no container CPU/memory caps.

## Observed Results

- **HTTP errors**: 0 (0.0%)
- **Throughput**: ~163.35 req/s
- **Latency**: p50 `17.22 ms`, p95 `58.66 ms`, p99 `1166.86 ms` (tail includes initial cold warm-up)

This serves only as a reproducible local smoke baseline — not a sustained capacity benchmark, Redis cache comparison, or full checkout measurement. Publish container resource limits, dataset size, and cache state alongside any new run.

## Reproducing

```bash
BENCHMARK_URL=http://127.0.0.1:8080/products \
REQUESTS=300 \
CONCURRENCY=10 \
BENCHMARK_OUTPUT=docs/benchmarks/catalog.json \
node scripts/benchmark.mjs
```

When targeting `product-service` directly instead of the API gateway, also pass `INTERNAL_SERVICE_KEY`.
