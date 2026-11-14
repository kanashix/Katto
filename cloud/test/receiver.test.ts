import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createCloudReceiver, WEBHOOK_SECRET_HEADER } from '../src/receiver';
import type { Env, Signal } from '../src/types';
import type { ItemEvent } from '../../server/lib/webhook-types';

const CLIENT_ID = 'abcdefab-1234-4321-9876-0123456789ab';
const EVENT_ID = 'fedcbafe-1234-4321-9876-0123456789ab';
const ITEM_ID = '12345678-abcd-4321-9876-0123456789ab';
const SECRET = 'synthetic-current-webhook-secret-'.repeat(2);
const PREVIOUS_SECRET = 'synthetic-previous-webhook-secret-'.repeat(2);
const env = {
  DB: {}, EVENTS: {}, CLIENT_ID, CLIENT_SECRET: 'synthetic-client-secret', PLUGGY_WEBHOOK_SECRET: SECRET,
} as Env;

function payload(overrides: Record<string, unknown> = {}) {
  return { event: 'item/created', clientId: CLIENT_ID, eventId: EVENT_ID, itemId: ITEM_ID, ...overrides };
}

function request(body: unknown = payload(), headers: Record<string, string> = {}) {
  return new Request('https://synthetic.workers.dev/api/webhooks/pluggy', {
    method: 'POST', headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: SECRET, ...headers },
    body: typeof body === 'string' ? body : JSON.stringify(body),
  });
}

function streamRequest(body: ReadableStream<Uint8Array>) {
  return new Request('https://synthetic.workers.dev/api/webhooks/pluggy', {
    method: 'POST', headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: SECRET },
    body, duplex: 'half',
  } as RequestInit & { duplex: 'half' });
}

function deferred<T>() {
  let resolve!: (value: T) => void;
  let reject!: (reason: unknown) => void;
  const promise = new Promise<T>((yes, no) => { resolve = yes; reject = no; });
  return { promise, resolve, reject };
}

function fixture(overrides: Partial<Parameters<typeof createCloudReceiver>[0]> = {}) {
  const events: ItemEvent[] = [];
  const signals: Signal[] = [];
  const background: Promise<unknown>[] = [];
  const handle = createCloudReceiver({
    inbox: (actual) => {
      assert.equal(actual, env);
      return { enqueue: async (event) => { events.push(event); return 'inserted'; } };
    },
    schedule: async (actual, signal) => { assert.equal(actual, env); signals.push(signal); },
    ...overrides,
  });
  const ctx = { waitUntil(promise: Promise<unknown>) { background.push(promise); } };
  return { handle, ctx, events, signals, background };
}

test('ACK waits for durable commit, but never waits for Queue scheduling', async () => {
  const commit = deferred<'inserted'>();
  const wake = deferred<void>();
  let commitStarted!: () => void;
  const started = new Promise<void>((resolve) => { commitStarted = resolve; });
  let acknowledged = false;
  const { handle, ctx, background } = fixture({
    inbox: () => ({ enqueue: () => { commitStarted(); return commit.promise; } }),
    schedule: () => wake.promise,
  });
  const responsePromise = handle(request(), env, ctx).then((response) => { acknowledged = true; return response; });
  await started;
  assert.equal(acknowledged, false);
  assert.equal(background.length, 0);
  commit.resolve('inserted');
  const response = await responsePromise;
  assert.equal(response.status, 202);
  assert.deepEqual(await response.json(), { received: true });
  assert.equal(background.length, 1);
  assert.equal(response.headers.get('Cache-Control'), 'no-store');
  assert.equal(response.headers.get('Access-Control-Allow-Origin'), null);
  wake.resolve();
  await Promise.all(background);
});

test('supported events persist normalized signal fields only and wake with just the event key', async () => {
  const { handle, ctx, events, signals, background } = fixture();
  for (const event of ['item/created', 'item/updated', 'item/error']) {
    const response = await handle(request(payload({
      event, clientId: CLIENT_ID.toUpperCase(), eventId: EVENT_ID.toUpperCase(), itemId: ITEM_ID.toUpperCase(),
      clientUserId: 'unverified-user', error: { message: 'private-bank-error', credentials: 'synthetic-password' },
      balance: 999, token: 'untrusted-token',
    })), env, ctx);
    assert.equal(response.status, 202);
    assert.deepEqual(events.at(-1), { clientId: CLIENT_ID, eventId: EVENT_ID, event, itemId: ITEM_ID });
  }
  await Promise.all(background);
  assert.deepEqual(signals, Array.from({ length: 3 }, () => ({ clientId: CLIENT_ID, eventId: EVENT_ID })));
  assert(!JSON.stringify({ events, signals }).includes('private-bank-error'));
});

test('authentication fails before reading body, opening D1, or scheduling', async () => {
  for (const secret of ['', 'wrong-secret', `${SECRET}x`, 'x'.repeat(257)]) {
    let consumed = false;
    const { handle, ctx, events, signals } = fixture();
    const incoming = request('{broken', { [WEBHOOK_SECRET_HEADER]: secret });
    Object.defineProperty(incoming, 'body', { get() { consumed = true; throw new Error('Must not consume'); } });
    assert.equal((await handle(incoming, env, ctx)).status, 401);
    assert.equal(consumed, false);
    assert.deepEqual(events, []);
    assert.deepEqual(signals, []);
  }
});

test('current and previous secrets work during rotation', async () => {
  const rotated = { ...env, PLUGGY_WEBHOOK_PREVIOUS_SECRET: PREVIOUS_SECRET };
  const { handle, ctx } = fixture({ inbox: () => ({ enqueue: async () => 'duplicate' }) });
  for (const secret of [SECRET, PREVIOUS_SECRET]) {
    assert.equal((await handle(request(payload(), { [WEBHOOK_SECRET_HEADER]: secret }), rotated, ctx)).status, 200);
  }
  assert.equal((await handle(request(payload(), { [WEBHOOK_SECRET_HEADER]: 'unrelated' }), rotated, ctx)).status, 401);
});

test('incomplete or invalid configuration fails retryably before inspecting body', async () => {
  const invalid = [
    { DB: undefined }, { EVENTS: null }, { CLIENT_ID: '' }, { CLIENT_ID: 'invalid' },
    { CLIENT_SECRET: undefined }, { CLIENT_SECRET: '   ' }, { PLUGGY_WEBHOOK_SECRET: undefined },
    { PLUGGY_WEBHOOK_SECRET: 'x'.repeat(31) }, { PLUGGY_WEBHOOK_SECRET: 'x'.repeat(257) },
    { PLUGGY_WEBHOOK_SECRET: ` ${SECRET}` }, { PLUGGY_WEBHOOK_PREVIOUS_SECRET: 'short' },
    { PLUGGY_WEBHOOK_PREVIOUS_SECRET: `${PREVIOUS_SECRET} ` },
  ];
  for (const override of invalid) {
    const { handle, ctx, events, background } = fixture();
    const incoming = request('{broken', { [WEBHOOK_SECRET_HEADER]: '' });
    Object.defineProperty(incoming, 'body', { get() { throw new Error('Must not consume'); } });
    const response = await handle(incoming, { ...env, ...override } as Env, ctx);
    assert.equal(response.status, 503);
    assert.equal(response.headers.get('Retry-After'), '60');
    assert.deepEqual(await response.json(), { error: 'Webhook is not configured.' });
    assert.deepEqual(events, []);
    assert.deepEqual(background, []);
  }
});

test('configuration trims and normalizes the application UUID without changing signal identity', async () => {
  const actualEnv = { ...env, CLIENT_ID: ` ${CLIENT_ID.toUpperCase()} ` };
  let actualEvent: ItemEvent | undefined;
  const { handle, ctx } = fixture({ inbox: () => ({ enqueue: async (event) => { actualEvent = event; return 'duplicate'; } }) });
  assert.equal((await handle(request(), actualEnv, ctx)).status, 200);
  assert.equal(actualEvent?.clientId, CLIENT_ID);
});

test('another application is rejected without touching storage', async () => {
  const { handle, ctx, events, background } = fixture();
  assert.equal((await handle(request(payload({ clientId: 'ffffffff-1234-4321-9876-0123456789ab' })), env, ctx)).status, 403);
  assert.deepEqual(events, []);
  assert.deepEqual(background, []);
});

test('unsupported valid events need no itemId and never enqueue or schedule', async () => {
  const { handle, ctx, events, background } = fixture();
  const response = await handle(request(payload({ event: 'transactions/created', itemId: undefined })), env, ctx);
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { received: true, ignored: true });
  assert.deepEqual(events, []);
  assert.deepEqual(background, []);
});

test('duplicates are acknowledged and immutable conflicts rejected without scheduling either', async () => {
  for (const [result, status] of [['duplicate', 200], ['conflict', 400]] as const) {
    let calls = 0;
    const { handle, ctx, background } = fixture({ inbox: () => ({ enqueue: async () => { calls += 1; return result; } }) });
    assert.equal((await handle(request(), env, ctx)).status, status);
    assert.equal(calls, 1);
    assert.deepEqual(background, []);
  }
});

test('storage construction and rejected commits reveal no internal error or secrets', async () => {
  const privateError = `${SECRET} /private/database raw-stack`;
  for (const inbox of [
    () => { throw new Error(privateError); },
    () => ({ enqueue: async () => { throw new Error(privateError); } }),
  ]) {
    const { handle, ctx, background } = fixture({ inbox });
    const response = await handle(request(), env, ctx);
    assert.equal(response.status, 503);
    assert.equal(response.headers.get('Retry-After'), '60');
    assert.deepEqual(await response.json(), { error: 'Webhook storage is temporarily unavailable.' });
    assert.deepEqual(background, []);
  }
});

test('a stalled commit reaches its deadline and a late commit never emits a misleading ACK or wake', async () => {
  const commit = deferred<'inserted'>();
  const { handle, ctx, background, signals } = fixture({
    commitTimeoutMs: 10, inbox: () => ({ enqueue: () => commit.promise }),
  });
  const started = performance.now();
  const response = await handle(request(), env, ctx);
  assert.equal(response.status, 503);
  assert(performance.now() - started < 1_000);
  commit.resolve('inserted');
  await commit.promise;
  await Promise.resolve();
  assert.deepEqual(background, []);
  assert.deepEqual(signals, []);
});

test('Queue errors do not turn a durable accepted event into a failure', async () => {
  for (const schedule of [
    async () => { throw new Error('synthetic-queue-secret'); },
    () => { throw new Error('synthetic-sync-queue-secret'); },
  ]) {
    const { handle, ctx, background } = fixture({ schedule });
    assert.equal((await handle(request(), env, ctx)).status, 202);
    await Promise.all(background);
  }
});

test('a waitUntil registration failure keeps the durable ACK intact for Cron recovery', async () => {
  const { handle } = fixture();
  const response = await handle(request(), env, { waitUntil() { throw new Error('synthetic-runtime-error'); } });
  assert.equal(response.status, 202);
  assert.deepEqual(await response.json(), { received: true });
});

test('invalid JSON, shapes, event names and UUIDs never enqueue', async () => {
  const { handle, ctx, events, background } = fixture();
  const invalid: unknown[] = [
    '{broken', 'null', '[]', '"text"', '42',
    payload({ clientId: undefined }), payload({ clientId: 'untrusted' }),
    payload({ eventId: undefined }), payload({ eventId: 17 }), payload({ eventId: '../bad' }),
    payload({ event: undefined }), payload({ event: 'item' }), payload({ event: 'item/Created' }),
    payload({ event: 'item/created/extra' }), payload({ event: `item/${'a'.repeat(100)}` }),
    payload({ event: 'transactions/created', eventId: undefined }),
    payload({ itemId: undefined }), payload({ itemId: 12 }), payload({ itemId: '/items/someone-else' }),
  ];
  for (const body of invalid) assert.equal((await handle(request(body), env, ctx)).status, 400);
  assert.deepEqual(events, []);
  assert.deepEqual(background, []);
});

test('missing bodies and unsupported content types are rejected before storage', async () => {
  const { handle, ctx, events } = fixture();
  assert.equal((await handle(new Request('https://synthetic.workers.dev/api/webhooks/pluggy', {
    method: 'POST', headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: SECRET },
  }), env, ctx)).status, 400);
  for (const type of ['text/plain', 'application/json-seq', '']) {
    assert.equal((await handle(request(payload(), { 'Content-Type': type }), env, ctx)).status, 415);
  }
  assert.equal((await handle(request(payload(), { 'Content-Type': 'Application/JSON; charset=utf-8' }), env, ctx)).status, 202);
  assert.equal(events.length, 1);
});

test('64 KiB boundary is enforced on actual bytes and cannot be bypassed by a false Content-Length', async () => {
  const { handle, ctx, events } = fixture();
  const base = JSON.stringify(payload({ padding: '' }));
  const exact = JSON.stringify(payload({ padding: 'a'.repeat(64 * 1024 - new TextEncoder().encode(base).length) }));
  assert.equal(new TextEncoder().encode(exact).length, 64 * 1024);
  assert.equal((await handle(request(exact), env, ctx)).status, 202);
  assert.equal((await handle(request(payload(), { 'Content-Length': String(64 * 1024 + 1) }), env, ctx)).status, 413);
  assert.equal((await handle(request(`${exact} `, { 'Content-Length': '1' }), env, ctx)).status, 413);
  assert.equal((await handle(request(payload({ padding: 'á'.repeat(40_000) })), env, ctx)).status, 413);
  assert.equal(events.length, 1);
});

test('oversized streams are cancelled before the rest of the input is consumed', async () => {
  let cancelled = false;
  const body = new ReadableStream<Uint8Array>({
    start(controller) { controller.enqueue(new Uint8Array(64 * 1024 + 1)); },
    cancel() { cancelled = true; },
  });
  const { handle, ctx, events } = fixture();
  assert.equal((await handle(streamRequest(body), env, ctx)).status, 413);
  assert.equal(cancelled, true);
  assert.deepEqual(events, []);
});

test('invalid UTF-8 is rejected while UTF-8 split across chunks remains valid', async () => {
  const { handle, ctx, events } = fixture();
  const invalid = new ReadableStream<Uint8Array>({ start(controller) { controller.enqueue(new Uint8Array([0xff])); controller.close(); } });
  assert.equal((await handle(streamRequest(invalid), env, ctx)).status, 400);
  const bytes = new TextEncoder().encode(JSON.stringify(payload({ padding: 'á' })));
  const split = bytes.findIndex((byte) => byte === 0xc3) + 1;
  const valid = new ReadableStream<Uint8Array>({ start(controller) {
    controller.enqueue(bytes.slice(0, split)); controller.enqueue(bytes.slice(split)); controller.close();
  } });
  assert.equal((await handle(streamRequest(valid), env, ctx)).status, 202);
  assert.equal(events.length, 1);
});

test('unfinished streams reach a bounded deadline and cancel the body', async () => {
  let cancelled = false;
  const stream = new ReadableStream<Uint8Array>({ cancel() { cancelled = true; } });
  const { handle, ctx, events } = fixture({ bodyTimeoutMs: 10 });
  const started = performance.now();
  assert.equal((await handle(streamRequest(stream), env, ctx)).status, 408);
  assert(performance.now() - started < 1_000);
  assert.equal(cancelled, true);
  assert.deepEqual(events, []);
});

test('unknown paths, queries and alternate methods expose no application or binding state', async () => {
  const { handle, ctx, events, background } = fixture();
  for (const path of ['/', '/api/connect-token', '/api/webhooks/pluggy/', '/api/webhooks/pluggy?secret=ignored', '/api/webhooks/%70luggy']) {
    const response = await handle(new Request(`https://synthetic.workers.dev${path}`), {} as Env, ctx);
    assert.equal(response.status, 404);
    assert.deepEqual(await response.json(), { error: 'Not found.' });
  }
  for (const method of ['GET', 'PUT', 'OPTIONS', 'DELETE']) {
    const response = await handle(new Request('https://synthetic.workers.dev/api/webhooks/pluggy', { method }), {} as Env, ctx);
    assert.equal(response.status, 405);
    assert.equal(response.headers.get('Allow'), 'POST');
    assert.deepEqual(await response.json(), { error: 'Method not allowed.' });
  }
  assert.deepEqual(events, []);
  assert.deepEqual(background, []);
});
