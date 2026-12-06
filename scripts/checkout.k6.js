import http from 'k6/http';
import { check, sleep } from 'k6';
export const options = { vus: 2, duration: '20s', thresholds: { http_req_failed: ['rate<0.01'] } };
export default function () {
  const base = __ENV.BASE_URL || 'http://localhost:8080';
  const headers = { Authorization: `Bearer ${__ENV.ACCESS_TOKEN}`, 'Content-Type': 'application/json' };
  const body = JSON.stringify({ items: [{ productId: __ENV.PRODUCT_ID, quantity: 1 }], idempotencyKey: `load-${__VU}-${__ITER}-${Date.now()}` });
  const first = http.post(`${base}/orders`, body, { headers });
  check(first, { 'order created': r => r.status === 200 });
  if (first.status === 200) {
    const retry = http.post(`${base}/orders`, body, { headers });
    check(retry, { 'retry returns original order': r => r.status === 200 && r.json('orderId') === first.json('orderId') });
    http.post(`${base}/orders/cancel/${first.json('orderId')}`, null, { headers });
  }
  sleep(2);
}
