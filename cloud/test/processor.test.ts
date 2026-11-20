import assert from 'node:assert/strict';
import { test } from 'node:test';
import type { ClaimedItemEvent, FailureCode, ItemObservation } from '../../server/lib/webhook-types';
import { processWebhookSignal, type PluggyReader, type WebhookProcessorInbox } from '../src/processor';
import { ProviderError } from '../src/provider';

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
const signal = { clientId: job.clientId, eventId: job.eventId };

function providerItem(overrides: Record<string, unknown> = {}) {
  return { id: ITEM_ID, status: 'UPDATED', executionStatus: 'SUCCESS', updatedAt: '2026-11-13T15:00:00Z', error: null, ...overrides };
}

function fixture() {
  const fetched: string[] = [];
  const claimed: [string, string][] = [];
  const completed: { job: ClaimedItemEvent; observation: ItemObservation }[] = [];
  const failures: { job: ClaimedItemEvent; code: FailureCode; retryable: boolean }[] = [];
  const inbox: WebhookProcessorInbox = {
    async claim(clientId, eventId) { claimed.push([clientId, eventId]); return job; },
    async complete(actual, observation) { completed.push({ job: actual, observation }); return true; },
    async fail(actual, code, retryable) { failures.push({ job: actual, code, retryable }); return true; },
  };
  const client: PluggyReader = { async fetchItem(id) { fetched.push(id); return providerItem(); } };
  const run = () => processWebhookSignal(signal, inbox, client, () => NOW);
  return { inbox, client, fetched, claimed, completed, failures, run };
}

test('an idle queue signal claims only its configured application/event and makes no provider request', async () => {
  const state = fixture();
  state.inbox.claim = async (clientId, eventId) => { state.claimed.push([clientId, eventId]); return null; };
  assert.deepEqual(await state.run(), { state: 'idle' });
  assert.deepEqual(state.claimed, [[CLIENT_ID, job.eventId]]);
  assert.deepEqual(state.fetched, []);
  assert.deepEqual(state.completed, []);
  assert.deepEqual(state.failures, []);
});

test('all three lifecycle notifications refetch the current Item before completing their fenced job', async () => {
  for (const event of ['item/created', 'item/updated', 'item/error'] as const) {
    const state = fixture();
    const current = { ...job, event };
    const order: string[] = [];
    state.inbox.claim = async () => { order.push('claim'); return current; };
    state.client.fetchItem = async (id) => { order.push('fetch'); assert.equal(id, ITEM_ID); return providerItem(); };
    const complete = state.inbox.complete;
    state.inbox.complete = async (actual, observation) => { order.push('complete'); return complete(actual, observation); };
    assert.deepEqual(await state.run(), { state: 'completed' });
    assert.deepEqual(order, ['claim', 'fetch', 'complete']);
    assert.deepEqual(state.completed, [{ job: current, observation: {
      id: ITEM_ID, status: 'UPDATED', executionStatus: 'SUCCESS', errorCode: null,
      providerUpdatedAt: '2026-11-13T15:00:00.000Z', observedAt: NOW,
    } }]);
    assert.deepEqual(state.failures, []);
  }
});

test('business errors complete normally and only their bounded code enters the observation', async () => {
  const state = fixture();
  state.client.fetchItem = async () => providerItem({
    status: 'LOGIN_ERROR', executionStatus: 'INVALID_CREDENTIALS',
    error: { code: 'USER_AUTHORIZATION_PENDING', message: 'synthetic-private-bank-detail', parameter: 'password' },
    clientUserId: 'unverified-user-reference', credentials: { password: 'synthetic-password' }, accounts: [{ balance: 999 }],
  });
  assert.deepEqual(await state.run(), { state: 'completed' });
  assert.deepEqual(state.completed[0].observation, {
    id: ITEM_ID, status: 'LOGIN_ERROR', executionStatus: 'INVALID_CREDENTIALS', errorCode: 'USER_AUTHORIZATION_PENDING',
    providerUpdatedAt: '2026-11-13T15:00:00.000Z', observedAt: NOW,
  });
  assert.deepEqual(state.failures, []);
  for (const sensitive of ['synthetic-private-bank-detail', 'password', 'clientUserId', 'balance', 'accounts']) {
    assert(!JSON.stringify(state.completed).includes(sensitive));
  }
});

test('Date, leap-year and ISO offset timestamps normalize to UTC', async () => {
  for (const [updatedAt, expected] of [
    [new Date('2026-11-13T15:00:00Z'), '2026-11-13T15:00:00.000Z'],
    ['2026-11-13T12:00:00-03:00', '2026-11-13T15:00:00.000Z'],
    ['2024-02-29T12:00:00.123456789Z', '2024-02-29T12:00:00.123Z'],
  ] as const) {
    const state = fixture();
    state.client.fetchItem = async () => providerItem({ updatedAt });
    assert.deepEqual(await state.run(), { state: 'completed' });
    assert.equal(state.completed[0].observation.providerUpdatedAt, expected);
  }
});

test('optional provider fields normalize to null and IDs compare case-insensitively', async () => {
  for (const absent of [undefined, null]) {
    const state = fixture();
    state.client.fetchItem = async () => providerItem({ id: ITEM_ID.toUpperCase(), executionStatus: absent, updatedAt: absent, error: absent });
    assert.deepEqual(await state.run(), { state: 'completed' });
    assert.deepEqual(state.completed[0].observation, {
      id: ITEM_ID, status: 'UPDATED', executionStatus: null, errorCode: null, providerUpdatedAt: null, observedAt: NOW,
    });
  }
});

test('malformed provider fields cause sanitized retryable failures without a projection', async () => {
  const invalid: unknown[] = [
    null, [], 'synthetic-private-provider-output', 123,
    providerItem({ id: undefined }), providerItem({ id: 'ffffffff-abcd-4321-9876-0123456789ab' }),
    providerItem({ status: '' }), providerItem({ status: undefined }), providerItem({ status: 'updated' }),
    providerItem({ status: 'X'.repeat(81) }), providerItem({ executionStatus: 4 }),
    providerItem({ executionStatus: 'SUCCESS WITH DETAIL' }), providerItem({ error: 'synthetic-private-error' }),
    providerItem({ error: [] }), providerItem({ error: { message: 'synthetic-private-message' } }),
    providerItem({ error: { code: 17 } }), providerItem({ error: { code: 'unsafe message' } }),
    providerItem({ error: { code: 'X'.repeat(101) } }),
    ...[new Date('invalid'), 0, 'not-a-date', 'November 13, 2026', '2026-02-29T15:00:00Z',
      '2026-04-31T15:00:00Z', '2026-00-01T15:00:00Z', '2026-11-00T15:00:00Z',
      '2026-11-13T24:00:00Z', '2026-11-13T15:60:00Z', '2026-11-13T15:00:60Z',
      '2026-11-13T15:00:00+24:00', '2026-11-13T15:00:00+03:60', '2026-11-13T15:00:00Z\n']
      .map((updatedAt) => providerItem({ updatedAt })),
  ];
  for (const value of invalid) {
    const state = fixture();
    state.client.fetchItem = async () => value;
    assert.deepEqual(await state.run(), { state: 'retry', delaySeconds: 5 });
    assert.deepEqual(state.completed, []);
    assert.deepEqual(state.failures, [{ job, code: 'invalid_provider_response', retryable: true }]);
  }
});

test('status, execution status and error codes accept their exact bounded lengths', async () => {
  const state = fixture();
  state.client.fetchItem = async () => providerItem({ status: 'X'.repeat(80), executionStatus: 'X'.repeat(80), error: { code: 'X'.repeat(100) } });
  assert.deepEqual(await state.run(), { state: 'completed' });
  assert.equal(state.completed[0].observation.status.length, 80);
  assert.equal(state.completed[0].observation.errorCode?.length, 100);
});

test('404 is a terminal durable failure', async () => {
  const state = fixture();
  state.client.fetchItem = async () => { throw new ProviderError('provider_not_found', false); };
  assert.deepEqual(await state.run(), { state: 'dead' });
  assert.deepEqual(state.failures, [{ job, code: 'provider_not_found', retryable: false }]);
  assert.deepEqual(state.completed, []);
});

test('retry delays back off per durable attempt, then stop after five attempts', async () => {
  for (const [attempts, expected] of [
    [1, { state: 'retry', delaySeconds: 5 }], [2, { state: 'retry', delaySeconds: 10 }],
    [3, { state: 'retry', delaySeconds: 20 }], [4, { state: 'retry', delaySeconds: 40 }],
    [5, { state: 'dead' }], [6, { state: 'dead' }],
  ] as const) {
    const state = fixture();
    const attempted = { ...job, attempts };
    state.inbox.claim = async () => attempted;
    state.client.fetchItem = async () => { throw new ProviderError('provider_unavailable', true); };
    assert.deepEqual(await state.run(), expected);
    assert.deepEqual(state.failures, [{ job: attempted, code: 'provider_unavailable', retryable: true }]);
  }
});

test('arbitrary thrown values become allowlisted failures without their message, body or stack', async () => {
  for (const error of [new Error('CLIENT_SECRET=synthetic-private-value'), { body: 'synthetic-private-value' }, 'synthetic-private-value', null]) {
    const state = fixture();
    state.client.fetchItem = () => { throw error; };
    assert.deepEqual(await state.run(), { state: 'retry', delaySeconds: 5 });
    assert.deepEqual(state.failures, [{ job, code: 'provider_unavailable', retryable: true }]);
    assert(!JSON.stringify(state.failures).includes('synthetic-private-value'));
  }
});

test('an expired completion lease cannot become a failure write', async () => {
  const state = fixture();
  state.inbox.complete = async () => false;
  assert.deepEqual(await state.run(), { state: 'lease-lost' });
  assert.deepEqual(state.failures, []);
});

test('an expired failure lease returns lease loss without completing', async () => {
  const state = fixture();
  state.client.fetchItem = async () => { throw new ProviderError('provider_unavailable', true); };
  state.inbox.fail = async () => false;
  assert.deepEqual(await state.run(), { state: 'lease-lost' });
  assert.deepEqual(state.completed, []);
});

test('claim, completion and failure storage exceptions propagate to the queue consumer', async () => {
  for (const stage of ['claim', 'complete', 'fail'] as const) {
    const state = fixture();
    const storage = new Error('synthetic-storage-unavailable');
    if (stage === 'claim') state.inbox.claim = async () => { throw storage; };
    if (stage === 'complete') state.inbox.complete = async () => { throw storage; };
    if (stage === 'fail') {
      state.client.fetchItem = async () => { throw new ProviderError('provider_unavailable', true); };
      state.inbox.fail = async () => { throw storage; };
    }
    await assert.rejects(() => state.run(), (error: unknown) => error === storage);
    if (stage === 'claim') assert.deepEqual(state.fetched, []);
    assert.deepEqual(state.failures, []);
  }
});

test('the ownership observer receives the authoritative Item and completes before the durable job', { timeout: 3_000 }, async () => {
  const state = fixture();
  const authoritative = providerItem({ clientUserId: 'katto:synthetic-owner:synthetic-session', connector: { name: 'Synthetic bank' } });
  state.client.fetchItem = async () => authoritative;
  let entered!: () => void, release!: () => void;
  const observerEntered = new Promise<void>((resolve) => { entered = resolve; });
  const observerGate = new Promise<void>((resolve) => { release = resolve; });
  const processing = processWebhookSignal(signal, state.inbox, state.client, () => NOW, async (item) => {
    assert.strictEqual(item, authoritative);
    entered();
    await observerGate;
  });
  await observerEntered;
  assert.equal(state.completed.length, 0);
  release();
  assert.deepEqual(await processing, { state: 'completed' });
  assert.equal(state.completed.length, 1);
  assert(!('clientUserId' in state.completed[0].observation));
  assert.deepEqual(state.failures, []);
});

test('an ownership observer storage failure escapes without completing or misclassifying the job', async () => {
  const state = fixture();
  const storage = new Error('synthetic-association-storage-failure');
  await assert.rejects(
    processWebhookSignal(signal, state.inbox, state.client, () => NOW, async () => { throw storage; }),
    (error: unknown) => error === storage,
  );
  assert.deepEqual(state.fetched, [ITEM_ID]);
  assert.deepEqual(state.completed, []);
  assert.deepEqual(state.failures, []);
});
