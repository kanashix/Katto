import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createPluggyReader, PLUGGY_OAUTH_REDIRECT_URI, ProviderError } from '../src/provider';
import { amountMinor } from '../src/bank-normalizers';

const ITEM = '12345678-abcd-4321-9876-0123456789ab';
const ACCOUNT = '22345678-abcd-4321-9876-0123456789ab';
const OTHER = '32345678-abcd-4321-9876-0123456789ab';
const TRANSACTION = '42345678-abcd-4321-9876-0123456789ab';
const credentials = { clientId: 'abcdefab-1234-4321-9876-0123456789ab', clientSecret: 'synthetic-private-client-secret' };
const json = (value: unknown, status = 200) => new Response(JSON.stringify(value), { status });
const account = (overrides: object = {}) => ({ id: ACCOUNT, itemId: ITEM, name: 'Conta principal', type: 'BANK', subtype: 'CHECKING_ACCOUNT', currencyCode: 'BRL', balance: 2100.29, owner: 'private-owner-not-returned', number: 'private-number-not-returned', ...overrides });
const transaction = (overrides: object = {}) => ({ id: TRANSACTION, accountId: ACCOUNT, description: 'Mercado', amount: -0.29, type: 'DEBIT', status: 'POSTED', currencyCode: 'BRL', date: '2026-11-14T00:00:00.000Z', updatedAt: '2026-11-14T12:34:56-03:00', paymentData: { private: 'not-returned' }, ...overrides });

function fakeProvider(payload: unknown) {
  const calls: { url: string; init: RequestInit }[] = [];
  const request: typeof fetch = async (input, init) => {
    calls.push({ url: String(input), init: init! });
    return String(input).endsWith('/auth') ? json({ apiKey: 'synthetic-api-key' }) : json(payload);
  };
  return { reader: createPluggyReader(credentials, request), calls };
}
function invalidProvider(error: unknown): boolean {
  assert(error instanceof ProviderError);
  assert.equal(error.code, 'invalid_provider_response');
  assert(!String(error).includes('private'));
  return true;
}

test('decimal cents are exact and unsupported precision, nonnumbers and overflow fail closed', () => {
  for (const [input, expected] of [[0.29, 29], [1.01, 101], [-12.34, -1234], [0, 0], [90_000_000_000, 9_000_000_000_000]]) {
    assert.equal(amountMinor(input), expected);
  }
  for (const value of [0.001, 1.005, 90_000_000_000.01, Infinity, NaN, '0.29', null, undefined]) assert.throws(() => amountMinor(value));
});

test('a Connect Token carries only the server identity and approved options and returns no provider extras', async () => {
  const { reader, calls } = fakeProvider({ accessToken: 'synthetic-limited-connect-token', apiKey: 'not-returned', clientSecret: 'not-returned' });
  assert.deepEqual(await reader.createConnectToken('katto:owner:attempt'), { accessToken: 'synthetic-limited-connect-token' });
  assert.equal(calls[1].url, 'https://api.pluggy.ai/connect_token');
  assert.equal(calls[1].init.method, 'POST');
  assert.deepEqual(JSON.parse(String(calls[1].init.body)), { options: { clientUserId: 'katto:owner:attempt', avoidDuplicates: true } });
  assert.equal(new Headers(calls[1].init.headers).get('X-API-KEY'), 'synthetic-api-key');
  await reader.createConnectToken('katto:owner:attempt', ITEM.toUpperCase(), PLUGGY_OAUTH_REDIRECT_URI);
  assert.deepEqual(JSON.parse(String(calls[2].init.body)), { itemId: ITEM, options: { clientUserId: 'katto:owner:attempt', avoidDuplicates: true, oauthRedirectUri: PLUGGY_OAUTH_REDIRECT_URI } });
});

test('Connect identity, reconnect IDs and redirect overrides are validated before auth', async () => {
  const { reader, calls } = fakeProvider({ accessToken: 'unused' });
  for (const identity of ['', 'owner with space', 'owner\nsecret', 'x'.repeat(161)]) await assert.rejects(() => reader.createConnectToken(identity), invalidProvider);
  await assert.rejects(() => reader.createConnectToken('owner', '../items'), invalidProvider);
  for (const redirect of ['https://untrusted.invalid', PLUGGY_OAUTH_REDIRECT_URI + '?other=1', 'http://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev/open-finance/oauth-return']) {
    await assert.rejects(() => reader.createConnectToken('owner', undefined, redirect), invalidProvider);
  }
  assert.equal(calls.length, 0);
});

test('invalid or multiline Connect Tokens never reach the frontend result', async () => {
  for (const accessToken of ['', null, undefined, 1, 'token\nother', 'x'.repeat(32 * 1024 + 1)]) {
    await assert.rejects(() => fakeProvider({ accessToken }).reader.createConnectToken('owner'), invalidProvider);
  }
});

test('accounts retain signed balances and currency while discarding personal identity fields', async () => {
  const { reader, calls } = fakeProvider({ page: 1, totalPages: 1, total: 1, results: [account({ balance: -0.29 })] });
  assert.deepEqual(await reader.fetchAccounts(ITEM.toUpperCase()), [{ id: ACCOUNT, itemId: ITEM, name: 'Conta principal', type: 'BANK', subtype: 'CHECKING_ACCOUNT', currency: 'BRL', balanceMinor: -29 }]);
  assert.equal(calls[1].url, `https://api.pluggy.ai/accounts?itemId=${ITEM}`);
  assert(!JSON.stringify(await reader.fetchAccounts(ITEM)).includes('private'));
});

test('foreign account currencies remain explicit without invented conversion', async () => {
  assert.equal((await fakeProvider({ results: [account({ currencyCode: 'USD' })] }).reader.fetchAccounts(ITEM))[0].currency, 'USD');
});

test('an empty collection is valid even when the provider reports zero total pages', async () => {
  assert.deepEqual(await fakeProvider({ page: 1, totalPages: 0, total: 0, results: [] }).reader.fetchAccounts(ITEM), []);
  assert.deepEqual(await fakeProvider({ results: [], next: null }).reader.fetchTransactionsPage(ACCOUNT), { results: [], nextAfter: null });
});

test('accounts from another Item, duplicates, malformed values and partial collections fail atomically', async () => {
  const bad = [
    { results: [account({ itemId: OTHER })] },
    { results: [account(), account()] },
    { results: [account({ balance: '100' })] },
    { results: [account({ type: 'OTHER' })] },
    { results: [account({ currencyCode: null })] },
    { results: [account({ currencyCode: 'BRL\n' })] },
    { results: [account({ subtype: 'CHECKING_ACCOUNT\n' })] },
    { results: [account({ name: '' })] },
    { page: 1, totalPages: 2, total: 2, results: [account()] },
    { total: 2, results: [account()] },
    { results: Array.from({ length: 101 }, () => account()) },
  ];
  for (const payload of bad) await assert.rejects(() => fakeProvider(payload).reader.fetchAccounts(ITEM), invalidProvider);
});

test('v2 transactions expose magnitude plus direction and preserve the provider civil date', async () => {
  const cursor = 'a/b+c=';
  const next = `?accountId=${ACCOUNT}&after=${encodeURIComponent(cursor)}`;
  const { reader, calls } = fakeProvider({ results: [transaction()], next });
  assert.deepEqual(await reader.fetchTransactionsPage(ACCOUNT), {
    results: [{ id: TRANSACTION, accountId: ACCOUNT, description: 'Mercado', amountMinor: 29, direction: 'DEBIT', status: 'POSTED', currency: 'BRL', occurredOn: '2026-11-14', updatedAt: '2026-11-14T15:34:56.000Z' }],
    nextAfter: cursor,
  });
  assert.equal(calls[1].url, `https://api.pluggy.ai/v2/transactions?accountId=${ACCOUNT}`);
  await reader.fetchTransactionsPage(ACCOUNT, 'previous-cursor');
  const url = new URL(calls[2].url);
  assert.equal(url.origin, 'https://api.pluggy.ai');
  assert.equal(url.pathname, '/v2/transactions');
  assert.equal(url.searchParams.get('accountId'), ACCOUNT);
  assert.equal(url.searchParams.get('after'), 'previous-cursor');
  await assert.rejects(() => reader.fetchTransactionsPage(ACCOUNT, cursor), invalidProvider);
});

test('currency falls back only to the explicitly supplied account currency', async () => {
  const payload = { results: [transaction({ currencyCode: undefined, type: 'CREDIT', amount: 12.34, status: 'PENDING' })], next: null };
  await assert.rejects(() => fakeProvider(payload).reader.fetchTransactionsPage(ACCOUNT), invalidProvider);
  const page = await fakeProvider(payload).reader.fetchTransactionsPage(ACCOUNT, undefined, 'USD');
  assert.equal(page.results[0].currency, 'USD');
  assert.equal(page.results[0].amountMinor, 1234);
  assert.equal(page.results[0].direction, 'CREDIT');
  assert.equal(page.results[0].status, 'PENDING');
});

test('transactions preserve optional category and operation codes without forwarding payment participants', async () => {
  const row = transaction({
    categoryId: '05080000',
    category: 'Transfer - TED',
    operationType: 'TED',
    paymentData: { payer: { documentNumber: 'synthetic-id' }, referenceNumber: 'synthetic-reference' },
  });
  const page = await fakeProvider({ results: [row], next: null }).reader.fetchTransactionsPage(ACCOUNT);
  const [result] = page.results;
  assert.equal(result.categoryId, '05080000');
  assert.equal(result.category, 'Transfer - TED');
  assert.equal(result.operationType, 'TED');
  assert.equal(result.direction, 'DEBIT');
  assert(!JSON.stringify(result).includes('synthetic-'));

  const paymentPage = await fakeProvider({
    results: [transaction({ category: null, categoryId: null, operationType: 'PAGAMENTO_FATURA', type: 'CREDIT' })],
    next: null,
  }).reader.fetchTransactionsPage(ACCOUNT);
  assert.equal(paymentPage.results[0].operationType, 'PAGAMENTO_FATURA');
  assert.equal(paymentPage.results[0].category, undefined);
  assert.equal(paymentPage.results[0].categoryId, undefined);

  const insurancePage = await fakeProvider({
    results: [transaction({ categoryId: '200100000', category: 'Life insurance' })],
    next: null,
  }).reader.fetchTransactionsPage(ACCOUNT);
  assert.equal(insurancePage.results[0].categoryId, '200100000');
});

test('malformed category metadata and new operation codes do not discard a valid transaction', async () => {
  const source = transaction({
    category: 'Mercado\nDados alheios',
    categoryId: '05080000\n',
    operationType: 'FUTURE_OPERATION',
  });
  const { results } = await fakeProvider({ results: [source], next: null }).reader.fetchTransactionsPage(ACCOUNT);
  assert.equal(results.length, 1);
  assert.equal(results[0].amountMinor, 29);
  assert(!Object.hasOwn(results[0], 'category'));
  assert(!Object.hasOwn(results[0], 'categoryId'));
  assert(!Object.hasOwn(results[0], 'operationType'));
});

test('input account IDs and opaque cursors cannot create another path or inject a query', async () => {
  const { reader, calls } = fakeProvider({ results: [], next: null });
  for (const id of ['../auth', ACCOUNT + '?other=1', 'https://untrusted.invalid', ACCOUNT + '\n']) {
    await assert.rejects(() => reader.fetchAccounts(id), invalidProvider);
    await assert.rejects(() => reader.fetchTransactionsPage(id), invalidProvider);
    await assert.rejects(() => reader.deleteItem(id), invalidProvider);
  }
  for (const cursor of ['', '?accountId=' + ACCOUNT, 'https://untrusted.invalid', 'cursor&accountId=' + OTHER, 'cursor\nother', 'cursor\n', 'x'.repeat(4097)]) {
    await assert.rejects(() => reader.fetchTransactionsPage(ACCOUNT, cursor), invalidProvider);
  }
  assert.equal(calls.length, 0);
});

test('provider next cursors cannot switch origin, account, parameters or duplicate keys', async () => {
  const cursors = [
    `https://untrusted.invalid/?accountId=${ACCOUNT}&after=abc`,
    `/v2/transactions?accountId=${ACCOUNT}&after=abc`,
    `?accountId=${OTHER}&after=abc`,
    `?accountId=${ACCOUNT}&after=abc&accountId=${OTHER}`,
    `?accountId=${ACCOUNT}&after=abc&after=def`,
    `?accountId=${ACCOUNT}&after=abc&other=1`,
    `?accountId=${ACCOUNT}&after=abc#other`,
    `?accountId=${ACCOUNT}&after=`,
  ];
  for (const next of cursors) await assert.rejects(() => fakeProvider({ results: [], next }).reader.fetchTransactionsPage(ACCOUNT), invalidProvider);
});

test('invalid dates, directions, statuses, amounts, account links and duplicate records reject the page', async () => {
  for (const overrides of [
    { date: '2026-02-30T00:00:00Z' }, { date: '2026-11-14T24:00:00Z' }, { date: '2026-11-14' },
    { updatedAt: '2026-11-14T00:00:00+24:00' }, { updatedAt: '2026-11-14T00:00:00Z\n' }, { updatedAt: null },
    { amount: 1.005 }, { type: 'UNKNOWN' }, { status: 'UNKNOWN' }, { accountId: OTHER }, { currencyCode: 'brl' }, { currencyCode: 'BRL\n' },
  ]) await assert.rejects(() => fakeProvider({ results: [transaction(overrides)], next: null }).reader.fetchTransactionsPage(ACCOUNT), invalidProvider);
  await assert.rejects(() => fakeProvider({ results: [transaction(), transaction()], next: null }).reader.fetchTransactionsPage(ACCOUNT), invalidProvider);
  await assert.rejects(() => fakeProvider({ results: Array.from({ length: 501 }, () => transaction()), next: null }).reader.fetchTransactionsPage(ACCOUNT), invalidProvider);
});

test('bank lists accept responses above the old Item cap but reject declared and streamed bodies above 1 MiB', async () => {
  const large = { results: [account()], padding: 'x'.repeat(300 * 1024) };
  assert.equal((await fakeProvider(large).reader.fetchAccounts(ITEM)).length, 1);
  for (const declared of [true, false]) {
    let cancelled = false;
    const request: typeof fetch = async input => String(input).endsWith('/auth') ? json({ apiKey: 'synthetic-api-key' })
      : new Response(new ReadableStream({ start(controller) { if (!declared) controller.enqueue(new Uint8Array(1024 * 1024 + 1)); }, cancel() { cancelled = true; } }), declared ? { headers: { 'Content-Length': String(1024 * 1024 + 1) } } : undefined);
    await assert.rejects(() => createPluggyReader(credentials, request).fetchAccounts(ITEM), invalidProvider);
    assert.equal(cancelled, true);
  }
});

test('DELETE handles empty 200 and 204 results without decoding or leaking the body', async () => {
  for (const status of [200, 204]) {
    const calls: { url: string; method: string | undefined }[] = [];
    const request: typeof fetch = async (input, init) => {
      calls.push({ url: String(input), method: init?.method });
      return String(input).endsWith('/auth') ? json({ apiKey: 'synthetic-api-key' }) : new Response(null, { status });
    };
    assert.equal(await createPluggyReader(credentials, request).deleteItem(ITEM.toUpperCase()), undefined);
    assert.deepEqual(calls[1], { url: `https://api.pluggy.ai/items/${ITEM}`, method: 'DELETE' });
  }
});

test('card installments expose only valid dates and counts, never card or financing details', async () => {
  const read = async (metadata: object) => {
    const { reader } = fakeProvider({ next: null, results: [transaction({ creditCardMetadata: metadata })] });
    return (await reader.fetchTransactionsPage(ACCOUNT)).results[0].installments;
  };
  assert.deepEqual(await read({
    installmentNumber: 2, totalInstallments: 6, purchaseDate: '2026-10-20T00:00:00.000Z',
    billForecastDate: '2026-11', cardNumber: 'not-returned', totalAmount: 500.00, billId: ITEM,
  }), { number: 2, total: 6, purchaseDate: '2026-10-20', billMonth: '2026-11' });
  assert.deepEqual(await read({
    paymentType: 'INSTALLMENT', installmentNumber: 9, totalInstallments: 3,
    billForecastDate: '2026-99', purchaseDate: '2026-02-31',
  }), { total: 3 });
  assert.deepEqual(await read({ paymentType: 'A_PRAZO' }), {});
  assert.equal(await read({ paymentType: 'SINGLE', totalInstallments: 4 }), undefined);
  assert.equal(await read({ otherCreditsType: 'BILL_INSTALLMENT', installmentNumber: 2, totalInstallments: 6 }), undefined);
});
