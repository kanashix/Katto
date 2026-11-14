import assert from 'node:assert/strict';
import { mkdtempSync, readFileSync, rmSync, statSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { DatabaseSync } from 'node:sqlite';
import { test, type TestContext } from 'node:test';
import { SqliteWebhookInbox } from '../lib/webhook-inbox';
import type { ClaimedItemEvent, ItemEvent, ItemObservation } from '../lib/webhook-types';

function event(overrides: Partial<ItemEvent> = {}): ItemEvent {
  return { clientId: 'fake-client-a', eventId: 'fake-event-a', event: 'item/updated', itemId: 'fake-item-a', ...overrides };
}

function observation(overrides: Partial<ItemObservation> = {}): ItemObservation {
  return {
    id: 'fake-item-a', status: 'UPDATED', executionStatus: 'SUCCESS', errorCode: null,
    providerUpdatedAt: '2026-11-13T12:00:00.000Z', observedAt: 1_800_000_000_000,
    ...overrides,
  };
}

function claimed(inbox: SqliteWebhookInbox, clientId = 'fake-client-a'): ClaimedItemEvent {
  const result = inbox.claim(clientId);
  assert(result, 'expected a claimable event');
  return result;
}

function fixture(t: TestContext, options: { leaseMs?: number; maxAttempts?: number; busyTimeoutMs?: number } = {}) {
  const directory = mkdtempSync(join(tmpdir(), 'katto-webhook-inbox-'));
  const path = join(directory, 'private-state', 'inbox.sqlite');
  let time = 1_800_000_000_000;
  const connections: SqliteWebhookInbox[] = [];
  const open = () => {
    const connection = new SqliteWebhookInbox(path, { now: () => time, ...options });
    connections.push(connection);
    return connection;
  };
  t.after(() => {
    for (const connection of connections) connection.close();
    rmSync(directory, { recursive: true, force: true });
  });
  return { path, open, advance: (milliseconds: number) => { time += milliseconds; } };
}

test('enqueue and completed projection survive closing every connection and reopening', (t) => {
  const f = fixture(t);
  const first = f.open();
  assert.equal(first.enqueue(event()), 'inserted');
  first.close();
  const second = f.open();
  assert.deepEqual(second.stats('fake-client-a'), { pending: 1, processing: 0, completed: 0, dead: 0 });
  const job = claimed(second);
  assert.equal(second.complete(job, observation()), true);
  second.close();
  const third = f.open();
  assert.deepEqual(third.getObservation('fake-client-a', 'fake-item-a'), observation());
  assert.deepEqual(third.stats('fake-client-a'), { pending: 0, processing: 0, completed: 1, dead: 0 });
  assert.equal(third.claim('fake-client-a'), null);
  assert.equal(statSync(f.path).mode & 0o777, 0o600);
  assert.equal(statSync(join(f.path, '..')).mode & 0o777, 0o700);
  const inspect = new DatabaseSync(f.path);
  try {
    assert.equal(inspect.prepare('PRAGMA journal_mode').get()?.journal_mode, 'wal');
  } finally { inspect.close(); }
});

test('same immutable core deduplicates and event-id collisions never mutate the original', (t) => {
  const f = fixture(t);
  const first = f.open();
  const second = f.open();
  assert.equal(first.enqueue(event()), 'inserted');
  assert.equal(second.enqueue(event()), 'duplicate');
  assert.equal(second.enqueue(event({ itemId: 'fake-other-item' })), 'conflict');
  assert.equal(second.enqueue(event({ event: 'item/error' })), 'conflict');
  const job = claimed(first);
  assert.equal(job.itemId, 'fake-item-a');
  assert.equal(job.event, 'item/updated');
  assert.equal(second.enqueue(event()), 'duplicate');
  assert.equal(second.claim('fake-client-a'), null);
  assert.equal(first.complete(job, observation()), true);
  assert.equal(second.enqueue(event()), 'duplicate');
  assert.equal(second.claim('fake-client-a'), null);
});

test('independent connections cannot claim one event twice or process the same item concurrently', (t) => {
  const f = fixture(t);
  const first = f.open();
  const second = f.open();
  first.enqueue(event());
  first.enqueue(event({ eventId: 'fake-event-b', event: 'item/error' }));
  first.enqueue(event({ eventId: 'fake-event-c', itemId: 'fake-item-b' }));
  const a = claimed(first);
  const b = claimed(second);
  assert.equal(a.eventId, 'fake-event-a');
  assert.equal(b.eventId, 'fake-event-c');
  assert.notEqual(a.leaseToken, b.leaseToken);
  assert.equal(first.claim('fake-client-a'), null);
  assert.equal(second.claim('fake-client-a'), null);
  assert.equal(first.complete(a, observation()), true);
  const nextForSameItem = claimed(second);
  assert.equal(nextForSameItem.eventId, 'fake-event-b');
});

test('expired leases are recovered with a new token and fence late completion and failure', (t) => {
  const f = fixture(t, { leaseMs: 100 });
  const first = f.open();
  const second = f.open();
  first.enqueue(event());
  const original = claimed(first);
  f.advance(100);
  assert.equal(first.complete(original, observation()), false);
  assert.equal(first.fail(original, 'provider_unavailable', true), false);
  const recovered = claimed(second);
  assert.equal(recovered.attempts, 2);
  assert.notEqual(recovered.leaseToken, original.leaseToken);
  assert.equal(first.complete(original, observation({ status: 'ERROR' })), false);
  assert.equal(first.fail(original, 'processing_failed', false), false);
  assert.equal(second.complete(recovered, observation()), true);
  assert.equal(first.getObservation('fake-client-a', 'fake-item-a')?.status, 'UPDATED');
});

test('an exhausted expired lease becomes dead and cannot hold up another event for the item', (t) => {
  const f = fixture(t, { leaseMs: 100, maxAttempts: 1 });
  const inbox = f.open();
  inbox.enqueue(event());
  claimed(inbox);
  inbox.enqueue(event({ eventId: 'fake-next-event' }));
  f.advance(100);
  assert.equal(claimed(inbox).eventId, 'fake-next-event');
  assert.deepEqual(inbox.stats('fake-client-a'), { pending: 0, processing: 1, completed: 0, dead: 1 });
});

test('retryable failures use exponential backoff and stop after the configured attempt limit', (t) => {
  const f = fixture(t, { maxAttempts: 3 });
  const inbox = f.open();
  inbox.enqueue(event());
  const first = claimed(inbox);
  assert.equal(first.attempts, 1);
  assert.equal(inbox.fail(first, 'provider_unavailable', true), true);
  assert.equal(inbox.claim('fake-client-a'), null);
  f.advance(4_999);
  assert.equal(inbox.claim('fake-client-a'), null);
  f.advance(1);
  const second = claimed(inbox);
  assert.equal(second.attempts, 2);
  assert.equal(inbox.fail(second, 'provider_unavailable', true), true);
  f.advance(9_999);
  assert.equal(inbox.claim('fake-client-a'), null);
  f.advance(1);
  const third = claimed(inbox);
  assert.equal(third.attempts, 3);
  assert.equal(inbox.fail(third, 'provider_unavailable', true), true);
  f.advance(1_000_000);
  assert.equal(inbox.claim('fake-client-a'), null);
  assert.deepEqual(inbox.stats('fake-client-a'), { pending: 0, processing: 0, completed: 0, dead: 1 });
  assert.equal(inbox.enqueue(event()), 'duplicate');
  assert.equal(inbox.claim('fake-client-a'), null);
});

test('default maximum is five attempts and exponential backoff has a finite upper bound', (t) => {
  const f = fixture(t);
  const inbox = f.open();
  inbox.enqueue(event());
  for (let attempt = 1; attempt <= 5; attempt += 1) {
    const job = claimed(inbox);
    assert.equal(job.attempts, attempt);
    assert.equal(inbox.fail(job, 'processing_failed', true), true);
    f.advance(300_000);
  }
  assert.equal(inbox.claim('fake-client-a'), null);
  assert.equal(inbox.stats('fake-client-a').dead, 1);
  const extended = fixture(t, { maxAttempts: 10 });
  const longRetry = extended.open();
  longRetry.enqueue(event());
  for (let attempt = 1; attempt <= 8; attempt += 1) {
    const job = claimed(longRetry);
    assert.equal(longRetry.fail(job, 'processing_failed', true), true);
    extended.advance(300_000);
  }
  assert.equal(claimed(longRetry).attempts, 9);
});

test('terminal failures become dead immediately and explicit retry resets only dead events', (t) => {
  const f = fixture(t);
  const inbox = f.open();
  inbox.enqueue(event());
  assert.equal(inbox.retryDead('fake-client-a', 'fake-event-a'), false);
  const first = claimed(inbox);
  assert.equal(inbox.retryDead('fake-client-a', 'fake-event-a'), false);
  assert.equal(inbox.fail(first, 'provider_not_found', false), true);
  assert.equal(inbox.retryDead('fake-client-b', 'fake-event-a'), false);
  assert.equal(inbox.retryDead('fake-client-a', 'fake-event-a'), true);
  const retried = claimed(inbox);
  assert.equal(retried.attempts, 1);
  assert.notEqual(retried.leaseToken, first.leaseToken);
  assert.equal(inbox.complete(first, observation()), false);
  assert.equal(inbox.complete(retried, observation()), true);
  assert.equal(inbox.retryDead('fake-client-a', 'fake-event-a'), false);
  assert.equal(inbox.retryDead('fake-client-a', 'missing'), false);
});

test('projection and completed state commit atomically, rolling back together on write failure', (t) => {
  const f = fixture(t);
  const inbox = f.open();
  inbox.enqueue(event());
  const job = claimed(inbox);
  const sabotage = new DatabaseSync(f.path);
  try {
    sabotage.exec(`CREATE TRIGGER reject_completion BEFORE UPDATE ON webhook_events
      WHEN NEW.state = 'completed' BEGIN SELECT RAISE(ABORT, 'fake test rejection'); END;`);
    assert.throws(() => inbox.complete(job, observation()), /fake test rejection/);
    assert.equal(inbox.getObservation('fake-client-a', 'fake-item-a'), null);
    assert.equal(inbox.stats('fake-client-a').processing, 1);
    sabotage.exec('DROP TRIGGER reject_completion');
    assert.equal(inbox.complete(job, observation()), true);
  } finally { sabotage.close(); }
});

test('client scopes isolate event keys, active item leases, statistics, and observations', (t) => {
  const f = fixture(t);
  const first = f.open();
  const second = f.open();
  assert.equal(first.enqueue(event()), 'inserted');
  assert.equal(first.enqueue(event({ clientId: 'fake-client-b' })), 'inserted');
  const a = claimed(first);
  const b = claimed(second, 'fake-client-b');
  assert.equal(second.complete({ ...a, clientId: 'fake-client-b' }, observation()), false);
  assert.equal(first.complete(a, observation()), true);
  assert.equal(second.getObservation('fake-client-b', 'fake-item-a'), null);
  assert.equal(second.complete(b, observation({ status: 'LOGIN_ERROR', errorCode: 'INVALID_CREDENTIALS' })), true);
  assert.equal(first.getObservation('fake-client-a', 'fake-item-a')?.status, 'UPDATED');
  assert.equal(first.getObservation('fake-client-b', 'fake-item-a')?.status, 'LOGIN_ERROR');
  assert.deepEqual(first.stats('unknown-client'), { pending: 0, processing: 0, completed: 0, dead: 0 });
  assert.equal(first.claim('unknown-client'), null);
});

test('out-of-order provider versions complete their events without downgrading the current projection', (t) => {
  const f = fixture(t);
  const inbox = f.open();
  const latest = observation();
  inbox.enqueue(event());
  assert.equal(inbox.complete(claimed(inbox), latest), true);
  const versions = [
    observation({ status: 'ERROR', providerUpdatedAt: '2026-11-12T12:00:00.000Z', observedAt: latest.observedAt + 1 }),
    observation({ status: 'ERROR', providerUpdatedAt: null, observedAt: latest.observedAt + 2 }),
    observation({ status: 'ERROR', observedAt: latest.observedAt - 1 }),
  ];
  for (let index = 0; index < versions.length; index += 1) {
    inbox.enqueue(event({ eventId: `fake-old-event-${index}` }));
    assert.equal(inbox.complete(claimed(inbox), versions[index]), true);
    assert.deepEqual(inbox.getObservation('fake-client-a', 'fake-item-a'), latest);
  }
  const newer = observation({ status: 'UPDATING', providerUpdatedAt: '2026-11-14T12:00:00.000Z', observedAt: latest.observedAt + 3 });
  inbox.enqueue(event({ eventId: 'fake-newer-event' }));
  assert.equal(inbox.complete(claimed(inbox), newer), true);
  assert.deepEqual(inbox.getObservation('fake-client-a', 'fake-item-a'), newer);
  assert.equal(inbox.stats('fake-client-a').completed, 5);
});

test('only allowlisted observation fields are stored, and malformed projections and error text are rejected', (t) => {
  const f = fixture(t);
  const inbox = f.open();
  inbox.enqueue({ ...event(), payload: 'fake-sensitive-payload', clientUserId: 'fake-sensitive-owner' } as ItemEvent);
  const job = claimed(inbox);
  for (const malformed of [
    observation({ id: 'different-item' }), observation({ status: 'contains raw error text' }),
    observation({ status: 'A'.repeat(81) }), observation({ executionStatus: 'lowercase' }),
    observation({ errorCode: 'A'.repeat(101) }), observation({ providerUpdatedAt: 'not-a-date' }),
    observation({ observedAt: Number.NaN }),
  ]) assert.equal(inbox.complete(job, malformed), false);
  assert.throws(() => inbox.fail(job, 'fake-sensitive-error-text' as never, true), /Invalid failure code/);
  assert.equal(inbox.getObservation('fake-client-a', 'fake-item-a'), null);
  assert.equal(inbox.complete(job, {
    ...observation(), fullItem: 'fake-sensitive-provider-item', error: 'fake-sensitive-error-text',
  } as ItemObservation), true);
  assert.deepEqual(inbox.getObservation('fake-client-a', 'fake-item-a'), observation());
  inbox.close();
  const persisted = readFileSync(f.path).toString('latin1');
  for (const sentinel of ['fake-sensitive-payload', 'fake-sensitive-owner', 'fake-sensitive-provider-item', 'fake-sensitive-error-text']) {
    assert.equal(persisted.includes(sentinel), false);
  }
});

test('fenced job fields cannot be changed to complete another event or another item', (t) => {
  const f = fixture(t);
  const inbox = f.open();
  inbox.enqueue(event());
  const job = claimed(inbox);
  assert.equal(inbox.complete({ ...job, itemId: 'fake-other-item' }, observation({ id: 'fake-other-item' })), false);
  assert.equal(inbox.complete({ ...job, event: 'item/error' }, observation()), false);
  assert.equal(inbox.complete({ ...job, attempts: job.attempts + 1 }, observation()), false);
  assert.equal(inbox.complete({ ...job, leaseToken: 'fake-token' }, observation()), false);
  assert.equal(inbox.complete(job, observation()), true);
  assert.equal(inbox.complete(job, observation()), false);
  assert.equal(inbox.fail(job, 'processing_failed', false), false);
});

test('database lock contention times out within the configured bound and leaves no partial claim', (t) => {
  const f = fixture(t, { busyTimeoutMs: 30 });
  const inbox = f.open();
  inbox.enqueue(event());
  const blocker = new DatabaseSync(f.path);
  try {
    blocker.exec('BEGIN IMMEDIATE');
    const started = performance.now();
    assert.throws(() => inbox.claim('fake-client-a'), /locked|busy/);
    const elapsed = performance.now() - started;
    assert(elapsed >= 20, `lock timeout returned too early: ${elapsed}ms`);
    assert(elapsed < 1_000, `lock timeout exceeded its bound: ${elapsed}ms`);
    blocker.exec('ROLLBACK');
    assert.equal(claimed(inbox).attempts, 1);
  } finally { blocker.close(); }
});

test('in-memory inboxes are supported for isolated tests and invalid options fail early', () => {
  const inbox = new SqliteWebhookInbox(':memory:', { now: () => 0 });
  try {
    assert.equal(inbox.enqueue(event()), 'inserted');
    assert.equal(claimed(inbox).attempts, 1);
    assert.throws(() => inbox.enqueue(event({ eventId: '' })), /Invalid item event/);
  } finally { inbox.close(); }
  for (const options of [{ leaseMs: 0 }, { maxAttempts: 0 }, { busyTimeoutMs: -1 }]) {
    assert.throws(() => new SqliteWebhookInbox(':memory:', options), /Invalid/);
  }
});
