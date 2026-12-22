import assert from 'node:assert/strict';
import { test, type TestContext } from 'node:test';
import { DeviceAuthStore, randomToken, tokenHash } from '../src/device-auth';
import { cleanupOpenFinance, createOpenFinanceApi, LINKED_MEUPLUGGY } from '../src/openfinance';
import { createPluggyReader, ProviderError } from '../src/provider';
import type { BankAccount, TransactionsPage } from '../src/bank-normalizers';
import type { Env } from '../src/types';
import { createD1Fixture } from './d1-fixture';

const ORIGIN = 'https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev';
const CLIENT = '11111111-1111-4111-8111-111111111111';
const OTHER_CLIENT = '22222222-2222-4222-8222-222222222222';
const OWNER_A = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const OWNER_B = 'bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb';
const ITEM_A = '33333333-3333-4333-8333-333333333333';
const ITEM_B = '44444444-4444-4444-8444-444444444444';
const ACCOUNT_A = '55555555-5555-4555-8555-555555555555';
const ACCOUNT_B = '66666666-6666-4666-8666-666666666666';
const TRANSACTION = '77777777-7777-4777-8777-777777777777';

function request(path: string, method = 'GET', token?: string, body?: object): Request {
  return new Request(ORIGIN + path, {
    method,
    headers: {
      ...(token ? { Authorization: 'Bearer ' + token } : {}),
      ...(body ? { 'Content-Type': 'application/json' } : {}),
      'CF-Connecting-IP': '192.0.2.7',
    },
    ...(body ? { body: JSON.stringify(body) } : {}),
  });
}

function readerStub() {
  const items = new Map<string, Record<string, unknown>>();
  const accounts = new Map<string, BankAccount[]>();
  const transactions = new Map<string, TransactionsPage>();
  const calls: Array<{ operation: string; id?: string; after?: string; clientUserId?: string; oauthRedirectUri?: string }> = [];
  let failure: Error | undefined;
  const reader = {
    async createConnectToken(clientUserId: string, itemId?: string, oauthRedirectUri?: string) {
      calls.push({ operation: 'createConnectToken', id: itemId, clientUserId, oauthRedirectUri });
      if (failure) throw failure;
      return { accessToken: 'synthetic-connect-token-no-provider-access' };
    },
    async fetchItem(id: string) {
      calls.push({ operation: 'fetchItem', id });
      if (failure) throw failure;
      const item = items.get(id);
      if (!item) throw new ProviderError('provider_not_found', false);
      return structuredClone(item);
    },
    async fetchAccounts(id: string) {
      calls.push({ operation: 'fetchAccounts', id });
      if (failure) throw failure;
      return structuredClone(accounts.get(id) ?? []);
    },
    async fetchTransactionsPage(id: string, after?: string) {
      calls.push({ operation: 'fetchTransactionsPage', id, after });
      if (failure) throw failure;
      return structuredClone(transactions.get(id) ?? { results: [], nextAfter: null });
    },
    async deleteItem(id: string) {
      calls.push({ operation: 'deleteItem', id });
      if (failure) throw failure;
      if (!items.delete(id)) throw new ProviderError('provider_not_found', false);
    },
  } as ReturnType<typeof createPluggyReader>;
  return { reader, items, accounts, transactions, calls, fail: (error?: Error) => { failure = error; } };
}

function fixture(t: TestContext, clientId = CLIENT) {
  const f = createD1Fixture(t);
  const provider = readerStub();
  const env = {
    DB: f.db, CLIENT_ID: clientId, CLIENT_SECRET: 'synthetic-server-secret', DEVICE_PAIRING_ENABLED: 'true',
    PLUGGY_WEBHOOK_SECRET: 'synthetic-webhook-secret-for-tests-only',
  } as Env;
  const api = createOpenFinanceApi(env, provider.reader, f.now);
  const auth = new DeviceAuthStore(f.db, clientId, f.now);
  async function code(ownerId: string, lifetime = 60_000) {
    f.sqlite.prepare('INSERT OR IGNORE INTO app_owners (client_id,id,created_at) VALUES (?,?,?)').run(clientId, ownerId, f.now());
    const raw = randomToken();
    f.sqlite.prepare('INSERT INTO app_pair_codes (client_id,code_hash,owner_id,expires_at) VALUES (?,?,?,?)')
      .run(clientId, await tokenHash(raw), ownerId, f.now() + lifetime);
    return raw;
  }
  async function device(ownerId: string, name = 'Synthetic phone') {
    const result = await auth.pair(await code(ownerId), name);
    assert(result);
    return result;
  }
  async function handle(path: string, method = 'GET', token?: string, body?: object) {
    const req = request(path, method, token, body);
    if (path.includes('/transactions')) {
      const accountId = /accounts\/([^/]+)/.exec(path)?.[1];
      const row = f.sqlite.prepare('SELECT provider_updated_at FROM app_authorized_accounts WHERE account_id=?').get(accountId ?? '');
      req.headers.set('X-Katto-Snapshot', String(row?.provider_updated_at ?? new Date(f.now()).toISOString()));
    }
    const response = await api.handle(req);
    assert(response, 'expected an implemented application route');
    return response;
  }
  async function session(accessToken: string, connectionId?: string) {
    const response = await handle('/api/open-finance/connect-sessions', 'POST', accessToken, connectionId ? { connectionId } : {});
    assert(response.ok, await response.clone().text());
    const created = await response.json() as { id: string; url: string; expiresAt: string };
    assert.match(created.id, /^[0-9a-f-]{36}$/);
    assert.equal(new URL(created.url).origin, ORIGIN);
    const ticket = new URLSearchParams(new URL(created.url).hash.slice(1)).get('ticket');
    assert(ticket);
    return { ...created, ticket };
  }
  async function browser(accessToken: string, connectionId?: string) {
    const created = await session(accessToken, connectionId);
    const response = await handle('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: created.ticket });
    assert(response.ok, await response.clone().text());
    const bootstrapped = await response.json() as { accessToken: string; connectToken: string };
    assert.match(bootstrapped.accessToken, /^[A-Za-z0-9_-]{43}$/);
    return { ...created, ...bootstrapped, providerUserId: String(f.row('SELECT provider_user_id FROM app_connect_sessions WHERE id=?', created.id)?.provider_user_id) };
  }
  function item(id: string, clientUserId: string, extra: Record<string, unknown> = {}) {
    return {
      id, clientUserId, status: 'UPDATED', executionStatus: 'SUCCESS', error: null,
      connector: { id: 200, name: 'Synthetic bank', isSandbox: false },
      createdAt: new Date(f.now()).toISOString(), updatedAt: new Date(f.now()).toISOString(),
      lastUpdatedAt: new Date(f.now()).toISOString(), ...extra,
    };
  }
  async function connection(accessToken: string, id = ITEM_A) {
    const launch = await browser(accessToken);
    const raw = item(id, launch.providerUserId);
    provider.items.set(id, raw);
    const response = await handle('/api/open-finance/connect-sessions/complete', 'POST', launch.accessToken, { itemId: id });
    assert(response.ok, await response.clone().text());
    assert.equal(f.row('SELECT id FROM app_connections WHERE id=?', id)?.id, id);
    return { ...launch, item: raw, connectionId: id };
  }
  return { ...f, provider, env, api, auth, code, device, handle, session, browser, item, connection };
}

test('pair codes are one-use credentials; competing claims produce only one device and hash the token', async (t) => {
  const f = fixture(t);
  const code = await f.code(OWNER_A);
  const attempts = await Promise.all([f.auth.pair(code, 'One'), f.auth.pair(code, 'Two')]);
  const successful = attempts.filter((result) => result !== null);
  assert.equal(successful.length, 1);
  assert.equal(f.rows('SELECT id FROM app_devices').length, 1);
  assert.equal(await f.auth.pair(code, 'Replay'), null);
  const credential = successful[0]!;
  const stored = f.row('SELECT * FROM app_devices');
  assert.equal(stored?.token_hash, await tokenHash(credential.accessToken));
  assert(!JSON.stringify(stored).includes(credential.accessToken));
  assert.equal((await f.auth.authenticate(request('/', 'GET', credential.accessToken)))?.ownerId, OWNER_A);
  assert.equal(f.row('SELECT claimed_device_id FROM app_pair_codes')?.claimed_device_id, credential.deviceId);
});

test('expired and malformed pair codes neither authenticate nor create devices', async (t) => {
  const f = fixture(t);
  const code = await f.code(OWNER_A, 1_000);
  f.advance(1_000);
  assert.equal(await f.auth.pair(code, 'Phone'), null);
  assert.equal(await f.auth.pair('not-a-capability', 'Phone'), null);
  assert.equal(await f.auth.pair(await f.code(OWNER_A), ' '), null);
  assert.equal(await f.auth.pair(await f.code(OWNER_A), 'x'.repeat(81)), null);
  assert.equal(f.rows('SELECT id FROM app_devices').length, 0);
  assert.equal(f.row('SELECT claimed_device_id FROM app_pair_codes WHERE code_hash=?', await tokenHash(code))?.claimed_device_id, null);
});

test('pairing rolls back the claimed code if persisting its device fails', async (t) => {
  const f = fixture(t);
  const code = await f.code(OWNER_A);
  f.sqlite.exec("CREATE TRIGGER reject_device BEFORE INSERT ON app_devices BEGIN SELECT RAISE(ABORT,'synthetic device failure'); END");
  await assert.rejects(f.auth.pair(code, 'Phone'), /synthetic device failure/);
  assert.equal(f.row('SELECT claimed_device_id FROM app_pair_codes')?.claimed_device_id, null);
  f.sqlite.exec('DROP TRIGGER reject_device');
  assert(await f.auth.pair(code, 'Retry'));
});

test('device tokens are application scoped and expire at their recorded deadline', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  assert(await f.auth.authenticate(request('/', 'GET', device.accessToken)));
  assert.equal(await new DeviceAuthStore(f.db, OTHER_CLIENT, f.now).authenticate(request('/', 'GET', device.accessToken)), null);
  for (const authorization of ['Basic ' + device.accessToken, 'Bearer ' + device.accessToken + ' trailing', device.accessToken]) {
    assert.equal(await f.auth.authenticate(new Request(ORIGIN, { headers: { Authorization: authorization } })), null);
  }
  f.advance(Date.parse(device.expiresAt) - f.now());
  assert.equal(await f.auth.authenticate(request('/', 'GET', device.accessToken)), null);
});

test('rate limits count concurrent attempts and recover in the next window', async (t) => {
  const f = fixture(t);
  const attempts = await Promise.all(Array.from({ length: 7 }, () => f.auth.limit('synthetic-client', 3)));
  assert.equal(attempts.filter(Boolean).length, 3);
  assert.equal(await f.auth.limit('another-client', 3), true);
  f.advance(60_000);
  assert.equal(await f.auth.limit('synthetic-client', 3), true);
});

test('revoking a device removes its authentication and cancels only its in-flight browser sessions', async (t) => {
  const f = fixture(t);
  const first = await f.device(OWNER_A, 'First');
  const second = await f.device(OWNER_A, 'Second');
  const ids = [crypto.randomUUID(), crypto.randomUUID()];
  for (const [index, device] of [first, second].entries()) {
    f.sqlite.prepare(`INSERT INTO app_connect_sessions
      (client_id,id,owner_id,device_id,ticket_hash,provider_user_id,state,created_at,expires_at)
      VALUES (?,?,?,?,?,?,'active',?,?)`)
      .run(CLIENT, ids[index], OWNER_A, device.deviceId, await tokenHash(randomToken()), 'katto:' + OWNER_A + ':' + ids[index], f.now(), f.now() + 60_000);
  }
  await f.auth.revoke({ id: first.deviceId, ownerId: OWNER_A });
  assert.equal(await f.auth.authenticate(request('/', 'GET', first.accessToken)), null);
  assert(await f.auth.authenticate(request('/', 'GET', second.accessToken)));
  assert.equal(f.row('SELECT state FROM app_connect_sessions WHERE id=?', ids[0])?.state, 'cancelled');
  assert.equal(f.row('SELECT state FROM app_connect_sessions WHERE id=?', ids[1])?.state, 'active');
});

test('application routes require device authentication and unknown routes remain unhandled', async (t) => {
  const f = fixture(t);
  for (const [path, method, body] of [
    ['/api/open-finance/connections', 'GET', undefined],
    ['/api/open-finance/connect-sessions', 'POST', {}],
    [`/api/open-finance/connections/${ITEM_A}/accounts`, 'GET', undefined],
  ] as const) {
    const response = await f.handle(path, method, undefined, body);
    assert.equal(response.status, 401);
    assert.equal(response.headers.get('Cache-Control'), 'no-store');
  }
  assert.equal(await f.api.handle(request('/unrelated-route')), null);
  assert.equal(f.provider.calls.length, 0);
});

test('pairing route validates an actual single-use code and rejects extra identity fields', async (t) => {
  const f = fixture(t);
  const code = await f.code(OWNER_A);
  const injected = await f.handle('/api/devices/pair', 'POST', undefined, { code, deviceName: 'Phone', ownerId: OWNER_B });
  assert(!injected.ok);
  assert.equal(f.rows('SELECT * FROM app_devices').length, 0);
  const response = await f.handle('/api/devices/pair', 'POST', undefined, { code, deviceName: 'Phone' });
  assert(response.ok);
  const body = await response.json() as { accessToken: string };
  assert.equal((await f.auth.authenticate(request('/', 'GET', body.accessToken)))?.ownerId, OWNER_A);
  assert(!(await f.handle('/api/devices/pair', 'POST', undefined, { code, deviceName: 'Replay' })).ok);
  assert.equal(f.rows('SELECT * FROM app_devices').length, 1);
});

test('invalid pair attempts hit a bounded route limit without issuing a provider token', async (t) => {
  const f = fixture(t);
  const statuses: number[] = [];
  for (let attempt = 0; attempt < 35; attempt += 1) {
    statuses.push((await f.handle('/api/devices/pair', 'POST', undefined, { code: randomToken(), deviceName: 'Unknown' })).status);
  }
  assert(statuses.includes(429));
  assert.equal(statuses.at(-1), 429);
  assert.equal(f.rows('SELECT * FROM app_devices').length, 0);
  assert.equal(f.provider.calls.length, 0);
});

test('the browser ticket is one-use even under concurrent redemption and cannot read banking data', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const created = await f.session(device.accessToken);
  const responses = await Promise.all([0, 1].map(() => f.handle('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: created.ticket })));
  const accepted = responses.filter((response) => response.ok);
  assert.equal(accepted.length, 1);
  const browser = await accepted[0].json() as { accessToken: string; connectToken: string };
  assert.equal(browser.connectToken, 'synthetic-connect-token-no-provider-access');
  assert.equal(f.provider.calls.filter((call) => call.operation === 'createConnectToken').length, 1);
  const stored = f.row('SELECT * FROM app_connect_sessions WHERE id=?', created.id);
  assert.equal(stored?.ticket_hash, await tokenHash(created.ticket));
  assert.equal(stored?.browser_hash, await tokenHash(browser.accessToken));
  assert(!JSON.stringify(stored).includes(browser.accessToken));
  assert(!JSON.stringify(stored).includes(browser.connectToken));
  assert.equal((await f.handle('/api/open-finance/connections', 'GET', browser.accessToken)).status, 401);
  assert.equal((await f.handle('/api/open-finance/connect-sessions/complete', 'POST', device.accessToken, { itemId: ITEM_A })).status, 401);
});

test('a device cannot choose the provider identity or redirect URI for its browser session', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  for (const body of [{ clientUserId: OWNER_B }, { oauthRedirectUri: 'https://untrusted.example/callback' }]) {
    assert(!(await f.handle('/api/open-finance/connect-sessions', 'POST', device.accessToken, body)).ok);
  }
  assert.equal(f.provider.calls.length, 0);
  const launch = await f.browser(device.accessToken);
  const call = f.provider.calls.find((call) => call.operation === 'createConnectToken');
  assert.equal(call?.clientUserId, 'katto:' + OWNER_A + ':' + launch.id);
  assert.equal(call?.oauthRedirectUri, ORIGIN + '/open-finance/oauth-return');
});

test('browser completion rechecks the provider Item and cannot claim another user connection', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const launch = await f.browser(device.accessToken);
  f.provider.items.set(ITEM_A, f.item(ITEM_A, 'katto:' + OWNER_B + ':' + crypto.randomUUID()));
  const response = await f.handle('/api/open-finance/connect-sessions/complete', 'POST', launch.accessToken, { itemId: ITEM_A });
  assert(!response.ok);
  assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
  assert(f.provider.calls.some((call) => call.operation === 'fetchItem' && call.id === ITEM_A));
});

test('an Item without a server-issued clientUserId cannot be attached by its UUID alone', async (t) => {
  const f = fixture(t);
  const launch = await f.browser((await f.device(OWNER_A)).accessToken);
  f.provider.items.set(ITEM_A, f.item(ITEM_A, ''));
  assert(!(await f.handle('/api/open-finance/connect-sessions/complete', 'POST', launch.accessToken, { itemId: ITEM_A })).ok);
  assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
});

test('webhook observation completes an issued session when the browser callback was lost', async (t) => {
  const f = fixture(t);
  const a = await f.device(OWNER_A), b = await f.device(OWNER_B);
  const launch = await f.browser(a.accessToken);
  const raw = f.item(ITEM_A, launch.providerUserId);
  f.provider.items.set(ITEM_A, raw);
  await f.api.observeItem(raw);
  const stored = f.row('SELECT * FROM app_connections WHERE id=?', ITEM_A);
  assert.equal(stored?.owner_id, OWNER_A);
  const resumed = await f.handle('/api/open-finance/connect-sessions/' + launch.id, 'GET', a.accessToken);
  assert.equal((await resumed.json() as { state: string }).state, 'completed');
  assert(!(await f.handle('/api/open-finance/connect-sessions/' + launch.id, 'GET', b.accessToken)).ok);
  const listedA = await (await f.handle('/api/open-finance/connections', 'GET', a.accessToken)).json() as { connections: Array<{ id: string }> };
  const listedB = await (await f.handle('/api/open-finance/connections', 'GET', b.accessToken)).json() as { connections: Array<{ id: string }> };
  assert.deepEqual(listedA.connections.map((connection) => connection.id), [ITEM_A]);
  assert.deepEqual(listedB.connections, []);
});

test('an unrelated or cancelled provider identity never auto-enrols a connection', async (t) => {
  const f = fixture(t);
  await f.api.observeItem(f.item(ITEM_B, 'unrelated-user'));
  assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
  const device = await f.device(OWNER_A);
  const launch = await f.browser(device.accessToken);
  await f.auth.revoke({ id: device.deviceId, ownerId: OWNER_A });
  await f.api.observeItem(f.item(ITEM_A, launch.providerUserId));
  assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
});

test('expired browser sessions cannot obtain tokens or complete a connection', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const pending = await f.session(device.accessToken);
  f.advance(Date.parse(pending.expiresAt) - f.now());
  assert(!(await f.handle('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: pending.ticket })).ok);
  assert.equal(f.provider.calls.length, 0);
  const active = await f.browser(device.accessToken);
  f.provider.items.set(ITEM_A, f.item(ITEM_A, active.providerUserId));
  f.advance(Date.parse(active.expiresAt) - f.now());
  assert(!(await f.handle('/api/open-finance/connect-sessions/complete', 'POST', active.accessToken, { itemId: ITEM_A })).ok);
  assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
});

test('accounts are gated by ownership before provider calls, and upstream owner changes fail closed', async (t) => {
  const f = fixture(t);
  const a = await f.device(OWNER_A), b = await f.device(OWNER_B);
  const connection = await f.connection(a.accessToken);
  f.provider.accounts.set(ITEM_A, [{ id: ACCOUNT_A, itemId: ITEM_A, name: 'Synthetic checking', type: 'BANK', subtype: 'CHECKING_ACCOUNT', currency: 'BRL', balanceMinor: 12345 }]);
  f.provider.calls.length = 0;
  assert(!(await f.handle(`/api/open-finance/connections/${ITEM_A}/accounts`, 'GET', b.accessToken)).ok);
  assert.equal(f.provider.calls.length, 0);
  const allowed = await f.handle(`/api/open-finance/connections/${ITEM_A}/accounts`, 'GET', a.accessToken);
  assert(allowed.ok);
  assert.equal((await allowed.json() as { accounts: BankAccount[] }).accounts[0].balanceMinor, 12345);
  f.provider.items.set(ITEM_A, f.item(ITEM_A, 'katto:' + OWNER_B + ':' + crypto.randomUUID()));
  assert(!(await f.handle(`/api/open-finance/connections/${ITEM_A}/accounts`, 'GET', a.accessToken)).ok);
  assert.equal(f.row('SELECT owner_id FROM app_connections WHERE id=?', connection.connectionId)?.owner_id, OWNER_A);
});

test('pagination cursors are opaque, expire, and are scoped to owner, connection and account', async (t) => {
  const f = fixture(t);
  const a = await f.device(OWNER_A), b = await f.device(OWNER_B);
  await f.connection(a.accessToken, ITEM_A);
  await f.connection(b.accessToken, ITEM_B);
  const accounts: BankAccount[] = [ACCOUNT_A, ACCOUNT_B].map((id) => ({ id, itemId: ITEM_A, name: 'Synthetic account', type: 'BANK', subtype: null, currency: 'BRL', balanceMinor: 100 }));
  f.provider.accounts.set(ITEM_A, accounts);
  f.provider.accounts.set(ITEM_B, [{ ...accounts[0], id: '88888888-8888-4888-8888-888888888888', itemId: ITEM_B }]);
  const upstream = 'synthetic_upstream_page_2';
  f.provider.transactions.set(ACCOUNT_A, { results: [{ id: TRANSACTION, accountId: ACCOUNT_A, description: 'Synthetic transaction', amountMinor: 100, direction: 'DEBIT', status: 'POSTED', currency: 'BRL', occurredOn: '2026-11-14', updatedAt: '2026-11-14T12:00:00.000Z' }], nextAfter: upstream });
  const path = `/api/open-finance/connections/${ITEM_A}/accounts/${ACCOUNT_A}/transactions`;
  const first = await f.handle(path, 'GET', a.accessToken);
  assert(first.ok);
  const page = await first.json() as { transactions: unknown[]; nextCursor: string };
  assert.equal(page.transactions.length, 1);
  assert.match(page.nextCursor, /^[A-Za-z0-9_-]{43}$/);
  assert(!JSON.stringify(page).includes(upstream));
  assert.equal(f.row('SELECT upstream_after FROM app_page_cursors WHERE token_hash=?', await tokenHash(page.nextCursor))?.upstream_after, upstream);
  f.provider.calls.length = 0;
  assert(!(await f.handle(path + '?cursor=' + page.nextCursor, 'GET', b.accessToken)).ok);
  assert(!(await f.handle(`/api/open-finance/connections/${ITEM_A}/accounts/${ACCOUNT_B}/transactions?cursor=${page.nextCursor}`, 'GET', a.accessToken)).ok);
  assert(!(await f.handle(`/api/open-finance/connections/${ITEM_B}/accounts/88888888-8888-4888-8888-888888888888/transactions?cursor=${page.nextCursor}`, 'GET', b.accessToken)).ok);
  assert.equal(f.provider.calls.filter((call) => call.operation === 'fetchTransactionsPage').length, 0);
  assert((await f.handle(path + '?cursor=' + page.nextCursor, 'GET', a.accessToken)).ok);
  assert.equal(f.provider.calls.find((call) => call.operation === 'fetchTransactionsPage')?.after, upstream);
  const expiresAt = Number(f.row('SELECT expires_at FROM app_page_cursors WHERE token_hash=?', await tokenHash(page.nextCursor))?.expires_at);
  f.advance(expiresAt - f.now());
  assert(!(await f.handle(path + '?cursor=' + page.nextCursor, 'GET', a.accessToken)).ok);
});

test('reconnection and deletion cannot be directed at another owner connection', async (t) => {
  const f = fixture(t);
  const a = await f.device(OWNER_A), b = await f.device(OWNER_B);
  const existing = await f.connection(a.accessToken);
  f.provider.calls.length = 0;
  assert(!(await f.handle('/api/open-finance/connect-sessions', 'POST', b.accessToken, { connectionId: ITEM_A })).ok);
  assert(!(await f.handle(`/api/open-finance/connections/${ITEM_A}`, 'DELETE', b.accessToken)).ok);
  assert.equal(f.provider.calls.length, 0);
  await f.browser(a.accessToken, ITEM_A);
  const token = f.provider.calls.find((call) => call.operation === 'createConnectToken');
  assert.equal(token?.id, ITEM_A);
  assert.equal(token?.clientUserId, existing.providerUserId);
  assert((await f.handle(`/api/open-finance/connections/${ITEM_A}`, 'DELETE', a.accessToken)).ok);
  assert(f.provider.calls.some((call) => call.operation === 'deleteItem' && call.id === ITEM_A));
  assert(f.row('SELECT deleted_at FROM app_connections WHERE id=?', ITEM_A)?.deleted_at);
  f.provider.calls.length = 0;
  assert(!(await f.handle(`/api/open-finance/connections/${ITEM_A}/accounts`, 'GET', a.accessToken)).ok);
  assert.equal(f.provider.calls.length, 0);
});

test('failed provider deletion stays pending without exposing bank data and can be retried', async (t) => {
  const f = fixture(t);
  const owner = await f.device(OWNER_A);
  await f.connection(owner.accessToken);
  const list = '/api/open-finance/connections', path = list + '/' + ITEM_A;
  f.provider.fail(new ProviderError('provider_unavailable', true));
  assert.equal((await f.handle(path, 'DELETE', owner.accessToken)).status, 502);
  const pending = await (await f.handle(list, 'GET', owner.accessToken)).json() as { connections: {status: string}[] };
  assert.equal(pending.connections[0]?.status, 'DISCONNECT_PENDING');
  assert.equal((await f.handle(path + '/accounts', 'GET', owner.accessToken)).status, 404);
  f.provider.fail();
  assert((await f.handle(path, 'DELETE', owner.accessToken)).ok);
  assert((await f.handle(path, 'DELETE', owner.accessToken)).ok);
  assert.deepEqual(await (await f.handle(list, 'GET', owner.accessToken)).json(), { connections: [] });
  assert.equal(f.provider.calls.filter(c => c.operation === 'deleteItem').length, 2);
});

test('an authentication 404 leaves disconnection pending until the provider confirms Item absence', async (t) => {
  const f = fixture(t);
  const owner = await f.device(OWNER_A);
  await f.connection(owner.accessToken);
  const path = '/api/open-finance/connections/' + ITEM_A;
  const calls: string[] = [];
  let authAvailable = false;
  const provider = createPluggyReader({ clientId: CLIENT, clientSecret: 'synthetic-provider-secret' }, async (input, init) => {
    const upstreamPath = new URL(String(input)).pathname;
    calls.push(`${init?.method} ${upstreamPath}`);
    if (upstreamPath === '/auth' && authAvailable) return Response.json({ apiKey: 'synthetic-provider-key' });
    return new Response(null, { status: 404 });
  }, f.now);
  const api = createOpenFinanceApi(f.env, provider, f.now);
  const disconnect = () => api.handle(request(path, 'DELETE', owner.accessToken));
  const status = () => f.row('SELECT status FROM app_connections WHERE id=?', ITEM_A)?.status;
  assert.equal((await disconnect())?.status, 502);
  assert.equal(status(), 'KATTO_DISCONNECT_PENDING');
  assert.deepEqual(calls, ['POST /auth']);
  authAvailable = true;
  const retry = await disconnect();
  assert(retry);
  assert.equal(retry.status, 200);
  assert.deepEqual(await retry.json(), { disconnected: true });
  assert.equal(status(), 'KATTO_DISCONNECTED');
  assert.deepEqual(calls, ['POST /auth', 'POST /auth', 'DELETE /items/' + ITEM_A]);
});

test('scheduled recovery finalizes a deletion after upstream success and local commit failure', async (t) => {
  const f = fixture(t);
  const owner = await f.device(OWNER_A);
  const { item: raw } = await f.connection(owner.accessToken);
  const path = '/api/open-finance/connections/' + ITEM_A;
  f.sqlite.exec(`CREATE TRIGGER fail_finalize BEFORE UPDATE ON app_connections
    WHEN NEW.status='KATTO_DISCONNECTED' BEGIN SELECT RAISE(ABORT,'synthetic failure'); END`);
  assert.equal((await f.handle(path, 'DELETE', owner.accessToken)).status, 503);
  assert(!f.provider.items.has(ITEM_A));
  assert.equal(f.row('SELECT status FROM app_connections WHERE id=?', ITEM_A)?.status, 'KATTO_DISCONNECT_PENDING');
  await f.api.observeItem(raw);
  assert.equal(f.row('SELECT status FROM app_connections WHERE id=?', ITEM_A)?.status, 'KATTO_DISCONNECT_PENDING');
  f.sqlite.exec('DROP TRIGGER fail_finalize');
  await f.api.recoverDisconnections();
  assert.equal(f.row('SELECT status FROM app_connections WHERE id=?', ITEM_A)?.status, 'KATTO_DISCONNECTED');
  assert((await f.handle(path, 'DELETE', owner.accessToken)).ok);
  assert.equal(f.provider.calls.filter(c => c.operation === 'deleteItem').length, 2);
});

test('provider failures are sanitized instead of exposing the original exception or credential material', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const pending = await f.session(device.accessToken);
  const forbidden = 'synthetic-sensitive-provider-detail-that-must-not-escape';
  f.provider.fail(new Error(forbidden));
  const response = await f.handle('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: pending.ticket });
  assert(!response.ok);
  assert(!(await response.text()).includes(forbidden));
  assert.equal(f.rows('SELECT * FROM app_connections').length, 0);
});

test('revoking a device invalidates both pending browser tickets and already bootstrapped browser tokens', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const pending = await f.session(device.accessToken);
  const active = await f.browser(device.accessToken);
  f.provider.items.set(ITEM_A, f.item(ITEM_A, active.providerUserId));
  const revoked = await f.handle('/api/devices/current', 'DELETE', device.accessToken);
  assert(revoked.ok);
  f.provider.calls.length = 0;
  assert.equal((await f.handle('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: pending.ticket })).status, 401);
  assert.equal((await f.handle('/api/open-finance/connect-sessions/complete', 'POST', active.accessToken, { itemId: ITEM_A })).status, 401);
  assert.equal(f.provider.calls.length, 0);
  assert.equal(f.rows('SELECT * FROM app_connections').length, 0);
});

test('an expiring device cannot bootstrap or complete a browser session past its own credential lifetime', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  f.advance(Date.parse(device.expiresAt) - f.now() - 1_000);
  const pending = await f.session(device.accessToken);
  const active = await f.browser(device.accessToken);
  f.provider.items.set(ITEM_A, f.item(ITEM_A, active.providerUserId));
  f.advance(1_000);
  f.provider.calls.length = 0;
  assert.equal((await f.handle('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: pending.ticket })).status, 401);
  assert.equal((await f.handle('/api/open-finance/connect-sessions/complete', 'POST', active.accessToken, { itemId: ITEM_A })).status, 401);
  assert.equal(f.provider.calls.length, 0);
});

test('browser completion is idempotent for its first Item and cannot be reused to attach a second one', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const connected = await f.connection(device.accessToken);
  f.provider.calls.length = 0;
  const replay = await f.handle('/api/open-finance/connect-sessions/complete', 'POST', connected.accessToken, { itemId: ITEM_A });
  assert(replay.ok);
  assert.equal(f.provider.calls.length, 0);
  f.provider.items.set(ITEM_B, f.item(ITEM_B, connected.providerUserId));
  const other = await f.handle('/api/open-finance/connect-sessions/complete', 'POST', connected.accessToken, { itemId: ITEM_B });
  assert.equal(other.status, 409);
  assert.equal(f.rows('SELECT * FROM app_connections').length, 1);
  assert.equal(f.row('SELECT id FROM app_connections')?.id, ITEM_A);
});

test('reconnection keeps the Item scope even when another Item carries the same provider user identifier', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const connected = await f.connection(device.accessToken);
  const reconnect = await f.browser(device.accessToken, ITEM_A);
  f.provider.items.set(ITEM_B, f.item(ITEM_B, connected.providerUserId));
  const response = await f.handle('/api/open-finance/connect-sessions/complete', 'POST', reconnect.accessToken, { itemId: ITEM_B });
  assert.equal(response.status, 403);
  assert.equal(f.rows('SELECT * FROM app_connections').length, 1);
});

test('a cancelled browser attempt cannot be revived by a later Item observation', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const active = await f.browser(device.accessToken);
  const cancelled = await f.handle('/api/open-finance/connect-sessions/cancel', 'POST', active.accessToken, {});
  assert(cancelled.ok);
  assert.equal(f.row('SELECT state FROM app_connect_sessions WHERE id=?', active.id)?.state, 'cancelled');
  const retry = await f.handle('/api/open-finance/connect-sessions/cancel', 'POST', active.accessToken, {});
  assert.deepEqual(await retry.json(), { received: true });
  await f.api.observeItem(f.item(ITEM_A, active.providerUserId));
  assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
});

test('late cancellation reports an existing completion without changing its Item', async (t) => {
  const f = fixture(t);
  const connected = await f.connection((await f.device(OWNER_A)).accessToken);
  const before = f.rows('SELECT * FROM app_connections');
  f.provider.calls.length = 0;
  const result = await f.handle('/api/open-finance/connect-sessions/cancel', 'POST', connected.accessToken, {});
  assert.deepEqual(await result.json(), { received: true, connected: true });
  assert.deepEqual(f.rows('SELECT * FROM app_connections'), before);
  assert.equal(f.provider.calls.length, 0);
});

test('cancellation while provider verification is in-flight prevents a late connection attachment', { timeout: 3_000 }, async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const active = await f.browser(device.accessToken);
  const raw = f.item(ITEM_A, active.providerUserId);
  let entered!: () => void, release!: () => void;
  const providerEntered = new Promise<void>((resolve) => { entered = resolve; });
  const providerGate = new Promise<void>((resolve) => { release = resolve; });
  f.provider.reader.fetchItem = async () => { entered(); await providerGate; return raw; };
  const completing = f.handle('/api/open-finance/connect-sessions/complete', 'POST', active.accessToken, { itemId: ITEM_A });
  await providerEntered;
  const cancelled = await f.handle('/api/open-finance/connect-sessions/cancel', 'POST', active.accessToken, {});
  assert(cancelled.ok);
  release();
  assert(!(await completing).ok);
  assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
  assert.equal(f.row('SELECT state FROM app_connect_sessions WHERE id=?', active.id)?.state, 'cancelled');
});

test('concurrent completion cannot use one browser authorization to attach two different Items', { timeout: 3_000 }, async (t) => {
  const f = fixture(t);
  const active = await f.browser((await f.device(OWNER_A)).accessToken);
  const raws = new Map([[ITEM_A, f.item(ITEM_A, active.providerUserId)], [ITEM_B, f.item(ITEM_B, active.providerUserId)]]);
  let release!: () => void, enteredFirst!: () => void, enteredSecond!: () => void;
  const firstEntered = new Promise<void>((resolve) => { enteredFirst = resolve; });
  const secondEntered = new Promise<void>((resolve) => { enteredSecond = resolve; });
  const providerGate = new Promise<void>((resolve) => { release = resolve; });
  let entered = 0;
  f.provider.reader.fetchItem = async (id) => {
    entered += 1;
    if (entered === 1) enteredFirst(); else enteredSecond();
    await providerGate;
    return raws.get(id);
  };
  const first = f.handle('/api/open-finance/connect-sessions/complete', 'POST', active.accessToken, { itemId: ITEM_A });
  await firstEntered;
  const second = f.handle('/api/open-finance/connect-sessions/complete', 'POST', active.accessToken, { itemId: ITEM_B });
  // An implementation may reject the loser before making its provider request.
  await Promise.race([secondEntered, second.then(() => undefined)]);
  release();
  const responses = await Promise.all([first, second]);
  assert.equal(responses.filter((response) => response.ok).length, 1);
  const rows = f.rows('SELECT id FROM app_connections');
  assert.equal(rows.length, 1);
  assert.equal(f.row('SELECT connection_id FROM app_connect_sessions WHERE id=?', active.id)?.connection_id, rows[0].id);
});

test('revocation or device expiry during Connect Token creation never releases the minted token to the browser', { timeout: 3_000 }, async (t) => {
  for (const interruptedBy of ['revocation', 'expiry']) {
    const f = fixture(t);
    const device = await f.device(OWNER_A);
    if (interruptedBy === 'expiry') f.advance(Date.parse(device.expiresAt) - f.now() - 1_000);
    const pending = await f.session(device.accessToken);
    let entered!: () => void, release!: () => void;
    const providerEntered = new Promise<void>((resolve) => { entered = resolve; });
    const providerGate = new Promise<void>((resolve) => { release = resolve; });
    const providerToken = 'synthetic-minted-token-that-cannot-escape-after-revocation';
    f.provider.reader.createConnectToken = async () => {
      entered(); await providerGate; return { accessToken: providerToken };
    };
    const starting = f.handle('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: pending.ticket });
    await providerEntered;
    if (interruptedBy === 'revocation') await f.auth.revoke({ id: device.deviceId, ownerId: OWNER_A });
    else f.advance(1_000);
    release();
    const result = await starting;
    assert.equal(result.status, 401, interruptedBy);
    assert(!(await result.text()).includes(providerToken));
    assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
  }
});

test('an untrusted browser origin cannot redeem a valid ticket or consume it for the legitimate origin', async (t) => {
  const f = fixture(t);
  const pending = await f.session((await f.device(OWNER_A)).accessToken);
  const hostile = request('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: pending.ticket });
  hostile.headers.set('Origin', 'https://untrusted.example');
  const rejected = await f.api.handle(hostile);
  assert.equal(rejected?.status, 403);
  assert.equal(f.provider.calls.length, 0);
  assert.equal(f.row('SELECT state FROM app_connect_sessions WHERE id=?', pending.id)?.state, 'pending');
  const valid = request('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket: pending.ticket });
  valid.headers.set('Origin', ORIGIN);
  assert((await f.api.handle(valid))?.ok);
});

test('session bodies reject wrong media, malformed UTF-8 and byte-limit bypasses before a provider call', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const samples = [
    { contentType: 'text/plain', body: '{}', length: undefined, expected: 415 },
    { contentType: 'application/json', body: new Uint8Array([0xff]), length: undefined, expected: 400 },
    { contentType: 'application/json', body: '[]', length: undefined, expected: 400 },
    { contentType: 'application/json', body: '{}', length: '5000', expected: 413 },
    { contentType: 'application/json', body: JSON.stringify({ connectionId: 'x'.repeat(5_000) }), length: '0', expected: 413 },
  ];
  for (const sample of samples) {
    const response = await f.api.handle(new Request(ORIGIN + '/api/open-finance/connect-sessions', {
      method: 'POST',
      headers: { Authorization: 'Bearer ' + device.accessToken, 'Content-Type': sample.contentType,
        ...(sample.length === undefined ? {} : { 'Content-Length': sample.length }) },
      body: sample.body,
    }));
    assert.equal(response?.status, sample.expected);
  }
  assert.equal(f.provider.calls.length, 0);
  assert.equal(f.rows('SELECT id FROM app_connect_sessions').length, 0);
});

test('partial or in-progress syncs preserve the last authorized account map instead of replacing it', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const connected = await f.connection(device.accessToken);
  const account: BankAccount = { id: ACCOUNT_A, itemId: ITEM_A, name: 'Existing account', type: 'BANK', subtype: null, currency: 'BRL', balanceMinor: 20000 };
  const path = `/api/open-finance/connections/${ITEM_A}/accounts`;
  f.provider.accounts.set(ITEM_A, [account]);
  assert((await f.handle(path, 'GET', device.accessToken)).ok);
  const originalMap = f.rows('SELECT * FROM app_authorized_accounts');
  f.provider.accounts.set(ITEM_A, [{ ...account, id: ACCOUNT_B }]);
  for (const state of [
    { status: 'UPDATED', executionStatus: 'PARTIAL_SUCCESS' },
    { status: 'UPDATING', executionStatus: 'ACCOUNTS_IN_PROGRESS' },
    { status: 'UPDATED', executionStatus: 'SUCCESS', statusDetail: { transactions: { isUpdated: false } } },
  ]) {
    f.provider.items.set(ITEM_A, f.item(ITEM_A, connected.providerUserId, state));
    f.provider.calls.length = 0;
    const response = await f.handle(path, 'GET', device.accessToken);
    assert.equal(response.status, 409);
    assert.equal((await response.json() as { code: string }).code, 'SYNC_NOT_READY');
    assert.deepEqual(f.rows('SELECT * FROM app_authorized_accounts'), originalMap);
    assert.equal(f.provider.calls.filter((call) => call.operation === 'fetchAccounts').length, 0);
  }
});

test('a provider version change on the final page prevents completing a mixed-version snapshot', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const connected = await f.connection(device.accessToken);
  f.provider.accounts.set(ITEM_A, [{ id: ACCOUNT_A, itemId: ITEM_A, name: 'Account', type: 'BANK', subtype: null, currency: 'BRL', balanceMinor: 10000 }]);
  f.provider.transactions.set(ACCOUNT_A, { results: [], nextAfter: 'synthetic_second_page' });
  const path = `/api/open-finance/connections/${ITEM_A}/accounts/${ACCOUNT_A}/transactions`;
  const first = await f.handle(path, 'GET', device.accessToken);
  assert(first.ok);
  const cursor = (await first.json() as { nextCursor: string }).nextCursor;
  assert(cursor);
  const newer = new Date(f.now() + 1_000).toISOString();
  f.provider.reader.fetchTransactionsPage = async (_id, after) => {
    assert.equal(after, 'synthetic_second_page');
    f.provider.items.set(ITEM_A, f.item(ITEM_A, connected.providerUserId, { updatedAt: newer }));
    return { results: [], nextAfter: null };
  };
  const last = await f.handle(path + '?cursor=' + cursor, 'GET', device.accessToken);
  assert.equal(last.status, 409);
  const failure = await last.json() as { code: string; transactions?: unknown[] };
  assert.equal(failure.code, 'SYNC_CHANGED');
  assert.equal(failure.transactions, undefined);
  assert.notEqual(f.row('SELECT provider_updated_at FROM app_authorized_accounts WHERE account_id=?', ACCOUNT_A)?.provider_updated_at, newer);
});

test('an opaque cursor from the previous provider epoch is rejected after a successful account refresh', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const connected = await f.connection(device.accessToken);
  f.provider.accounts.set(ITEM_A, [{ id: ACCOUNT_A, itemId: ITEM_A, name: 'Account', type: 'BANK', subtype: null, currency: 'BRL', balanceMinor: 10000 }]);
  f.provider.transactions.set(ACCOUNT_A, { results: [], nextAfter: 'synthetic_second_page' });
  const path = `/api/open-finance/connections/${ITEM_A}/accounts/${ACCOUNT_A}/transactions`;
  const first = await f.handle(path, 'GET', device.accessToken);
  assert(first.ok);
  const oldCursor = (await first.json() as { nextCursor: string }).nextCursor;
  const newer = new Date(f.now() + 1_000).toISOString();
  f.provider.items.set(ITEM_A, f.item(ITEM_A, connected.providerUserId, { updatedAt: newer }));
  assert((await f.handle(`/api/open-finance/connections/${ITEM_A}/accounts`, 'GET', device.accessToken)).ok);
  assert.equal(f.row('SELECT provider_updated_at FROM app_authorized_accounts WHERE account_id=?', ACCOUNT_A)?.provider_updated_at, newer);
  f.provider.calls.length = 0;
  const stale = await f.handle(path + '?cursor=' + oldCursor, 'GET', device.accessToken);
  assert.equal(stale.status, 400);
  assert.equal((await stale.json() as { code: string }).code, 'INVALID_CURSOR');
  assert.equal(f.provider.calls.filter((call) => call.operation === 'fetchTransactionsPage').length, 0);
  assert((await f.handle(path, 'GET', device.accessToken)).ok);
});

test('a foreign-currency transaction remains explicit on a BRL account without conversion or rejection', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  await f.connection(device.accessToken);
  f.provider.accounts.set(ITEM_A, [{ id: ACCOUNT_A, itemId: ITEM_A, name: 'BRL account', type: 'BANK', subtype: null, currency: 'BRL', balanceMinor: 10000 }]);
  f.provider.transactions.set(ACCOUNT_A, { results: [{
    id: TRANSACTION, accountId: ACCOUNT_A, description: 'Foreign purchase', amountMinor: 250,
    direction: 'DEBIT', status: 'POSTED', currency: 'USD', occurredOn: '2026-11-14', updatedAt: '2026-11-14T12:00:00.000Z',
  }], nextAfter: null });
  const response = await f.handle(`/api/open-finance/connections/${ITEM_A}/accounts/${ACCOUNT_A}/transactions`, 'GET', device.accessToken);
  assert(response.ok);
  const body = await response.json() as { transactions: Array<{ amountMinor: number; currency: string }>; nextCursor: string | null };
  assert.equal(body.transactions[0].currency, 'USD');
  assert.equal(body.transactions[0].amountMinor, 250);
  assert.equal(body.nextCursor, null);
  assert.equal(f.row('SELECT currency FROM app_authorized_accounts WHERE account_id=?', ACCOUNT_A)?.currency, 'BRL');
});

test('missing or invalid provider versions preserve the authorized map and cannot finish a banking snapshot', async (t) => {
  const f = fixture(t);
  const device = await f.device(OWNER_A);
  const connected = await f.connection(device.accessToken);
  const account: BankAccount = { id: ACCOUNT_A, itemId: ITEM_A, name: 'Existing account', type: 'BANK', subtype: null, currency: 'BRL', balanceMinor: 10000 };
  const path = `/api/open-finance/connections/${ITEM_A}/accounts`;
  f.provider.accounts.set(ITEM_A, [account]);
  assert((await f.handle(path, 'GET', device.accessToken)).ok);
  const originalMap = f.rows('SELECT * FROM app_authorized_accounts');
  f.provider.accounts.set(ITEM_A, [{ ...account, id: ACCOUNT_B }]);
  for (const updatedAt of [undefined, null, 'not-a-provider-date', '0', '2026-02-30T00:00:00Z']) {
    f.provider.items.set(ITEM_A, f.item(ITEM_A, connected.providerUserId, { updatedAt }));
    f.provider.calls.length = 0;
    const response = await f.handle(path, 'GET', device.accessToken);
    assert.equal(response.status, 409);
    assert.equal((await response.json() as { code: string }).code, 'SYNC_NOT_READY');
    assert.deepEqual(f.rows('SELECT * FROM app_authorized_accounts'), originalMap);
    assert.equal(f.provider.calls.filter((call) => call.operation === 'fetchAccounts').length, 0);
  }
});

test('cleanup bounds temporary-record deletion while preserving active credentials and durable ownership history', async (t) => {
  const f = fixture(t);
  const day = 24 * 60 * 60_000;
  const device = await f.device(OWNER_A);
  await f.connection(device.accessToken);
  const activeSession = await f.browser(device.accessToken);
  const liveCode = await f.code(OWNER_A, day);
  const graceCode = await f.code(OWNER_A, -day / 2);
  const expiredCode = await f.code(OWNER_A, -2 * day);
  f.sqlite.prepare('INSERT INTO app_owners (client_id,id,created_at) VALUES (?,?,?)').run(CLIENT, OWNER_B, f.now() - 120 * day);
  const oldDevice = crypto.randomUUID(), oldSession = crypto.randomUUID();
  f.sqlite.prepare(`INSERT INTO app_devices
    (client_id,id,owner_id,token_hash,device_name,created_at,expires_at) VALUES (?,?,?,?,?,?,?)`)
    .run(CLIENT, oldDevice, OWNER_B, await tokenHash(randomToken()), 'Expired old phone', f.now() - 120 * day, f.now() - 31 * day);
  f.sqlite.prepare(`INSERT INTO app_connect_sessions
    (client_id,id,owner_id,device_id,ticket_hash,provider_user_id,state,created_at,expires_at)
    VALUES (?,?,?,?,?,?,'completed',?,?)`)
    .run(CLIENT, oldSession, OWNER_B, oldDevice, await tokenHash(randomToken()), 'katto:' + OWNER_B + ':' + oldSession, f.now() - 60 * day, f.now() - 31 * day);
  f.sqlite.prepare(`INSERT INTO app_connections
    (client_id,id,owner_id,provider_user_id,source_session,institution_name,status,observed_at,deleted_at)
    VALUES (?,?,?,?,?,?,'UPDATED',?,?)`)
    .run(CLIENT, ITEM_B, OWNER_B, 'katto:' + OWNER_B + ':' + oldSession, oldSession, 'Removed historical bank', f.now() - 60 * day, f.now() - 60 * day);
  f.sqlite.prepare(`INSERT INTO item_observations
    (client_id,item_id,status,execution_status,observed_at) VALUES (?,?,'UPDATED','SUCCESS',?)`)
    .run(CLIENT, ITEM_B, f.now() - 60 * day);
  f.sqlite.prepare(`INSERT INTO webhook_events
    (client_id,event_id,event,item_id,state,available_at,created_at,updated_at)
    VALUES (?,?,'item/updated',?,'completed',?,?,?)`)
    .run(CLIENT, crypto.randomUUID(), ITEM_B, f.now() - 60 * day, f.now() - 60 * day, f.now() - 60 * day);
  const cursor = f.sqlite.prepare(`INSERT INTO app_page_cursors
    (client_id,token_hash,owner_id,connection_id,account_id,upstream_after,expires_at) VALUES (?,?,?,?,?,?,?)`);
  for (let index = 0; index < 501; index += 1) {
    cursor.run(CLIENT, 'synthetic-expired-cursor-' + index, OWNER_A, ITEM_A, ACCOUNT_A, 'expired_page', f.now() - 1);
  }
  const liveCursor = await tokenHash(randomToken());
  cursor.run(CLIENT, liveCursor, OWNER_A, ITEM_A, ACCOUNT_A, 'live_page', f.now() + day);
  f.sqlite.prepare(`INSERT INTO app_rate_limits(client_id,limit_key,window_start,used,updated_at)
    VALUES (?,?,?,1,?)`).run(CLIENT, 'old-synthetic-limit', f.now() - 2 * day, f.now() - 2 * day);
  await f.auth.limit('active-synthetic-limit', 3);
  const owners = f.rows('SELECT * FROM app_owners ORDER BY id');
  const connections = f.rows('SELECT * FROM app_connections ORDER BY id');
  const observations = f.rows('SELECT * FROM item_observations');
  const events = f.rows('SELECT * FROM webhook_events');

  await cleanupOpenFinance(f.env, f.now());

  assert.deepEqual(f.rows('SELECT * FROM app_owners ORDER BY id'), owners);
  assert.deepEqual(f.rows('SELECT * FROM app_connections ORDER BY id'), connections);
  assert.deepEqual(f.rows('SELECT * FROM item_observations'), observations);
  assert.deepEqual(f.rows('SELECT * FROM webhook_events'), events);
  assert.equal(f.rows('SELECT * FROM app_page_cursors WHERE expires_at<?', f.now()).length, 1);
  assert(f.row('SELECT * FROM app_page_cursors WHERE token_hash=?', liveCursor));
  assert.equal(f.row('SELECT * FROM app_pair_codes WHERE code_hash=?', await tokenHash(expiredCode)), undefined);
  assert(f.row('SELECT * FROM app_pair_codes WHERE code_hash=?', await tokenHash(graceCode)));
  assert(f.row('SELECT * FROM app_pair_codes WHERE code_hash=?', await tokenHash(liveCode)));
  assert.equal(f.row('SELECT * FROM app_connect_sessions WHERE id=?', oldSession), undefined);
  assert(f.row('SELECT * FROM app_connect_sessions WHERE id=?', activeSession.id));
  assert.equal(f.row('SELECT * FROM app_devices WHERE id=?', oldDevice), undefined);
  assert(await f.auth.authenticate(request('/', 'GET', device.accessToken)));
  assert.equal(f.row('SELECT * FROM app_rate_limits WHERE limit_key=?', 'old-synthetic-limit'), undefined);
  assert(f.row('SELECT * FROM app_rate_limits WHERE limit_key=?', 'active-synthetic-limit'));
});


test('a revoked device cannot receive a delayed provider response', async (t) => {
  const f = fixture(t);
  const d = await f.device(OWNER_A);
  await f.connection(d.accessToken);
  f.provider.reader.fetchAccounts = async () => {
    assert((await f.handle('/api/devices/current', 'DELETE', d.accessToken)).ok);
    return [];
  };
  const response = await f.handle(`/api/open-finance/connections/${ITEM_A}/accounts`, 'GET', d.accessToken);
  assert.equal(response.status, 401);
  assert.equal(f.rows('SELECT * FROM app_authorized_accounts').length, 0);
});

test('existing personal MeuPluggy Item syncs only for its explicitly linked owner and detaches locally', async (t) => {
  const f = fixture(t);
  const owner = await f.device(OWNER_A), other = await f.device(OWNER_B);
  const raw = f.item(ITEM_A, '', { clientUserId: null, connector: { id: 200, name: 'MeuPluggy' } });
  const root = '/api/open-finance/connections';
  const path = root + '/' + ITEM_A;
  f.provider.items.set(ITEM_A, raw);
  const stale = new Date(f.now() - 1000).toISOString();
  await f.api.observeItem(raw);
  assert.equal(f.rows('SELECT id FROM app_connections').length, 0);
  f.sqlite.prepare(`INSERT INTO app_connections
    (client_id,id,owner_id,provider_user_id,source_session,institution_name,status,provider_updated_at,observed_at)
    VALUES (?,?,?,?,?,'MeuPluggy','UPDATED',?,?)`).run(CLIENT, ITEM_A, OWNER_A, LINKED_MEUPLUGGY, 'admin', stale, f.now());
  await f.api.observeItem(raw);
  assert.equal(f.row('SELECT execution_status FROM app_connections')?.execution_status, 'SUCCESS');
  assert.equal((await f.handle(path + '/accounts', 'GET', other.accessToken)).status, 404);
  f.provider.accounts.set(ITEM_A, [{ id: ACCOUNT_A, itemId: ITEM_A, name: 'Conta', currency: 'BRL', type: 'BANK', subtype: null, balanceMinor: 1000 }]);
  const accounts = await f.handle(path + '/accounts', 'GET', owner.accessToken);
  assert.equal(accounts.status, 200);
  assert.equal((await accounts.json() as { accounts: unknown[] }).accounts.length, 1);
  assert.equal((await f.handle(path + '/accounts/' + ACCOUNT_A + '/transactions', 'GET', owner.accessToken)).status, 200);
  assert.equal((await f.handle('/api/open-finance/connect-sessions', 'POST', owner.accessToken, { connectionId: ITEM_A })).status, 409);
  f.provider.items.set(ITEM_A, { ...raw, clientUserId: 'other-user' });
  assert.equal((await f.handle(path + '/accounts', 'GET', owner.accessToken)).status, 403);
  f.provider.items.set(ITEM_A, { ...raw, connector: {id: 1} });
  assert.equal((await f.handle(path + '/accounts', 'GET', owner.accessToken)).status, 502);
  assert.equal((await f.handle(path, 'DELETE', owner.accessToken)).status, 200);
  assert(!f.provider.calls.some(call => call.operation === 'deleteItem'));
  await f.api.observeItem(raw);
  assert.equal((await f.handle(path + '/accounts', 'GET', owner.accessToken)).status, 404);
});
