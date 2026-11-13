import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createConnectTokenHandler } from '../lib/connect-token-handler';
import { createClientProvider, MissingPluggyConfiguration } from '../lib/pluggy';
import { createTokenLimiter } from '../lib/rate-limit';
import { POST } from '../app/api/connect-token/route';

function request(body: unknown = {}, headers: Record<string, string> = {}) {
  return new Request('http://localhost/api/connect-token', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...headers },
    body: typeof body === 'string' ? body : JSON.stringify(body),
  });
}

function fixture(overrides: Partial<Parameters<typeof createConnectTokenHandler>[0]> = {}) {
  const calls: unknown[][] = [];
  const handle = createConnectTokenHandler({
    authenticate: async () => ({ id: 'user-a' }),
    limit: () => 0,
    client: () => ({ createConnectToken: async (...args) => {
      calls.push(args);
      return { accessToken: 'test-connect-token' };
    } }),
    ...overrides,
  });
  return { handle, calls };
}

test('the actual route stays closed while login is unconfigured', async () => {
  const response = await POST(request({ clientUserId: 'untrusted' }));
  assert.equal(response.status, 401);
  assert.equal(response.headers.get('Cache-Control'), 'no-store');
});

test('anonymous requests never initialize or call the provider', async () => {
  let initialized = false;
  const { handle } = fixture({ authenticate: async () => null, client: () => {
    initialized = true;
    throw new Error('should not execute');
  } });
  assert.equal((await handle(request('{broken'))).status, 401);
  assert.equal(initialized, false);
});

test('uses the real SDK argument order and returns only the Connect Token', async () => {
  const { handle, calls } = fixture();
  const response = await handle(request());
  assert.equal(response.status, 200);
  assert.deepEqual(calls, [[undefined, { clientUserId: 'user-a', avoidDuplicates: true }]]);
  assert.deepEqual(await response.json(), { accessToken: 'test-connect-token' });
  assert.equal(response.headers.get('Cache-Control'), 'no-store');
  assert.equal(response.headers.get('Pragma'), 'no-cache');
  assert.equal(response.headers.get('Access-Control-Allow-Origin'), null);
});

test('optional matching clientUserId does not override the verified session', async () => {
  const { handle, calls } = fixture();
  assert.equal((await handle(request({ clientUserId: 'user-a' }))).status, 200);
  assert.equal((calls[0][1] as { clientUserId: string }).clientUserId, 'user-a');
});

test('rejects attempts to issue a token for a different user', async () => {
  const { handle, calls } = fixture();
  assert.equal((await handle(request({ clientUserId: 'user-b' }))).status, 403);
  assert.equal(calls.length, 0);
});

test('rejects invalid JSON, types, update IDs and arbitrary provider options', async () => {
  const { handle, calls } = fixture();
  for (const body of ['{broken', 'null', '[]', { clientUserId: 4 }, { clientUserId: '' }, { clientUserId: 'x'.repeat(161) }, { itemId: 'other-item' }, { webhookUrl: 'https://example.invalid' }]) {
    assert.equal((await handle(request(body))).status, 400);
  }
  assert.equal(calls.length, 0);
});

test('limits streamed bodies even without a Content-Length header', async () => {
  const { handle, calls } = fixture();
  assert.equal((await handle(request('x'.repeat(4097)))).status, 413);
  assert.equal(calls.length, 0);
});

test('rejects unsupported media type', async () => {
  const { handle, calls } = fixture();
  assert.equal((await handle(request({}, { 'Content-Type': 'text/plain' }))).status, 415);
  assert.equal(calls.length, 0);
});

test('a body is optional when identity comes from the server', async () => {
  const { handle } = fixture();
  assert.equal((await handle(new Request('http://localhost/api/connect-token', { method: 'POST' }))).status, 200);
});

test('provider exceptions do not leak secrets, configuration or stack traces', async () => {
  const { handle } = fixture({ client: () => ({ createConnectToken: async () => {
    throw new Error('CLIENT_SECRET=example-sensitive-value; upstream stack');
  } }) });
  const response = await handle(request());
  assert.equal(response.status, 502);
  const body = await response.text();
  assert(!body.includes('example-sensitive-value'));
  assert(!body.includes('CLIENT_SECRET'));
  assert(!body.includes('stack'));
  assert.equal(response.headers.get('Cache-Control'), 'no-store');
});

test('missing server configuration fails without returning credential details', async () => {
  const { handle } = fixture({ client: () => { throw new MissingPluggyConfiguration(); } });
  const response = await handle(request());
  assert.equal(response.status, 503);
  assert(!JSON.stringify(await response.json()).includes('CLIENT_SECRET'));
});

test('an invalid provider token is rejected', async () => {
  const { handle } = fixture({ client: () => ({ createConnectToken: async () => ({ accessToken: '' }) }) });
  assert.equal((await handle(request())).status, 502);
});

test('authentication outage and invalid session fail before provider calls', async () => {
  const { handle, calls } = fixture({ authenticate: async () => { throw new Error('session backend'); } });
  assert.equal((await handle(request())).status, 503);
  assert.equal(calls.length, 0);
  const invalid = fixture({ authenticate: async () => ({ id: '  ' }) });
  assert.equal((await invalid.handle(request())).status, 401);
  assert.equal(invalid.calls.length, 0);
});

test('rate limiting returns Retry-After without requesting a token', async () => {
  const { handle, calls } = fixture({ limit: () => 42 });
  const response = await handle(request());
  assert.equal(response.status, 429);
  assert.equal(response.headers.get('Retry-After'), '42');
  assert.equal(calls.length, 0);
});

test('unavailable limiter fails closed', async () => {
  const { handle, calls } = fixture({ limit: () => { throw new Error('limiter unavailable'); } });
  assert.equal((await handle(request())).status, 503);
  assert.equal(calls.length, 0);
});

test('fixed-window limiter separates users and resets after expiration', () => {
  let time = 0;
  const limit = createTokenLimiter(2, 60_000, () => time);
  assert.equal(limit('a'), 0);
  assert.equal(limit('a'), 0);
  assert.equal(limit('a'), 60);
  assert.equal(limit('b'), 0);
  time = 60_000;
  assert.equal(limit('a'), 0);
});

test('client initialization reads only injected environment values and reuses the instance', () => {
  let reads = 0;
  let constructed = 0;
  const get = createClientProvider(() => {
    reads += 1;
    return { CLIENT_ID: 'unit-test-id', CLIENT_SECRET: 'unit-test-secret' };
  }, (credentials) => {
    constructed += 1;
    assert.deepEqual(credentials, { clientId: 'unit-test-id', clientSecret: 'unit-test-secret' });
    return {};
  });
  assert.equal(reads, 0);
  assert.equal(get(), get());
  assert.equal(reads, 1);
  assert.equal(constructed, 1);
});

test('blank configuration never constructs a provider and does not alter process.env', () => {
  let constructed = false;
  const get = createClientProvider(() => ({ CLIENT_ID: '', CLIENT_SECRET: '' }), () => {
    constructed = true;
    return {};
  });
  assert.throws(get, MissingPluggyConfiguration);
  assert.equal(constructed, false);
});
