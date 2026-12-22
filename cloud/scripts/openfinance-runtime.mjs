import assert from 'node:assert/strict';
import { createHash, randomBytes } from 'node:crypto';
import { mkdtemp, readFile, readdir, rm, writeFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { exportJWK, generateKeyPair, SignJWT } from 'jose';

// Synthetic fixtures only. The outbound service below replaces every network
// request; this smoke cannot reach Pluggy or any financial institution.
const require = createRequire(import.meta.url);
const wranglerRequire = createRequire(require.resolve('wrangler/package.json'));
const { build } = wranglerRequire('esbuild');
const { Miniflare, Log, LogLevel, Response: RuntimeResponse, convertV4MiniflareOptions } = wranglerRequire('miniflare');
const directory = fileURLToPath(new URL('..', import.meta.url));
const ORIGIN = 'https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev';
const CLIENT = '11111111-1111-4111-8111-111111111111';
const OWNER = 'aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa';
const ITEM = '33333333-3333-4333-8333-333333333333';
const ACCOUNT = '55555555-5555-4555-8555-555555555555';
const TRANSACTION = '77777777-7777-4777-8777-777777777777';
const TRANSACTION_TWO = '88888888-8888-4888-8888-888888888888';
const CLIENT_SECRET = 'synthetic-runtime-provider-secret';
const API_KEY = 'synthetic-runtime-provider-api-key';
const CONNECT_TOKEN = 'synthetic-limited-connect-token';
const PRIVATE_FIELD = 'synthetic-personal-field-must-not-be-returned-or-persisted';
const AUTH_ISSUER = 'https://runtime-fixture.cloudflareaccess.com';
const AUTH_AUDIENCE = 'e'.repeat(64);
const AUTH_EMAIL = 'owner@example.test';
const hash = value => createHash('sha256').update(value).digest('hex');
const fixtureJson = value => new RuntimeResponse(JSON.stringify(value), { headers: { 'Content-Type': 'application/json' } });

async function smoke() {
  const temporary = await mkdtemp(join(tmpdir(), 'katto-openfinance-runtime-'));
  let runtime, providerUserId, sessionId;
  const timestamp = new Date().toISOString();
  const outbound = [], fixtureFailures = [], checks = {};
  let assetCalls = 0;
  try {
    const signing = await generateKeyPair('RS256');
    const signingKey = { ...await exportJWK(signing.publicKey), kid: 'fixture-key', alg: 'RS256', use: 'sig' };
    const bundled = await build({ entryPoints: [join(directory, 'src/index.ts')],
      bundle: true, write: false, format: 'esm', platform: 'browser', target: 'es2022', logLevel: 'silent' });
    const scriptPath = join(temporary, 'openfinance-worker.mjs');
    await writeFile(scriptPath, bundled.outputFiles[0].text, { mode: 0o600 });
    const options = {
      name: 'katto-openfinance-runtime', modules: true, scriptPath,
      rootPath: temporary, modulesRoot: temporary, compatibilityDate: '2026-11-13',
      host: '127.0.0.1', port: 0, cf: false, telemetry: { enabled: false },
      log: new Log(LogLevel.NONE), logRequests: false, unsafeRuntimeEnv: {},
      resourcePersistencePath: join(temporary, 'state'), resourceTmpPath: join(temporary, 'tmp'),
      d1Databases: { DB: 'synthetic-openfinance-database' },
      queueProducers: { EVENTS: 'synthetic-openfinance-queue' },
      // No consumers: the original webhook is exercised only without a secret.
      bindings: { DEVICE_PAIRING_ENABLED: 'true', CLIENT_ID: CLIENT, CLIENT_SECRET,
        PLUGGY_WEBHOOK_SECRET: 'synthetic-runtime-webhook-secret-not-for-live',
        AUTH_PROVIDER: 'cloudflare-access', AUTH_TEAM_DOMAIN: AUTH_ISSUER, AUTH_AUDIENCE,
        AUTH_ALLOWED_EMAIL_SHA256: hash(AUTH_EMAIL) },
      serviceBindings: { ASSETS: request => {
        assetCalls++;
        assert.equal(new URL(request.url).pathname, '/Satoshi-Variable.woff2');
        return new RuntimeResponse('synthetic-font-fixture', { headers: { 'Content-Type': 'font/woff2' } });
      } },
      outboundService: async request => {
        const url = new URL(request.url);
        outbound.push({ method: request.method, path: url.pathname });
        if (url.origin === AUTH_ISSUER && url.pathname === '/cdn-cgi/access/certs' && request.method === 'GET') {
          assert.equal(request.headers.get('Cf-Access-Jwt-Assertion'), null);
          return fixtureJson({ keys: [signingKey] });
        }
        if (url.origin !== 'https://api.pluggy.ai') {
          fixtureFailures.push('Unexpected outbound origin.'); return new RuntimeResponse(null, { status: 503 });
        }
        if (url.pathname === '/auth' && request.method === 'POST') {
          const body = await request.json();
          assert.deepEqual(body, { clientId: CLIENT, clientSecret: CLIENT_SECRET });
          assert.equal(request.headers.get('X-API-KEY'), null);
          return fixtureJson({ apiKey: API_KEY });
        }
        if (request.headers.get('X-API-KEY') !== API_KEY) {
          fixtureFailures.push('Missing synthetic provider authorization.'); return new RuntimeResponse(null, { status: 401 });
        }
        if (url.pathname === '/connect_token' && request.method === 'POST') {
          const body = await request.json();
          providerUserId = `katto:${OWNER}:${sessionId}`;
          assert.deepEqual(body, { options: { clientUserId: providerUserId, avoidDuplicates: true,
            oauthRedirectUri: ORIGIN + '/open-finance/oauth-return' } });
          return fixtureJson({ accessToken: CONNECT_TOKEN });
        }
        if (url.pathname === `/items/${ITEM}` && request.method === 'GET') {
          assert(providerUserId);
          return fixtureJson({ id: ITEM, clientUserId: providerUserId, status: 'UPDATED', executionStatus: 'SUCCESS',
            error: null, statusDetail: null, updatedAt: timestamp,
            connector: { name: 'Synthetic bank', isSandbox: false } });
        }
        if (url.pathname === '/accounts' && request.method === 'GET') {
          assert.equal(url.searchParams.get('itemId'), ITEM);
          return fixtureJson({ page: 1, total: 1, totalPages: 1, results: [{ id: ACCOUNT, itemId: ITEM, name: 'Synthetic account',
            type: 'BANK', subtype: 'CHECKING_ACCOUNT', balance: 123.45, currencyCode: 'BRL',
            owner: PRIVATE_FIELD, taxNumber: PRIVATE_FIELD, number: PRIVATE_FIELD }] });
        }
        if (url.pathname === '/v2/transactions' && request.method === 'GET') {
          assert.equal(url.searchParams.get('accountId'), ACCOUNT);
          const second = url.searchParams.get('after') === 'synthetic_after_page_2';
          assert(url.searchParams.get('after') === null || second);
          return fixtureJson({ results: [{ id: second ? TRANSACTION_TWO : TRANSACTION, accountId: ACCOUNT,
            description: second ? 'Synthetic credit' : 'Synthetic purchase', amount: second ? 10 : -0.29,
            type: second ? 'CREDIT' : 'DEBIT', status: 'POSTED', currencyCode: 'BRL',
            date: '2026-11-14T00:00:00.000Z', updatedAt: timestamp, paymentData: { participant: PRIVATE_FIELD } }],
            next: second ? null : `?accountId=${ACCOUNT}&after=synthetic_after_page_2` });
        }
        fixtureFailures.push('Unexpected provider route or method.');
        return new RuntimeResponse(null, { status: 503 });
      },
    };
    runtime = new Miniflare(typeof convertV4MiniflareOptions === 'function' ? convertV4MiniflareOptions(options) : options);
    const db = await runtime.getD1Database('DB');
    const migrationDirectory = join(directory, 'migrations');
    const migrations = (await readdir(migrationDirectory)).filter(name => /^\d+.*\.sql$/.test(name)).sort();
    assert(migrations.includes('0001_inbox.sql') && migrations.includes('0002_openfinance.sql')
      && migrations.includes('0003_email_login.sql'));
    for (const file of migrations) {
      const sql = await readFile(join(migrationDirectory, file), 'utf8');
      for (const statement of sql.split(';').map(part => part.trim()).filter(Boolean)) await db.prepare(statement).run();
    }

    async function call(path, method = 'GET', token, body, headers = {}) {
      const response = await runtime.dispatchFetch(ORIGIN + path, { method,
        headers: { 'CF-Connecting-IP': '192.0.2.42', ...(token ? { Authorization: 'Bearer ' + token } : {}),
          ...(body === undefined ? {} : { 'Content-Type': 'application/json' }), ...headers },
        ...(body === undefined ? {} : { body: JSON.stringify(body) }) });
      assert.equal(response.headers.get('Cache-Control'), 'no-store');
      return { response, body: await response.json() };
    }

    checks.webhookUnauthorized = (await call('/api/webhooks/pluggy', 'POST', undefined, {})).response.status;
    assert.equal(checks.webhookUnauthorized, 401);
    checks.unauthorizedBanking = (await call('/api/open-finance/connections')).response.status;
    assert.equal(checks.unauthorizedBanking, 401);
    assert.equal(outbound.length, 0);

    const portal = await runtime.dispatchFetch(ORIGIN + '/open-finance/connect');
    assert.equal(portal.status, 200);
    assert.match(portal.headers.get('Content-Security-Policy'), /frame-ancestors 'none'/);
    assert.equal(portal.headers.get('Referrer-Policy'), 'no-referrer');
    assert((await portal.text()).includes('Conecte seu banco'));
    const font = await runtime.dispatchFetch(ORIGIN + '/open-finance/font.woff2');
    assert.equal(font.headers.get('Content-Type'), 'font/woff2');
    assert.equal(await font.text(), 'synthetic-font-fixture');
    assert.equal(assetCalls, 1);
    checks.portalAndAssetBinding = true;

    const pairCode = randomBytes(32).toString('base64url');
    await db.prepare('INSERT INTO app_owners(client_id,id,created_at) VALUES (?,?,?)').bind(CLIENT, OWNER, Date.now()).run();
    await db.prepare('INSERT INTO app_pair_codes(client_id,code_hash,owner_id,expires_at) VALUES (?,?,?,?)')
      .bind(CLIENT, hash(pairCode), OWNER, Date.now() + 60_000).run();
    const pairAttempts = await Promise.all([0, 1].map(index => call('/api/devices/pair', 'POST', undefined, { code: pairCode, deviceName: 'Synthetic phone ' + index })));
    assert.deepEqual(pairAttempts.map(result => result.response.status).sort(), [200, 401]);
    const pair = pairAttempts.find(result => result.response.ok).body;
    assert.match(pair.accessToken, /^[A-Za-z0-9_-]{43}$/);
    assert.equal((await db.prepare('SELECT COUNT(*) AS count FROM app_devices').first()).count, 1);
    checks.atomicPairing = true;
    assert.equal((await call('/api/devices/pair', 'POST', undefined, { code: pairCode, deviceName: 'Replay' })).response.status, 401);

    const launch = await call('/api/open-finance/connect-sessions', 'POST', pair.accessToken, {});
    assert.equal(launch.response.status, 201);
    sessionId = launch.body.id;
    const sessionUrl = new URL(launch.body.url);
    assert.equal(sessionUrl.origin, ORIGIN);
    const ticket = new URLSearchParams(sessionUrl.hash.slice(1)).get('ticket');
    assert.match(ticket, /^[A-Za-z0-9_-]{43}$/);
    assert.equal(sessionUrl.search, '');
    const boot = await call('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket });
    assert.equal(boot.response.status, 200);
    assert.equal(boot.body.connectToken, CONNECT_TOKEN);
    checks.bootstrapReplay = (await call('/api/open-finance/connect-sessions/bootstrap', 'POST', undefined, { ticket })).response.status;
    assert.equal(checks.bootstrapReplay, 401);
    assert.equal((await call('/api/open-finance/connections', 'GET', boot.body.accessToken)).response.status, 401);
    checks.browserCannotReadBanking = true;

    const completed = await call('/api/open-finance/connect-sessions/complete', 'POST', boot.body.accessToken, { itemId: ITEM });
    assert.equal(completed.response.status, 200, JSON.stringify(completed.body));
    assert.equal(completed.body.connectionId, ITEM);
    assert.equal((await db.prepare('SELECT owner_id FROM app_connections WHERE client_id=? AND id=?').bind(CLIENT, ITEM).first()).owner_id, OWNER);
    const poll = await call('/api/open-finance/connect-sessions/' + sessionId, 'GET', pair.accessToken);
    assert.equal(poll.body.state, 'completed');
    const listed = await call('/api/open-finance/connections', 'GET', pair.accessToken);
    assert.deepEqual(listed.body.connections.map(connection => connection.id), [ITEM]);
    checks.ownedConnection = true;

    const providerCallsBeforeCancellation = outbound.length;
    const lateCancel = await call('/api/open-finance/connect-sessions/cancel', 'POST', boot.body.accessToken, {});
    assert.equal(lateCancel.response.status, 200);
    assert.deepEqual(lateCancel.body, { received: true, connected: true });
    assert.equal(outbound.length, providerCallsBeforeCancellation);
    const stillConnected = await call('/api/open-finance/connections', 'GET', pair.accessToken);
    assert.deepEqual(stillConnected.body.connections.map(connection => connection.id), [ITEM]);
    checks.lateCancellationPreservesConnection = true;

    // The explicit email mapping also preserves an administrative owner's existing Items.
    await db.prepare('INSERT INTO app_email_owners(client_id,email_hash,owner_id) VALUES (?,?,?)')
      .bind(CLIENT, hash(AUTH_EMAIL), OWNER).run();
    const capabilities = await call('/api/open-finance/capabilities');
    assert.equal(capabilities.body.authentication, 'email');
    assert.equal(capabilities.body.ready, true);
    const verifier = randomBytes(32).toString('base64url');
    const state = randomBytes(32).toString('base64url');
    const challenge = createHash('sha256').update(verifier).digest('base64url');
    const login = await call('/api/auth/login-sessions', 'POST', undefined, {
      state, codeChallenge: challenge, deviceName: 'Synthetic email login',
    });
    assert.equal(login.response.status, 201);
    assert.equal(login.body.url, ORIGIN + '/login/email?request=' + login.body.id + '&state=' + state);
    const signedIdentity = await new SignJWT({ email: AUTH_EMAIL })
      .setProtectedHeader({ alg: 'RS256', kid: signingKey.kid }).setIssuer(AUTH_ISSUER)
      .setAudience(AUTH_AUDIENCE).setSubject('synthetic-access-identity').setExpirationTime('5m').sign(signing.privateKey);
    const assertion = { 'Cf-Access-Jwt-Assertion': signedIdentity };
    assert.equal((await runtime.dispatchFetch(login.body.url)).status, 401);
    const loginPage = await runtime.dispatchFetch(login.body.url, { headers: assertion });
    assert.equal(loginPage.status, 200);
    assert.equal(loginPage.headers.get('Cache-Control'), 'no-store');
    assert.match(await loginPage.text(), /Autorizar este aparelho/);
    const grantRequest = { id: login.body.id, state };
    assert.equal((await call('/login/email/approve', 'POST', undefined, grantRequest, assertion)).response.status, 403);
    const grant = await call('/login/email/approve', 'POST', undefined, grantRequest, { ...assertion, Origin: ORIGIN });
    assert.equal(grant.response.status, 200);
    assert.deepEqual(Object.keys(grant.body), ['redirectUrl']);
    const callback = new URL(grant.body.redirectUrl);
    assert.equal(callback.protocol + '//' + callback.host + callback.pathname, 'katto://open-finance/login');
    assert.equal(callback.searchParams.get('request'), login.body.id);
    assert.equal(callback.searchParams.get('state'), state);
    const code = callback.searchParams.get('code');
    assert.match(code, /^[A-Za-z0-9_-]{43}$/);
    const exchange = { id: login.body.id, code, codeVerifier: verifier };
    const issuances = await Promise.all([0, 1].map(() => call('/api/auth/login-sessions/exchange', 'POST', undefined, exchange)));
    assert.deepEqual(issuances.map(result => result.response.status).sort(), [200, 401]);
    const emailGrant = issuances.find(result => result.response.ok).body;
    const emailDevice = emailGrant.accessToken;
    assert.match(emailDevice, /^[A-Za-z0-9_-]{43}$/);
    assert.equal((await db.prepare('SELECT token_hash FROM app_devices WHERE id=?')
      .bind(emailGrant.deviceId).first()).token_hash, hash(emailDevice));
    const emailListed = await call('/api/open-finance/connections', 'GET', emailDevice);
    assert.deepEqual(emailListed.body.connections.map(connection => connection.id), [ITEM]);
    assert.equal((await call('/api/devices/current', 'DELETE', emailDevice)).response.status, 200);
    assert.equal((await call('/api/open-finance/connections', 'GET', emailDevice)).response.status, 401);
    assert.equal(outbound.filter(event => event.path === '/cdn-cgi/access/certs').length, 1);
    checks.emailLoginWithD1 = true;

    const accounts = await call(`/api/open-finance/connections/${ITEM}/accounts`, 'GET', pair.accessToken);
    assert.equal(accounts.response.status, 200, JSON.stringify(accounts.body));
    assert.equal(accounts.body.accounts[0].balanceMinor, 12345);
    assert.equal(accounts.body.accounts[0].connectionId, ITEM);
    assert(!JSON.stringify(accounts.body).includes(PRIVATE_FIELD));
    checks.accountsNormalized = true;
    const transactionPath = `/api/open-finance/connections/${ITEM}/accounts/${ACCOUNT}/transactions`;
    assert.equal(accounts.body.snapshotVersion, timestamp);
    const snapshotHeader = { 'X-Katto-Snapshot': accounts.body.snapshotVersion };
    const missingSnapshot = await call(transactionPath, 'GET', pair.accessToken);
    assert.equal(missingSnapshot.response.status, 400);
    assert.equal(missingSnapshot.body.code, 'SNAPSHOT_REQUIRED');
    const staleSnapshot = await call(transactionPath, 'GET', pair.accessToken, undefined,
      { 'X-Katto-Snapshot': new Date(Date.parse(timestamp) - 1000).toISOString() });
    assert.equal(staleSnapshot.response.status, 409);
    assert.equal(staleSnapshot.body.code, 'SYNC_CHANGED');
    assert.equal(outbound.filter(event => event.path === '/v2/transactions').length, 0);
    checks.transactionSnapshotBound = true;
    const first = await call(transactionPath, 'GET', pair.accessToken, undefined, snapshotHeader);
    assert.equal(first.response.status, 200, JSON.stringify(first.body));
    assert.equal(first.body.transactions[0].amountMinor, 29);
    assert.equal(first.body.transactions[0].direction, 'DEBIT');
    assert.equal(first.body.transactions[0].occurredOn, '2026-11-14');
    assert(!JSON.stringify(first.body).includes(PRIVATE_FIELD));
    assert.match(first.body.nextCursor, /^[A-Za-z0-9_-]{43}$/);
    assert(!JSON.stringify(first.body).includes('synthetic_after_page_2'));
    const second = await call(transactionPath + '?cursor=' + encodeURIComponent(first.body.nextCursor), 'GET', pair.accessToken,
      undefined, snapshotHeader);
    assert.equal(second.response.status, 200, JSON.stringify(second.body));
    assert.equal(second.body.transactions[0].id, TRANSACTION_TWO);
    assert.equal(second.body.transactions[0].direction, 'CREDIT');
    assert.equal(second.body.nextCursor, null);
    checks.cursorPagination = true;

    const stored = await Promise.all([
      'app_devices', 'app_connect_sessions', 'app_connections', 'app_authorized_accounts', 'app_page_cursors',
      'app_email_login_sessions', 'app_email_owners',
    ].map(table => db.prepare('SELECT * FROM ' + table).all()));
    const persisted = JSON.stringify(stored.map(result => result.results));
    for (const value of [pair.accessToken, boot.body.accessToken, boot.body.connectToken, pairCode,
      emailDevice, code, verifier, state, signedIdentity, AUTH_EMAIL, CLIENT_SECRET, API_KEY, PRIVATE_FIELD]) {
      assert(!persisted.includes(value), 'Secret or unnecessary provider field persisted.');
    }
    checks.capabilitiesHashed = true;
    assert.equal((await call('/api/devices/current', 'DELETE', pair.accessToken)).response.status, 200);
    const outboundBeforeRecheck = outbound.length;
    checks.revokedDeviceRead = (await call('/api/open-finance/connections', 'GET', pair.accessToken)).response.status;
    assert.equal(checks.revokedDeviceRead, 401);
    assert.equal((await call('/api/open-finance/connect-sessions/complete', 'POST', boot.body.accessToken, { itemId: ITEM })).response.status, 401);
    assert.equal(outbound.length, outboundBeforeRecheck);
    assert.equal(outbound.filter(call => call.path === '/auth').length, 1);
    assert.equal(fixtureFailures.length, 0);
    assert(outbound.every(call => call.method === 'GET' || call.method === 'POST' && ['/auth', '/connect_token'].includes(call.path)));
    return { ok: true, runtime: 'workerd/Miniflare', migrations, checks, outboundCalls: outbound.length,
      outbound, fixtureFailures, realProviderRequests: 0, bankConnectionCreated: false };
  } finally {
    try { await runtime?.dispose(); }
    finally { await rm(temporary, { recursive: true, force: true }); }
  }
}

try { process.stdout.write(JSON.stringify(await smoke()) + '\n'); }
catch (error) {
  process.stdout.write(JSON.stringify({ ok: false, error: error instanceof Error ? error.message : 'Open Finance runtime smoke failed.' }) + '\n');
  process.exitCode = 1;
}
