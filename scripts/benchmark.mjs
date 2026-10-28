import { writeFile, mkdir } from 'node:fs/promises';
import os from 'node:os';

const url = process.env.BENCHMARK_URL || 'http://localhost:8080/products?page=0&size=20';
const requests = Number(process.env.REQUESTS || 200);
const concurrency = Number(process.env.CONCURRENCY || 10);
if (!Number.isInteger(requests) || requests < 1 || requests > 100000 || !Number.isInteger(concurrency) || concurrency < 1 || concurrency > 1000) throw new Error('Invalid workload');
const latencies = [];
let next = 0, errors = 0;
const started = performance.now();
await Promise.all(Array.from({ length: concurrency }, async () => {
  while (next++ < requests) {
    const start = performance.now();
    try {
      const response = await fetch(url, {
        headers: process.env.INTERNAL_SERVICE_KEY ? { 'X-Internal-Key': process.env.INTERNAL_SERVICE_KEY } : {},
        signal: AbortSignal.timeout(10000),
      });
      await response.arrayBuffer();
      if (!response.ok) errors++;
    } catch { errors++; }
    latencies.push(performance.now() - start);
  }
}));
const elapsedMs = performance.now() - started;
latencies.sort((a, b) => a - b);
const percentile = p => Number(latencies[Math.min(latencies.length - 1, Math.ceil(latencies.length * p) - 1)].toFixed(2));
const report = {
  time: new Date().toISOString(), url, requests, concurrency, elapsedMs: Math.round(elapsedMs),
  requestsPerSecond: Number((requests / (elapsedMs / 1000)).toFixed(2)), errors, errorRate: errors / requests,
  latencyMs: { p50: percentile(.5), p95: percentile(.95), p99: percentile(.99) },
  machine: { platform: os.platform(), cpu: os.cpus()[0].model, logicalCpus: os.cpus().length, memoryGiB: Number((os.totalmem() / 2 ** 30).toFixed(1)), node: process.version },
  notes: 'Closed-loop synthetic GET workload, including warm-up and network overhead. Does not represent production traffic.',
};
await mkdir('docs/benchmarks', { recursive: true });
await writeFile(process.env.BENCHMARK_OUTPUT || 'docs/benchmarks/catalog.json', JSON.stringify(report, null, 2) + '\n');
console.log(JSON.stringify(report, null, 2));
if (errors) process.exitCode = 1;
