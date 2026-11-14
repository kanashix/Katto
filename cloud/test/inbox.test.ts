import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { DatabaseSync, type SQLInputValue } from 'node:sqlite';
import { test, type TestContext } from 'node:test';
import { URL as NodeURL } from 'node:url';
import type { ClaimedItemEvent, ItemEvent, ItemObservation } from '../../server/lib/webhook-types';
import { D1WebhookInbox } from '../src/inbox';

/** Execute the adapter's actual SQL; only D1's async transport and batch transaction are emulated. */
class SQLiteD1Statement {
  constructor(readonly db: DatabaseSync, readonly query: string, readonly parameters: SQLInputValue[] = []) {}

  bind(...parameters: SQLInputValue[]): SQLiteD1Statement {
    return new SQLiteD1Statement(this.db, this.query, parameters);
  }

  execute<T>(): D1Result<T> {
    const statement = this.db.prepare(this.query);
    let results: T[] = [];
    let changes = 0;
    if (statement.columns().length > 0) {
      results = statement.all(...this.parameters) as T[];
      if (!/^\s*(SELECT|PRAGMA|EXPLAIN)\b/i.test(this.query)) {
        changes = Number(this.db.prepare('SELECT changes() AS count').get()?.count);
      }
    } else {
      changes = Number(statement.run(...this.parameters).changes);
    }
    return { success: true, results, meta: { changes } } as D1Result<T>;
  }

  async first<T>(column?: string): Promise<T | null> {
    const row = this.db.prepare(this.query).get(...this.parameters);
    return row ? (column === undefined ? row : row[column]) as T : null;
  }

  async all<T>(): Promise<D1Result<T>> { return this.execute<T>(); }
  async run<T>(): Promise<D1Result<T>> { return this.execute<T>(); }
}

class SQLiteD1Database {
  constructor(readonly sqlite: DatabaseSync) {}
  prepare(query: string): SQLiteD1Statement { return new SQLiteD1Statement(this.sqlite, query); }
  async batch<T>(statements: SQLiteD1Statement[]): Promise<Array<D1Result<T>>> {
    this.sqlite.exec('BEGIN IMMEDIATE');
    try {
      const results = statements.map((statement) => statement.execute<T>());
      this.sqlite.exec('COMMIT');
      return results;
    } catch (error) {
      this.sqlite.exec('ROLLBACK');
      throw error;
    }
  }
}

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

function fixture(t: TestContext) {
  const sqlite = new DatabaseSync(':memory:');
  sqlite.exec(readFileSync(new NodeURL('../migrations/0001_inbox.sql', import.meta.url), 'utf8'));
  t.after(() => sqlite.close());
  let time = 1_800_000_000_000;
  const db = new SQLiteD1Database(sqlite) as unknown as D1Database;
  const open = () => new D1WebhookInbox(db, () => time);
  const row = (clientId = 'fake-client-a', eventId = 'fake-event-a') => sqlite.prepare(
    'SELECT * FROM webhook_events WHERE client_id = ? AND event_id = ?',
  ).get(clientId, eventId);
  const storedObservation = (clientId = 'fake-client-a', itemId = 'fake-item-a') => {
    const row = sqlite.prepare('SELECT * FROM item_observations WHERE client_id = ? AND item_id = ?').get(clientId, itemId);
    return row ? {
      id: row.item_id, status: row.status, executionStatus: row.execution_status,
      errorCode: row.error_code, providerUpdatedAt: row.provider_updated_at, observedAt: row.observed_at,
    } : null;
  };
  return { sqlite, db, open, row, storedObservation, now: () => time, advance: (milliseconds: number) => { time += milliseconds; } };
}

async function claim(inbox: D1WebhookInbox, eventId = 'fake-event-a', clientId = 'fake-client-a'): Promise<ClaimedItemEvent> {
  const result = await inbox.claim(clientId, eventId);
  assert(result, 'expected a claimable event');
  return result;
}

test('durable event data and observations survive creating a new adapter', async (t) => {
  const f = fixture(t);
  assert.equal(await f.open().enqueue(event()), 'inserted');
  const next = f.open();
  assert.deepEqual(await next.due('fake-client-a'), [{ clientId: 'fake-client-a', eventId: 'fake-event-a' }]);
  assert.equal(await next.complete(await claim(next), observation()), true);
  assert.equal(f.row()?.state, 'completed');
  assert.deepEqual(f.storedObservation(), observation());
  assert.deepEqual(await f.open().due('fake-client-a'), []);
  assert.equal(await f.open().claim('fake-client-a', 'fake-event-a'), null);
});

test('event keys are immutable across concurrent duplicate deliveries and collisions', async (t) => {
  const f = fixture(t);
  const a = f.open();
  const b = f.open();
  assert.deepEqual(await Promise.all([a.enqueue(event()), b.enqueue(event())]), ['inserted', 'duplicate']);
  assert.equal(await b.enqueue(event({ itemId: 'fake-other-item' })), 'conflict');
  assert.equal(await b.enqueue(event({ event: 'item/error' })), 'conflict');
  const job = await claim(a);
  assert.equal(job.itemId, 'fake-item-a');
  assert.equal(job.event, 'item/updated');
  assert.equal(await b.enqueue(event()), 'duplicate');
  assert.equal(await a.complete(job, observation()), true);
  assert.equal(await b.enqueue(event()), 'duplicate');
  assert.equal(f.row()?.state, 'completed');
});

test('duplicate wake-ups cannot claim one event twice or lease the same item concurrently', async (t) => {
  const f = fixture(t);
  const a = f.open();
  const b = f.open();
  await a.enqueue(event());
  await a.enqueue(event({ eventId: 'fake-event-b' }));
  await a.enqueue(event({ eventId: 'fake-event-c', itemId: 'fake-item-b' }));
  const claims = await Promise.all([a.claim('fake-client-a', 'fake-event-a'), b.claim('fake-client-a', 'fake-event-a')]);
  assert.equal(claims.filter(Boolean).length, 1);
  assert.equal(await b.claim('fake-client-a', 'fake-event-b'), null);
  assert.deepEqual(await a.due('fake-client-a'), [{ clientId: 'fake-client-a', eventId: 'fake-event-c' }]);
  const otherItem = await claim(b, 'fake-event-c');
  assert.notEqual(otherItem.leaseToken, claims[0]?.leaseToken);
  assert.equal(await a.complete(claims.find(Boolean)!, observation()), true);
  assert.equal((await claim(b, 'fake-event-b')).attempts, 1);
});

test('client scopes isolate event keys, item locks, projections, and recovered leases', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  await inbox.enqueue(event());
  await inbox.enqueue(event({ clientId: 'fake-client-b' }));
  const a = await claim(inbox);
  const b = await claim(inbox, 'fake-event-a', 'fake-client-b');
  assert.equal(await inbox.complete({ ...a, clientId: 'fake-client-b' }, observation()), false);
  assert.equal(await inbox.complete(a, observation()), true);
  assert.equal(f.storedObservation('fake-client-b'), null);
  assert.equal(await inbox.complete(b, observation({ status: 'LOGIN_ERROR', errorCode: 'INVALID_CREDENTIALS' })), true);
  assert.equal(f.storedObservation()?.status, 'UPDATED');
  assert.equal(f.storedObservation('fake-client-b')?.status, 'LOGIN_ERROR');
  assert.deepEqual(await inbox.due('unknown-client'), []);
  assert.equal(await inbox.claim('unknown-client', 'fake-event-a'), null);
});

test('expired leases fence late completion/failure and are recovered with a new token', async (t) => {
  const f = fixture(t);
  const first = f.open();
  const second = f.open();
  await first.enqueue(event());
  const original = await claim(first);
  f.advance(120_000);
  assert.equal(await first.complete(original, observation()), false);
  assert.equal(await first.fail(original, 'provider_unavailable', true), false);
  assert.equal(f.storedObservation(), null);
  const recovered = await claim(second);
  assert.equal(recovered.attempts, 2);
  assert.notEqual(recovered.leaseToken, original.leaseToken);
  assert.equal(await first.complete(original, observation({ status: 'ERROR' })), false);
  assert.equal(await first.fail(original, 'processing_failed', false), false);
  assert.equal(await second.complete(recovered, observation()), true);
  assert.equal(f.storedObservation()?.status, 'UPDATED');
});

test('due recovers crashes and turns the fifth expired lease dead without blocking later events', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  await inbox.enqueue(event());
  for (let attempt = 1; attempt <= 5; attempt += 1) {
    const job = await claim(inbox);
    assert.equal(job.attempts, attempt);
    f.advance(120_000);
    const due = await inbox.due('fake-client-a');
    assert.equal(due.length, attempt === 5 ? 0 : 1);
  }
  assert.equal(f.row()?.state, 'dead');
  assert.equal(f.row()?.failure_code, 'processing_failed');
  assert.equal(await inbox.enqueue(event()), 'duplicate');
  assert.equal(await inbox.claim('fake-client-a', 'fake-event-a'), null);
  await inbox.enqueue(event({ eventId: 'fake-next-event' }));
  assert.equal((await claim(inbox, 'fake-next-event')).attempts, 1);
});

test('retryable failures back off by 5/10/20/40 seconds and stop at five attempts', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  await inbox.enqueue(event());
  for (let attempt = 1; attempt <= 5; attempt += 1) {
    const job = await claim(inbox);
    assert.equal(job.attempts, attempt);
    assert.equal(await inbox.fail(job, 'provider_unavailable', true), true);
    assert.equal(await inbox.fail(job, 'processing_failed', false), false);
    if (attempt < 5) {
      const backoff = 5_000 * 2 ** (attempt - 1);
      assert.equal(f.row()?.available_at, f.now() + backoff);
      f.advance(backoff - 1);
      assert.equal(await inbox.claim('fake-client-a', 'fake-event-a'), null);
      assert.deepEqual(await inbox.due('fake-client-a'), []);
      f.advance(1);
      assert.equal((await inbox.due('fake-client-a')).length, 1);
    }
  }
  f.advance(1_000_000);
  assert.equal(f.row()?.state, 'dead');
  assert.equal(await inbox.claim('fake-client-a', 'fake-event-a'), null);
  assert.deepEqual(await inbox.due('fake-client-a'), []);
});

test('terminal failures become dead immediately and redelivery does not revive them', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  await inbox.enqueue(event());
  const job = await claim(inbox);
  assert.equal(await inbox.fail(job, 'provider_not_found', false), true);
  assert.equal(f.row()?.state, 'dead');
  assert.equal(f.row()?.failure_code, 'provider_not_found');
  assert.equal(await inbox.enqueue(event()), 'duplicate');
  assert.equal(await inbox.claim('fake-client-a', 'fake-event-a'), null);
});

test('projection and completion commit atomically and roll back together on write rejection', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  await inbox.enqueue(event());
  const job = await claim(inbox);
  f.sqlite.exec(`CREATE TRIGGER reject_completion BEFORE UPDATE ON webhook_events
    WHEN NEW.state = 'completed' BEGIN SELECT RAISE(ABORT, 'fake test rejection'); END;`);
  await assert.rejects(inbox.complete(job, observation()), /fake test rejection/);
  assert.equal(f.storedObservation(), null);
  assert.equal(f.row()?.state, 'processing');
  f.sqlite.exec('DROP TRIGGER reject_completion');
  assert.equal(await inbox.complete(job, observation()), true);
  assert.equal(f.row()?.state, 'completed');
});

test('provider versions cannot be downgraded by late or undated events', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  const latest = observation();
  await inbox.enqueue(event());
  assert.equal(await inbox.complete(await claim(inbox), latest), true);
  const stale = [
    observation({ status: 'ERROR', providerUpdatedAt: '2026-11-12T12:00:00.000Z', observedAt: latest.observedAt + 1 }),
    observation({ status: 'ERROR', providerUpdatedAt: null, observedAt: latest.observedAt + 2 }),
    observation({ status: 'ERROR', observedAt: latest.observedAt - 1 }),
  ];
  for (let index = 0; index < stale.length; index += 1) {
    const eventId = `fake-stale-${index}`;
    await inbox.enqueue(event({ eventId }));
    assert.equal(await inbox.complete(await claim(inbox, eventId), stale[index]), true);
    assert.equal(f.row('fake-client-a', eventId)?.state, 'completed');
    assert.deepEqual(f.storedObservation(), latest);
  }
  await inbox.enqueue(event({ eventId: 'fake-next-version' }));
  const newer = observation({ status: 'UPDATING', providerUpdatedAt: '2026-11-14T12:00:00.000Z' });
  assert.equal(await inbox.complete(await claim(inbox, 'fake-next-version'), newer), true);
  assert.deepEqual(f.storedObservation(), newer);
});

test('undated projections use observation order until a dated version becomes available', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  const first = observation({ providerUpdatedAt: null });
  await inbox.enqueue(event());
  assert.equal(await inbox.complete(await claim(inbox), first), true);
  await inbox.enqueue(event({ eventId: 'fake-older-observation' }));
  assert.equal(await inbox.complete(await claim(inbox, 'fake-older-observation'), observation({
    status: 'ERROR', providerUpdatedAt: null, observedAt: first.observedAt - 1,
  })), true);
  assert.deepEqual(f.storedObservation(), first);
  await inbox.enqueue(event({ eventId: 'fake-canonical-timestamp' }));
  assert.equal(await inbox.complete(await claim(inbox, 'fake-canonical-timestamp'), observation({
    providerUpdatedAt: '2026-11-13T09:00:00-03:00', observedAt: first.observedAt - 2,
  })), true);
  assert.equal(f.storedObservation()?.providerUpdatedAt, '2026-11-13T12:00:00.000Z');
});

test('lease fields fence both projection and completion against altered jobs', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  await inbox.enqueue(event());
  const job = await claim(inbox);
  for (const changed of [
    { ...job, clientId: 'fake-client-b' }, { ...job, eventId: 'fake-other-event' },
    { ...job, itemId: 'fake-other-item' }, { ...job, event: 'item/error' as const },
    { ...job, attempts: job.attempts + 1 }, { ...job, leaseToken: 'fake-token' },
  ]) {
    assert.equal(await inbox.complete(changed, observation({ id: changed.itemId })), false);
    assert.equal(await inbox.fail(changed, 'processing_failed', true), false);
    assert.equal(f.storedObservation(), null);
    assert.equal(f.row()?.state, 'processing');
  }
  assert.equal(await inbox.complete(job, observation()), true);
  assert.equal(await inbox.complete(job, observation()), false);
  assert.equal(await inbox.fail(job, 'processing_failed', false), false);
});

test('only allowlisted lifecycle fields persist and malformed projections do not consume a lease', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  await inbox.enqueue({ ...event(), payload: 'fake-sensitive-payload' } as ItemEvent);
  const job = await claim(inbox);
  for (const malformed of [
    observation({ id: 'wrong-item' }), observation({ status: 'raw error text' }),
    observation({ status: 'A'.repeat(81) }), observation({ executionStatus: 'lowercase' }),
    observation({ errorCode: 'A'.repeat(101) }), observation({ providerUpdatedAt: 'not-a-date' }),
    observation({ observedAt: Number.NaN }), observation({ observedAt: -1 }),
    observation({ executionStatus: undefined as never }), observation({ status: undefined as never }),
  ]) assert.equal(await inbox.complete(job, malformed), false);
  await assert.rejects(inbox.fail(job, 'fake-sensitive-error-text' as never, true), /Invalid failure code/);
  assert.equal(f.storedObservation(), null);
  assert.equal(f.row()?.state, 'processing');
  assert.equal(await inbox.complete(job, {
    ...observation(), fullItem: 'fake-sensitive-provider-item', error: 'fake-sensitive-error-text',
  } as ItemObservation), true);
  const stored = JSON.stringify([
    f.sqlite.prepare('SELECT * FROM webhook_events').all(),
    f.sqlite.prepare('SELECT * FROM item_observations').all(),
  ]);
  for (const sentinel of ['fake-sensitive-payload', 'fake-sensitive-provider-item', 'fake-sensitive-error-text']) {
    assert.equal(stored.includes(sentinel), false);
  }
});

test('due respects order and limits, recovers only its client and reaps exhausted pending rows', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  await inbox.enqueue(event());
  await inbox.enqueue(event({ eventId: 'fake-event-b', itemId: 'fake-item-b' }));
  await inbox.enqueue(event({ clientId: 'fake-client-b' }));
  await claim(inbox, 'fake-event-a', 'fake-client-b');
  f.advance(120_000);
  assert.deepEqual(await inbox.due('fake-client-a', 1), [{ clientId: 'fake-client-a', eventId: 'fake-event-a' }]);
  assert.equal(f.row('fake-client-b')?.state, 'processing');
  f.sqlite.prepare("UPDATE webhook_events SET attempts = 5 WHERE client_id = 'fake-client-a' AND event_id = 'fake-event-a'").run();
  assert.deepEqual(await inbox.due('fake-client-a'), [{ clientId: 'fake-client-a', eventId: 'fake-event-b' }]);
  assert.equal(f.row()?.state, 'dead');
  assert.equal((await inbox.due('fake-client-b')).length, 1);
  assert.equal(f.row('fake-client-b')?.state, 'pending');
});

test('invalid event keys, due limits and clocks fail before writing', async (t) => {
  const f = fixture(t);
  const inbox = f.open();
  for (const invalid of [event({ clientId: '' }), event({ eventId: ' leading' }), event({ itemId: 'x'.repeat(257) }), event({ event: 'unknown' as never })]) {
    await assert.rejects(inbox.enqueue(invalid), /Invalid item event/);
  }
  await assert.rejects(inbox.claim('', 'fake-event-a'), /Invalid event key/);
  await assert.rejects(inbox.due(''), /Invalid client id/);
  for (const limit of [0, -1, 1.5, 101, Number.NaN]) await assert.rejects(inbox.due('fake-client-a', limit), /Invalid due limit/);
  const badClock = new D1WebhookInbox(f.db, () => Number.NaN);
  await assert.rejects(badClock.enqueue(event()), /Invalid clock/);
  assert.equal(f.sqlite.prepare('SELECT COUNT(*) AS count FROM webhook_events').get()?.count, 0);
});
