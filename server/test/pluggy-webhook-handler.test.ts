import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createPluggyWebhookHandler, WEBHOOK_SECRET_HEADER } from '../lib/pluggy-webhook-handler';
import {
  MissingWebhookConfiguration,
  readWebhookConfiguration,
  readWebhookWorkerConfiguration,
  type WebhookConfiguration,
} from '../lib/webhook-config';
import type { ItemEvent } from '../lib/webhook-types';

const CLIENT_ID = 'abcdefab-1234-4321-9876-0123456789ab';
const EVENT_ID = 'fedcbafe-1234-4321-9876-0123456789ab';
const ITEM_ID = '12345678-abcd-4321-9876-0123456789ab';
const SECRET = 'synthetic-test-secret-'.repeat(3);
const PREVIOUS_SECRET = 'synthetic-old-secret-'.repeat(3);
const configuration: WebhookConfiguration = {
  clientId: CLIENT_ID,
  databasePath: '/synthetic-test/pluggy.sqlite',
  secret: SECRET,
};

function payload(overrides: Record<string, unknown> = {}) {
  return { event: 'item/created', eventId: EVENT_ID, itemId: ITEM_ID, clientId: CLIENT_ID, ...overrides };
}

function request(body: unknown = payload(), headers: Record<string, string> = {}) {
  return new Request('http://localhost/api/webhooks/pluggy', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: SECRET, ...headers },
    body: typeof body === 'string' ? body : JSON.stringify(body),
  });
}

function fixture(overrides: Partial<Parameters<typeof createPluggyWebhookHandler>[0]> = {}) {
  const events: ItemEvent[] = [];
  const handle = createPluggyWebhookHandler({
    configuration: () => configuration,
    inbox: (actual) => {
      assert.deepEqual(actual, configuration);
      return { enqueue: (event) => { events.push(event); return 'inserted'; } };
    },
    ...overrides,
  });
  return { handle, events };
}

test('webhook ACK follows a successful inbox commit and contains no event data', async () => {
  let committed = false;
  const { handle } = fixture({ inbox: () => ({ enqueue: () => { committed = true; return 'inserted'; } }) });
  const response = await handle(request());
  assert.equal(committed, true);
  assert.equal(response.status, 202);
  assert.deepEqual(await response.json(), { received: true });
  assert.equal(response.headers.get('Cache-Control'), 'no-store');
  assert.equal(response.headers.get('Access-Control-Allow-Origin'), null);
});

test('the three supported events enqueue normalized signal fields only', async () => {
  const { handle, events } = fixture();
  for (const event of ['item/created', 'item/updated', 'item/error']) {
    const response = await handle(request(payload({
      event,
      clientId: CLIENT_ID.toUpperCase(),
      eventId: EVENT_ID.toUpperCase(),
      itemId: ITEM_ID.toUpperCase(),
      clientUserId: 'unverified-user',
      error: { code: 'USER_INPUT_TIMEOUT', message: 'sensitive-bank-detail', parameter: 'token' },
      credentials: { password: 'synthetic-password' },
      balance: 123,
    })));
    assert.equal(response.status, 202);
    assert.deepEqual(events.at(-1), { event, clientId: CLIENT_ID, eventId: EVENT_ID, itemId: ITEM_ID });
    assert(!JSON.stringify(events.at(-1)).includes('sensitive-bank-detail'));
  }
});

test('missing or incorrect secrets are rejected before reading the body or opening storage', async () => {
  for (const secret of ['', 'wrong-secret', `${SECRET}x`, 'x'.repeat(257)]) {
    let consumed = false;
    let opened = false;
    const { handle } = fixture({ inbox: () => { opened = true; throw new Error('must not open'); } });
    const incoming = request('{broken', { [WEBHOOK_SECRET_HEADER]: secret });
    Object.defineProperty(incoming, 'body', { get() { consumed = true; throw new Error('must not read'); } });
    assert.equal((await handle(incoming)).status, 401);
    assert.equal(consumed, false);
    assert.equal(opened, false);
  }
});

test('secret rotation accepts current and previous secrets and rejects an unrelated secret', async () => {
  const { handle } = fixture({ configuration: () => ({ ...configuration, previousSecret: PREVIOUS_SECRET }),
    inbox: () => ({ enqueue: () => 'inserted' }) });
  for (const secret of [SECRET, PREVIOUS_SECRET]) {
    assert.equal((await handle(request(payload(), { [WEBHOOK_SECRET_HEADER]: secret }))).status, 202);
  }
  assert.equal((await handle(request(payload(), { [WEBHOOK_SECRET_HEADER]: 'unrelated' }))).status, 401);
});

test('temporary configuration failure returns a retryable response before inspecting authentication', async () => {
  let opened = false;
  const { handle } = fixture({ configuration: () => { throw new MissingWebhookConfiguration(); },
    inbox: () => { opened = true; throw new Error('must not open'); } });
  const response = await handle(request('{broken', { [WEBHOOK_SECRET_HEADER]: '' }));
  assert.equal(response.status, 503);
  assert.equal(response.headers.get('Retry-After'), '60');
  assert.equal(opened, false);
});

test('a different application never opens the inbox', async () => {
  const { handle, events } = fixture();
  assert.equal((await handle(request(payload({ clientId: 'ffffffff-1234-4321-9876-0123456789ab' })))).status, 403);
  assert.deepEqual(events, []);
});

test('unsupported valid events are acknowledged without requiring an Item or opening the inbox', async () => {
  const { handle, events } = fixture();
  const body = payload({ event: 'transactions/created', itemId: undefined });
  const response = await handle(request(body));
  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { received: true, ignored: true });
  assert.deepEqual(events, []);
});

test('duplicate delivery is acknowledged while conflicting event identity is rejected', async () => {
  for (const [result, status] of [['duplicate', 200], ['conflict', 400]] as const) {
    let calls = 0;
    const { handle } = fixture({ inbox: () => ({ enqueue: () => { calls += 1; return result; } }) });
    assert.equal((await handle(request())).status, status);
    assert.equal(calls, 1);
  }
});

test('storage construction and commit failures are retryable and never reveal internal errors', async () => {
  const sensitiveError = 'synthetic-secret-value /private/database.sqlite raw-stack';
  for (const inbox of [
    () => { throw new Error(sensitiveError); },
    () => ({ enqueue: () => { throw new Error(sensitiveError); } }),
  ]) {
    const { handle } = fixture({ inbox });
    const response = await handle(request());
    assert.equal(response.status, 503);
    assert.equal(response.headers.get('Retry-After'), '60');
    assert(!((await response.text()).includes(sensitiveError)));
  }
});

test('malformed JSON and invalid common or Item identifiers never enqueue', async () => {
  const { handle, events } = fixture();
  const invalid: unknown[] = ['{broken', 'null', '[]', '"text"', '42',
    payload({ clientId: undefined }), payload({ clientId: 'untrusted' }),
    payload({ eventId: undefined }), payload({ eventId: 17 }), payload({ eventId: '../bad' }),
    payload({ event: undefined }), payload({ event: 'item' }), payload({ event: 'item/created/extra' }),
    payload({ event: `item/${'a'.repeat(100)}` }),
    payload({ itemId: undefined }), payload({ itemId: 12 }), payload({ itemId: '/items/someone-else' }),
  ];
  for (const body of invalid) assert.equal((await handle(request(body))).status, 400);
  assert.deepEqual(events, []);
});

test('missing bodies and unsupported content types are rejected', async () => {
  const { handle, events } = fixture();
  assert.equal((await handle(new Request('http://localhost/api/webhooks/pluggy', {
    method: 'POST', headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: SECRET },
  }))).status, 400);
  assert.equal((await handle(request(payload(), { 'Content-Type': 'text/plain' }))).status, 415);
  assert.equal((await handle(request(payload(), { 'Content-Type': 'application/json; charset=utf-8' }))).status, 202);
  assert.equal(events.length, 1);
});

test('both declared and streamed bodies are bounded to 64 KiB in bytes', async () => {
  const { handle, events } = fixture();
  assert.equal((await handle(request(payload(), { 'Content-Length': String(64 * 1024 + 1) }))).status, 413);
  assert.equal((await handle(request(payload({ padding: 'á'.repeat(40_000) })))).status, 413);
  assert.deepEqual(events, []);
});

test('invalid UTF-8 is rejected without enqueueing', async () => {
  const { handle, events } = fixture();
  const incoming = new Request('http://localhost/api/webhooks/pluggy', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: SECRET },
    body: new Uint8Array([0xff]),
  });
  assert.equal((await handle(incoming)).status, 400);
  assert.deepEqual(events, []);
});

test('an unfinished stream reaches a bounded deadline and is cancelled', async () => {
  let cancelled = false;
  const body = new ReadableStream<Uint8Array>({ cancel() { cancelled = true; } });
  const incoming = new Request('http://localhost/api/webhooks/pluggy', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: SECRET },
    body,
    duplex: 'half',
  } as RequestInit & { duplex: 'half' });
  const { handle, events } = fixture({ bodyTimeoutMs: 10 });
  const started = performance.now();
  assert.equal((await handle(incoming)).status, 408);
  assert(performance.now() - started < 1_000);
  assert.equal(cancelled, true);
  assert.deepEqual(events, []);
});

test('configuration readers use only the supplied values and normalize the application ID', () => {
  const environment = {
    CLIENT_ID: ` ${CLIENT_ID.toUpperCase()} `,
    PLUGGY_WEBHOOK_DB_PATH: ' /synthetic-test/inbox.sqlite ',
    PLUGGY_WEBHOOK_SECRET: SECRET,
    PLUGGY_WEBHOOK_PREVIOUS_SECRET: PREVIOUS_SECRET,
  };
  assert.deepEqual(readWebhookConfiguration(environment), {
    clientId: CLIENT_ID, databasePath: '/synthetic-test/inbox.sqlite', secret: SECRET, previousSecret: PREVIOUS_SECRET,
  });
  assert.deepEqual(readWebhookWorkerConfiguration({ CLIENT_ID, PLUGGY_WEBHOOK_DB_PATH: '/synthetic-test/inbox.sqlite' }), {
    clientId: CLIENT_ID, databasePath: '/synthetic-test/inbox.sqlite',
  });
});

test('configuration requires an application UUID, an absolute persistent path and strong bounded secrets', () => {
  const base = { CLIENT_ID, PLUGGY_WEBHOOK_DB_PATH: '/synthetic-test/inbox.sqlite', PLUGGY_WEBHOOK_SECRET: SECRET };
  for (const environment of [
    {}, { ...base, CLIENT_ID: '' }, { ...base, CLIENT_ID: 'invalid' },
    { ...base, PLUGGY_WEBHOOK_DB_PATH: '' }, { ...base, PLUGGY_WEBHOOK_DB_PATH: 'relative.sqlite' },
    { ...base, PLUGGY_WEBHOOK_SECRET: '' }, { ...base, PLUGGY_WEBHOOK_SECRET: 'x'.repeat(31) },
    { ...base, PLUGGY_WEBHOOK_SECRET: 'x'.repeat(257) }, { ...base, PLUGGY_WEBHOOK_SECRET: ` ${SECRET}` },
    { ...base, PLUGGY_WEBHOOK_PREVIOUS_SECRET: 'short' },
    { ...base, PLUGGY_WEBHOOK_PREVIOUS_SECRET: `${PREVIOUS_SECRET} ` },
  ]) assert.throws(() => readWebhookConfiguration(environment), MissingWebhookConfiguration);
});
