import assert from 'node:assert/strict';
import { mkdtempSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { performance } from 'node:perf_hooks';
import { DatabaseSync } from 'node:sqlite';
import { test } from 'node:test';
import { createPluggyWebhookHandler, WEBHOOK_SECRET_HEADER } from '../lib/pluggy-webhook-handler';
import { SqliteWebhookInbox } from '../lib/webhook-inbox';
import { processOneWebhook } from '../lib/pluggy-webhook-worker';

const clientId = '10000000-0000-4000-8000-000000000001';
const itemId = '20000000-0000-4000-8000-000000000002';
const eventId = '30000000-0000-4000-8000-000000000003';
const secret = 'fake-webhook-secret-for-local-tests-only';
const event = { clientId, itemId, eventId, event: 'item/created' };
function request() {
  return new Request('http://localhost/api/webhooks/pluggy', {
    method: 'POST', headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: secret },
    body: JSON.stringify({ ...event, error: { message: 'private-payload-detail' }, balance: 999 }),
  });
}

test('durable ACK precedes worker refresh; restart and redelivery do not repeat processing', async (t) => {
  const directory = mkdtempSync(join(tmpdir(), 'katto-webhook-integration-'));
  const databasePath = join(directory, 'inbox.sqlite');
  let inbox = new SqliteWebhookInbox(databasePath);
  let providerCalls = 0;
  const handler = createPluggyWebhookHandler({
    configuration: () => ({ clientId, secret, databasePath }), inbox: () => inbox,
  });
  try {
    const started = performance.now();
    const response = await handler(request());
    const ackMs = performance.now() - started;
    assert.equal(response.status, 202);
    assert.deepEqual(await response.json(), { received: true });
    assert(ackMs < 5_000);
    assert.equal(providerCalls, 0);
    assert.equal(inbox.stats(clientId).pending, 1);
    inbox.close();
    inbox = new SqliteWebhookInbox(databasePath);
    const dependencies = { inbox, clientId, client: { async fetchItem(id: string) {
      providerCalls += 1;
      assert.equal(id, itemId);
      return { id, status: 'UPDATED', executionStatus: 'SUCCESS', error: null,
        updatedAt: new Date('2026-11-13T20:00:00Z'), clientUserId: 'not-an-owner-binding', balance: 999 };
    } } };
    assert.equal(await processOneWebhook(dependencies), 'completed');
    assert.equal((await handler(request())).status, 200);
    assert.equal(await processOneWebhook(dependencies), 'idle');
    assert.equal(providerCalls, 1);
    assert.equal(inbox.stats(clientId).completed, 1);
    assert.deepEqual(Object.keys(inbox.getObservation(clientId, itemId)!).sort(),
      ['id', 'status', 'executionStatus', 'errorCode', 'providerUpdatedAt', 'observedAt'].sort());
    t.diagnostic(`Local durable acknowledgment: ${ackMs.toFixed(2)} ms (target <5000 ms; not a hosting SLA).`);
  } finally { inbox.close(); rmSync(directory, { recursive: true, force: true }); }
});

test('locked inbox returns retryable 503 without acknowledging a lost signal', async (t) => {
  const directory = mkdtempSync(join(tmpdir(), 'katto-webhook-lock-'));
  const databasePath = join(directory, 'inbox.sqlite');
  const inbox = new SqliteWebhookInbox(databasePath);
  const lock = new DatabaseSync(databasePath);
  const handler = createPluggyWebhookHandler({
    configuration: () => ({ clientId, secret, databasePath }), inbox: () => inbox,
  });
  try {
    lock.exec('BEGIN IMMEDIATE');
    const started = performance.now();
    const response = await handler(request());
    const ackMs = performance.now() - started;
    assert.equal(response.status, 503);
    assert(ackMs < 5_000);
    lock.exec('ROLLBACK');
    assert.equal(inbox.stats(clientId).pending, 0);
    assert.equal((await handler(request())).status, 202);
    t.diagnostic(`Local lock-contention rejection: ${ackMs.toFixed(2)} ms.`);
  } finally { lock.close(); inbox.close(); rmSync(directory, { recursive: true, force: true }); }
});

test('the production body deadline rejects a stalled sender before five seconds', async (t) => {
  let cancelled = false;
  const handler = createPluggyWebhookHandler({
    configuration: () => ({ clientId, secret, databasePath: '/not-opened/test.sqlite' }),
    inbox: () => { throw new Error('Must not open storage before valid body.'); },
  });
  const body = new ReadableStream<Uint8Array>({ cancel() { cancelled = true; } });
  const stalled = new Request('http://localhost/api/webhooks/pluggy', {
    method: 'POST', headers: { 'Content-Type': 'application/json', [WEBHOOK_SECRET_HEADER]: secret },
    body, duplex: 'half',
  } as RequestInit & { duplex: 'half' });
  const started = performance.now();
  const response = await handler(stalled);
  const duration = performance.now() - started;
  assert.equal(response.status, 408);
  assert(duration < 5_000);
  assert(cancelled);
  t.diagnostic(`Local stalled-body rejection: ${duration.toFixed(2)} ms.`);
});
