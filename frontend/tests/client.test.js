import { test, beforeEach } from 'node:test';
import assert from 'node:assert/strict';

const store = new Map();
globalThis.localStorage = {
  getItem: (k) => store.get(k) || null,
  setItem: (k, v) => store.set(k, v),
  removeItem: (k) => store.delete(k),
};
globalThis.window = new EventTarget();

const { api, request, setToken, setStoredUser, refreshSession } = await import('../src/api/client.js');

beforeEach(() => {
  store.clear();
  setToken(null);
});

const jsonResponse = (body, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { 'content-type': 'application/json' },
  });

test('failed checkout stays a failure and is not retried', async () => {
  let calls = 0;
  globalThis.fetch = async () => {
    calls += 1;
    return jsonResponse({ message: 'Out of stock' }, 409);
  };

  await assert.rejects(request('/orders', { method: 'POST', body: '{}' }), /Out of stock/);
  assert.equal(calls, 1);
});

test('empty catalog stays empty', async () => {
  globalThis.fetch = async () => jsonResponse({ content: [], totalPages: 0 });
  const data = await request('/products');
  assert.deepEqual(data.content, []);
});

test('concurrent session refresh sends one request and keeps token out of localStorage', async () => {
  let calls = 0;
  globalThis.fetch = async () => {
    calls += 1;
    await new Promise((resolve) => setTimeout(resolve, 10));
    return jsonResponse({ accessToken: 'new-token', userId: 'u', role: 'USER' });
  };

  await Promise.all([refreshSession(), refreshSession()]);
  assert.equal(calls, 1);
  assert.equal(localStorage.getItem('ecom_token'), null);
  assert.ok(!localStorage.getItem('ecom_user').includes('new-token'));
});

test('401 refresh retries with the new token once', async () => {
  let requests = 0;
  globalThis.fetch = async (url, options) => {
    if (url === '/auth/refresh') {
      return jsonResponse({ accessToken: 'renewed', userId: 'u', role: 'USER' });
    }
    requests += 1;
    return requests === 1
      ? jsonResponse({}, 401)
      : jsonResponse({ token: options.headers.Authorization });
  };

  const result = await request('/orders');
  assert.equal(result.token, 'Bearer renewed');
  assert.equal(requests, 2);
});

test('public user storage excludes credentials', () => {
  setStoredUser({
    userId: 'u',
    email: 'a@b.com',
    role: 'USER',
    accessToken: 'secret',
    refreshToken: 'secret',
  });
  assert.ok(!localStorage.getItem('ecom_user').includes('secret'));
});

test('GET requests omit Content-Type header and handle empty 200 responses safely', async () => {
  let seenHeaders = null;
  globalThis.fetch = async (_url, options) => {
    seenHeaders = options.headers;
    return new Response('', {
      status: 200,
      headers: { 'content-type': 'application/json' },
    });
  };

  const result = await request('/products');
  assert.equal(result, null);
  assert.equal(seenHeaders['Content-Type'], undefined);
});

test('changePassword sends oldPassword and newPassword payload', async () => {
  let sentBody = null;
  setToken('tok-1');
  globalThis.fetch = async (_url, options) => {
    sentBody = JSON.parse(options.body);
    return new Response(null, { status: 204 });
  };

  await api.auth.changePassword('oldSecret123', 'newSecret456');
  assert.deepEqual(sentBody, {
    oldPassword: 'oldSecret123',
    newPassword: 'newSecret456',
  });
});
