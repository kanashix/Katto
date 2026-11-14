import assert from 'node:assert/strict';
import { test } from 'node:test';
import { processOneWebhook } from '../lib/pluggy-webhook-worker';
import type { ClaimedItemEvent, FailureCode, ItemObservation } from '../lib/webhook-types';

const CLIENT_ID = 'abcdefab-1234-4321-9876-0123456789ab';
const ITEM_ID = '12345678-abcd-4321-9876-0123456789ab';
const NOW = 1_799_665_200_000;
const job: ClaimedItemEvent = {
  clientId: CLIENT_ID,
  eventId: 'fedcbafe-1234-4321-9876-0123456789ab',
  itemId: ITEM_ID,
  event: 'item/created',
  attempts: 1,
  leaseToken: 'synthetic-lease-token',
};

function providerItem(overrides: Record<string, unknown> = {}) {
  return {
    id: ITEM_ID,
    status: 'UPDATED',
    executionStatus: 'SUCCESS',
    updatedAt: '2026-11-13T15:00:00.000Z',
    error: null,
    ...overrides,
  };
}

function fixture(overrides: Partial<Parameters<typeof processOneWebhook>[0]> = {}) {
  const fetched: string[] = [];
  const claimed: string[] = [];
  const completed: { job: ClaimedItemEvent; observation: ItemObservation }[] = [];
  const failures: { job: ClaimedItemEvent; code: FailureCode; retryable: boolean }[] = [];
  const inbox = {
    claim(clientId: string): ClaimedItemEvent | null { claimed.push(clientId); return job; },
    complete(actual: ClaimedItemEvent, observation: ItemObservation) {
      completed.push({ job: actual, observation });
      return true;
    },
    fail(actual: ClaimedItemEvent, code: FailureCode, retryable: boolean) {
      failures.push({ job: actual, code, retryable });
      return true;
    },
  };
  const dependencies = {
    inbox,
    client: { async fetchItem(id: string) { fetched.push(id); return providerItem(); } },
    clientId: CLIENT_ID,
    now: () => NOW,
    ...overrides,
  };
  return { dependencies, inbox, fetched, claimed, completed, failures };
}

test('an idle worker claims only the configured application and never fetches provider data', async () => {
  const state = fixture();
  state.inbox.claim = (clientId) => { state.claimed.push(clientId); return null; };
  assert.equal(await processOneWebhook(state.dependencies), 'idle');
  assert.deepEqual(state.claimed, [CLIENT_ID]);
  assert.deepEqual(state.fetched, []);
  assert.deepEqual(state.completed, []);
  assert.deepEqual(state.failures, []);
});

test('all supported lifecycle events refetch the current Item before committing a projection', async () => {
  for (const event of ['item/created', 'item/updated', 'item/error'] as const) {
    const order: string[] = [];
    const currentJob = { ...job, event };
    const state = fixture({ client: { async fetchItem(id) {
      order.push('fetch');
      assert.equal(id, ITEM_ID);
      return providerItem();
    } } });
    state.inbox.claim = (clientId) => { order.push('claim'); assert.equal(clientId, CLIENT_ID); return currentJob; };
    const complete = state.inbox.complete;
    state.inbox.complete = (actual, observation) => { order.push('complete'); return complete(actual, observation); };
    assert.equal(await processOneWebhook(state.dependencies), 'completed');
    assert.deepEqual(order, ['claim', 'fetch', 'complete']);
    assert.deepEqual(state.completed, [{ job: currentJob, observation: {
      id: ITEM_ID, status: 'UPDATED', executionStatus: 'SUCCESS', errorCode: null,
      providerUpdatedAt: '2026-11-13T15:00:00.000Z', observedAt: NOW,
    } }]);
    assert.deepEqual(state.failures, []);
  }
});

test('an Item business error completes successfully and preserves only its bounded code', async () => {
  const state = fixture({ client: { async fetchItem() {
    return providerItem({
      status: 'LOGIN_ERROR', executionStatus: 'INVALID_CREDENTIALS',
      error: { code: 'USER_AUTHORIZATION_PENDING', message: 'synthetic-private-bank-detail', parameter: 'password' },
      clientUserId: 'unverified-user-reference',
      credentials: { password: 'synthetic-password' },
      accounts: [{ balance: 999 }],
    });
  } } });
  state.inbox.claim = () => ({ ...job, event: 'item/error' });
  assert.equal(await processOneWebhook(state.dependencies), 'completed');
  assert.deepEqual(state.completed[0].observation, {
    id: ITEM_ID, status: 'LOGIN_ERROR', executionStatus: 'INVALID_CREDENTIALS',
    errorCode: 'USER_AUTHORIZATION_PENDING', providerUpdatedAt: '2026-11-13T15:00:00.000Z', observedAt: NOW,
  });
  assert.deepEqual(state.failures, []);
  const stored = JSON.stringify(state.completed);
  for (const privateField of ['synthetic-private-bank-detail', 'password', 'clientUserId', 'balance', 'accounts']) {
    assert(!stored.includes(privateField));
  }
});

test('SDK Date timestamps and offset ISO timestamps normalize to UTC', async () => {
  for (const updatedAt of [new Date('2026-11-13T15:00:00Z'), '2026-11-13T12:00:00-03:00']) {
    const state = fixture({ client: { async fetchItem() { return providerItem({ updatedAt }); } } });
    assert.equal(await processOneWebhook(state.dependencies), 'completed');
    assert.equal(state.completed[0].observation.providerUpdatedAt, '2026-11-13T15:00:00.000Z');
  }
});

test('optional provider fields normalize to null without manufacturing ownership', async () => {
  for (const missing of [undefined, null]) {
    const state = fixture({ client: { async fetchItem() {
      return providerItem({ id: ITEM_ID.toUpperCase(), updatedAt: missing, executionStatus: missing, error: missing });
    } } });
    assert.equal(await processOneWebhook(state.dependencies), 'completed');
    assert.deepEqual(state.completed[0].observation, {
      id: ITEM_ID, status: 'UPDATED', executionStatus: null, errorCode: null, providerUpdatedAt: null, observedAt: NOW,
    });
  }
});

test('invalid provider shapes and fields become retryable failures without a projection', async () => {
  const invalid: unknown[] = [
    null, [], 'raw-provider-output', 123,
    providerItem({ id: 'ffffffff-abcd-4321-9876-0123456789ab' }), providerItem({ id: undefined }),
    providerItem({ status: undefined }), providerItem({ status: 'updated' }), providerItem({ status: '' }),
    providerItem({ status: 'X'.repeat(81) }), providerItem({ executionStatus: 4 }),
    providerItem({ executionStatus: 'SUCCESS WITH DETAIL' }), providerItem({ error: 'raw-error-text' }),
    providerItem({ error: { message: 'synthetic-private-message' } }), providerItem({ error: { code: 17 } }),
    providerItem({ error: { code: 'X'.repeat(101) } }), providerItem({ error: { code: 'unsafe message' } }),
    providerItem({ updatedAt: new Date('invalid') }), providerItem({ updatedAt: 0 }),
    providerItem({ updatedAt: 'not-a-date' }), providerItem({ updatedAt: 'January 1, 2026' }),
  ];
  for (const value of invalid) {
    const state = fixture({ client: { async fetchItem() { return value; } } });
    assert.equal(await processOneWebhook(state.dependencies), 'failed');
    assert.deepEqual(state.completed, []);
    assert.deepEqual(state.failures, [{ job, code: 'invalid_provider_response', retryable: true }]);
  }
});

test('a provider 404 is terminal and stores no raw exception details', async () => {
  for (const error of [{ statusCode: 404, message: 'synthetic-sensitive-body' },
    { response: { statusCode: 404, body: 'synthetic-sensitive-body' } }]) {
    const state = fixture({ client: { async fetchItem() { throw error; } } });
    assert.equal(await processOneWebhook(state.dependencies), 'failed');
    assert.deepEqual(state.completed, []);
    assert.deepEqual(state.failures, [{ job, code: 'provider_not_found', retryable: false }]);
    assert(!JSON.stringify(state.failures).includes('synthetic-sensitive-body'));
  }
});

test('network, SDK and synchronous exceptions become sanitized retryable failures', async () => {
  for (const error of [new Error('CLIENT_SECRET=synthetic-private-value; stack'),
    { response: { statusCode: 500, body: 'synthetic-private-value' } }, null, 'synthetic-private-value']) {
    const state = fixture({ client: { fetchItem() { throw error; } } });
    assert.equal(await processOneWebhook(state.dependencies), 'failed');
    assert.deepEqual(state.completed, []);
    assert.deepEqual(state.failures, [{ job, code: 'provider_unavailable', retryable: true }]);
    assert(!JSON.stringify(state.failures).includes('synthetic-private-value'));
  }
});

test('an unfinished SDK request has a bounded deadline and late success cannot update storage', async () => {
  let resolve: (value: unknown) => void = () => { throw new Error('not initialized'); };
  const provider = new Promise<unknown>((done) => { resolve = done; });
  const state = fixture({ client: { fetchItem: () => provider }, timeoutMs: 10 });
  const started = performance.now();
  assert.equal(await processOneWebhook(state.dependencies), 'failed');
  assert(performance.now() - started < 1_000);
  assert.deepEqual(state.failures, [{ job, code: 'provider_unavailable', retryable: true }]);
  resolve(providerItem());
  await provider;
  await new Promise<void>((done) => setImmediate(done));
  assert.deepEqual(state.completed, []);
  assert.equal(state.failures.length, 1);
});

test('completion rejected by the lease fence cannot fall back to failure or another write', async () => {
  const state = fixture();
  state.inbox.complete = () => false;
  assert.equal(await processOneWebhook(state.dependencies), 'lease-lost');
  assert.deepEqual(state.failures, []);
});

test('failure rejected by the lease fence reports lease loss', async () => {
  const state = fixture({ client: { async fetchItem() { throw new Error('provider unavailable'); } } });
  state.inbox.fail = () => false;
  assert.equal(await processOneWebhook(state.dependencies), 'lease-lost');
  assert.deepEqual(state.completed, []);
});

test('storage failure while completing preserves the lease for recovery instead of becoming an SDK failure', async () => {
  const state = fixture();
  const unavailable = new Error('synthetic-storage-unavailable');
  state.inbox.complete = () => { throw unavailable; };
  await assert.rejects(() => processOneWebhook(state.dependencies), (error: unknown) => error === unavailable);
  assert.deepEqual(state.failures, []);
});

test('storage failure while claiming never contacts the provider', async () => {
  const state = fixture();
  const unavailable = new Error('synthetic-storage-unavailable');
  state.inbox.claim = () => { throw unavailable; };
  await assert.rejects(() => processOneWebhook(state.dependencies), (error: unknown) => error === unavailable);
  assert.deepEqual(state.fetched, []);
  assert.deepEqual(state.completed, []);
  assert.deepEqual(state.failures, []);
});
