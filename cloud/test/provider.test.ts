import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createPluggyReader, ProviderError } from '../src/provider';

const CLIENT_ID = 'abcdefab-1234-4321-9876-0123456789ab';
const ITEM_ID = '12345678-abcd-4321-9876-0123456789ab';
const credentials = { clientId: CLIENT_ID, clientSecret: 'synthetic-private-client-secret' };
const json = (value: unknown, status = 200) => new Response(JSON.stringify(value), { status });

function rejectsCode(code: string, retryable: boolean) {
  return (error: unknown) => {
    assert(error instanceof ProviderError);
    assert.equal(error.code, code);
    assert.equal(error.retryable, retryable);
    for (const sensitive of [credentials.clientSecret, 'synthetic-private-response', 'synthetic-api-key']) {
      assert(!String(error).includes(sensitive));
      assert(!JSON.stringify(error).includes(sensitive));
      assert(!error.stack?.includes(sensitive));
    }
    return true;
  };
}

test('the reader sends credentials only to official auth and its key only to the official Item endpoint', async () => {
  const calls: { url: string; init: RequestInit }[] = [];
  const request: typeof fetch = async (input, init) => {
    calls.push({ url: String(input), init: init! });
    return String(input).endsWith('/auth') ? json({ apiKey: 'synthetic-api-key' })
      : json({ id: ITEM_ID, updatedAt: '2026-11-13T15:00:00Z', status: 'UPDATED' });
  };
  const reader = createPluggyReader(credentials, request);
  assert.deepEqual(await reader.fetchItem(ITEM_ID.toUpperCase()), {
    id: ITEM_ID, updatedAt: '2026-11-13T15:00:00Z', status: 'UPDATED',
  });
  assert.deepEqual(calls.map(({ url }) => url), ['https://api.pluggy.ai/auth', `https://api.pluggy.ai/items/${ITEM_ID}`]);
  assert.equal(calls[0].init.method, 'POST');
  assert.deepEqual(JSON.parse(String(calls[0].init.body)), credentials);
  assert.equal(new Headers(calls[0].init.headers).get('X-API-KEY'), null);
  assert.equal(calls[1].init.method, 'GET');
  assert.equal(calls[1].init.body, undefined);
  assert.equal(new Headers(calls[1].init.headers).get('X-API-KEY'), 'synthetic-api-key');
  for (const call of calls) {
    assert.equal(call.init.redirect, 'manual');
    assert(call.init.signal instanceof AbortSignal);
    assert.equal(new Headers(call.init.headers).get('Accept'), 'application/json');
  }
});

test('the key stays in its reader cache for 110 minutes and is refreshed at expiry', async () => {
  let time = 1_000;
  let authCalls = 0;
  const request: typeof fetch = async (input) => String(input).endsWith('/auth')
    ? json({ apiKey: `synthetic-api-key-${++authCalls}` }) : json({ id: ITEM_ID });
  const reader = createPluggyReader(credentials, request, () => time);
  await reader.fetchItem(ITEM_ID);
  time += 109 * 60_000;
  await reader.fetchItem(ITEM_ID);
  assert.equal(authCalls, 1);
  time += 60_000;
  await reader.fetchItem(ITEM_ID);
  assert.equal(authCalls, 2);
  await createPluggyReader(credentials, request, () => time).fetchItem(ITEM_ID);
  assert.equal(authCalls, 3);
});

test('concurrent Item reads share one pending authentication request', async () => {
  let authCalls = 0;
  let release: () => void = () => undefined;
  const gate = new Promise<void>((resolve) => { release = resolve; });
  const request: typeof fetch = async (input) => {
    if (String(input).endsWith('/auth')) {
      authCalls++;
      await gate;
      return json({ apiKey: 'synthetic-api-key' });
    }
    return json({ id: ITEM_ID });
  };
  const reader = createPluggyReader(credentials, request);
  const first = reader.fetchItem(ITEM_ID);
  const second = reader.fetchItem(ITEM_ID);
  release();
  await Promise.all([first, second]);
  assert.equal(authCalls, 1);
});

test('401 clears the cached key and lets the next queue attempt authenticate again', async () => {
  let authCalls = 0;
  let itemCalls = 0;
  const request: typeof fetch = async (input, init) => {
    if (String(input).endsWith('/auth')) return json({ apiKey: `key-${++authCalls}` });
    itemCalls++;
    assert.equal(new Headers(init?.headers).get('X-API-KEY'), `key-${authCalls}`);
    return itemCalls === 1 ? json({ detail: 'synthetic-private-response' }, 401) : json({ id: ITEM_ID });
  };
  const reader = createPluggyReader(credentials, request);
  await assert.rejects(() => reader.fetchItem(ITEM_ID), rejectsCode('provider_unavailable', true));
  assert.equal(authCalls, 1);
  assert.equal(itemCalls, 1);
  await reader.fetchItem(ITEM_ID);
  assert.equal(authCalls, 2);
  assert.equal(itemCalls, 2);
});

test('an Item 404 is terminal, while authentication 404 and other HTTP failures are retryable', async () => {
  for (const status of [400, 401, 403, 404, 408, 429, 500, 503]) {
    for (const stage of ['auth', 'item']) {
      const itemMissing = status === 404 && stage === 'item';
      const request: typeof fetch = async (input) => String(input).endsWith('/auth') && stage !== 'auth'
        ? json({ apiKey: 'synthetic-api-key' }) : json({ detail: 'synthetic-private-response' }, status);
      await assert.rejects(
        () => createPluggyReader(credentials, request).fetchItem(ITEM_ID),
        rejectsCode(itemMissing ? 'provider_not_found' : 'provider_unavailable', !itemMissing),
      );
    }
  }
});

test('redirects never turn into another upstream request or expose their response', async () => {
  const calls: string[] = [];
  const request: typeof fetch = async (input, init) => {
    calls.push(String(input));
    assert.equal(init?.redirect, 'manual');
    return new Response('synthetic-private-response', { status: 302, headers: { Location: 'https://untrusted.invalid/' } });
  };
  await assert.rejects(() => createPluggyReader(credentials, request).fetchItem(ITEM_ID), rejectsCode('provider_unavailable', true));
  assert.deepEqual(calls, ['https://api.pluggy.ai/auth']);
});

test('path traversal, URLs, queries and non-UUID Item IDs are rejected before authentication', async () => {
  let calls = 0;
  const request: typeof fetch = async () => { calls++; throw new Error('must not request'); };
  const reader = createPluggyReader(credentials, request);
  for (const id of ['', '../auth', `${ITEM_ID}?other=1`, `${ITEM_ID}/accounts`, 'https://untrusted.invalid', `${ITEM_ID}\n`]) {
    await assert.rejects(() => reader.fetchItem(id), rejectsCode('invalid_provider_response', false));
  }
  assert.equal(calls, 0);
});

test('an invalid API key never becomes an HTTP header or a persistent result', async () => {
  for (const apiKey of [undefined, null, 4, '', ' ', 'key\nsecret', 'x'.repeat(16 * 1024 + 1)]) {
    let calls = 0;
    const request: typeof fetch = async () => { calls++; return json({ apiKey }); };
    await assert.rejects(() => createPluggyReader(credentials, request).fetchItem(ITEM_ID), rejectsCode('invalid_provider_response', true));
    assert.equal(calls, 1);
  }
});

test('missing credentials are rejected without contacting Pluggy', async () => {
  let calls = 0;
  const request: typeof fetch = async () => { calls++; return json({ apiKey: 'unused' }); };
  await assert.rejects(() => createPluggyReader({ clientId: CLIENT_ID, clientSecret: '' }, request).fetchItem(ITEM_ID), rejectsCode('provider_unavailable', true));
  assert.equal(calls, 0);
});

test('malformed JSON and invalid UTF-8 are bounded response failures', async () => {
  for (const body of ['synthetic-private-response', new Uint8Array([0xc3])]) {
    const request: typeof fetch = async () => new Response(body);
    await assert.rejects(() => createPluggyReader(credentials, request).fetchItem(ITEM_ID), rejectsCode('invalid_provider_response', true));
  }
});

test('the 256 KiB byte limit applies to a declared size and to streamed bodies without a length', async () => {
  for (const declared of [true, false]) {
    let cancelled = false;
    const stream = new ReadableStream<Uint8Array>({
      start(controller) { if (!declared) controller.enqueue(new Uint8Array(256 * 1024 + 1)); },
      cancel() { cancelled = true; },
    });
    const request: typeof fetch = async () => new Response(stream, declared ? { headers: { 'Content-Length': String(256 * 1024 + 1) } } : undefined);
    await assert.rejects(() => createPluggyReader(credentials, request).fetchItem(ITEM_ID), rejectsCode('invalid_provider_response', true));
    assert.equal(cancelled, true);
  }
});

test('an Item response at the byte boundary is accepted without transforming provider dates', async () => {
  const prefix = JSON.stringify({ id: ITEM_ID, updatedAt: '2026-11-13T15:00:00Z', padding: '' });
  const payload = prefix.slice(0, -2) + 'x'.repeat(256 * 1024 - new TextEncoder().encode(prefix).length) + '"}';
  assert.equal(new TextEncoder().encode(payload).length, 256 * 1024);
  const request: typeof fetch = async (input) => String(input).endsWith('/auth') ? json({ apiKey: 'synthetic-api-key' }) : new Response(payload);
  const item = await createPluggyReader(credentials, request).fetchItem(ITEM_ID) as { updatedAt: unknown };
  assert.equal(item.updatedAt, '2026-11-13T15:00:00Z');
});

test('a stalled body is cancelled at the same 10-second request deadline', async (t) => {
  const timers: ReturnType<typeof setTimeout>[] = [];
  t.mock.method(AbortSignal, 'timeout', (milliseconds: number) => {
    assert.equal(milliseconds, 10_000);
    const controller = new AbortController();
    timers.push(setTimeout(() => controller.abort(), 5));
    return controller.signal;
  });
  let cancelled = false;
  const request: typeof fetch = async (input) => String(input).endsWith('/auth') ? json({ apiKey: 'synthetic-api-key' })
    : new Response(new ReadableStream({ cancel() { cancelled = true; } }));
  try {
    await assert.rejects(() => createPluggyReader(credentials, request).fetchItem(ITEM_ID), rejectsCode('provider_unavailable', true));
    assert.equal(cancelled, true);
    assert.equal(timers.length, 2);
  } finally { for (const timer of timers) clearTimeout(timer); }
});

test('network failures and body read failures never retain raw upstream exception details', async () => {
  const network: typeof fetch = async () => { throw new Error(`synthetic-private-response ${credentials.clientSecret}`); };
  await assert.rejects(() => createPluggyReader(credentials, network).fetchItem(ITEM_ID), rejectsCode('provider_unavailable', true));
  const brokenBody: typeof fetch = async () => new Response(new ReadableStream({
    start(controller) { controller.error(new Error('synthetic-private-response')); },
  }));
  await assert.rejects(() => createPluggyReader(credentials, brokenBody).fetchItem(ITEM_ID), rejectsCode('provider_unavailable', true));
});
