import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { test, type TestContext } from 'node:test';
import { URL as NodeURL } from 'node:url';
import { runInNewContext } from 'node:vm';
import { generateKeyPair, SignJWT } from 'jose';
import { DeviceAuthStore, randomToken, tokenHash } from '../src/device-auth';
import { cleanupEmailLogin, createEmailLoginApi } from '../src/email-auth';
import { createLoginIdentityVerifier, getEmailLoginConfig } from '../src/login-identity';
import { PUBLIC_ORIGIN } from '../src/openfinance';
import type { Env } from '../src/types';
import { createD1Fixture } from './d1-fixture';

const clientId = '00000000-0000-4000-8000-000000000011';
const issuer = 'https://katto-example.cloudflareaccess.com';
const audience = 'b'.repeat(64);
const email = 'owner@example.test';
const startPath = '/api/auth/login-sessions';
const approvePath = '/login/email/approve';

async function fixture(t: TestContext) {
  const d1 = createD1Fixture(t);
  d1.sqlite.exec(readFileSync(new NodeURL('../migrations/0003_email_login.sql', import.meta.url), 'utf8'));
  const { privateKey, publicKey } = await generateKeyPair('RS256');
  const env = {
    DB: d1.db, CLIENT_ID: clientId,
    AUTH_PROVIDER: 'cloudflare-access', AUTH_TEAM_DOMAIN: issuer, AUTH_AUDIENCE: audience,
    AUTH_ALLOWED_EMAIL_SHA256: await tokenHash(email),
  } as Env;
  function api(currentEnv = env) {
    const config = getEmailLoginConfig(currentEnv);
    const verifier = config ? createLoginIdentityVerifier(config, d1.now, async () => publicKey) : undefined;
    return createEmailLoginApi(currentEnv, d1.now, verifier).handle;
  }
  function jwt(options: { iss?: string; aud?: string | string[]; exp?: number; sub?: string;
    claims?: Record<string, unknown>; kid?: string; key?: CryptoKey } = {}) {
    const seconds = d1.now() / 1000;
    return new SignJWT({
      email: ' Owner@Example.Test ', email_verified: true, auth_time: seconds - 60,
      ...options.claims,
    }).setProtectedHeader({ alg: 'RS256', ...(options.kid === 'missing' ? {} : { kid: 'synthetic-key' }) })
      .setIssuer(options.iss ?? issuer).setAudience(options.aud ?? audience).setSubject(options.sub ?? 'synthetic-user')
      .setIssuedAt(seconds - 60).setExpirationTime(options.exp ?? seconds + 3600).sign(options.key ?? privateKey);
  }
  async function post(path: string, data: object, headers: Record<string, string> = {}, handle = api()) {
    const response = await handle(new Request(PUBLIC_ORIGIN + path, {
      method: 'POST', headers: { 'Content-Type': 'application/json', ...headers }, body: JSON.stringify(data),
    }));
    assert.ok(response);
    return response;
  }
  async function start(deviceName = 'Android de teste', handle = api()) {
    const codeVerifier = randomToken();
    const state = randomToken();
    const codeChallenge = Buffer.from(await crypto.subtle.digest('SHA-256', new TextEncoder().encode(codeVerifier))).toString('base64url');
    const response = await post(startPath, { codeChallenge, state, deviceName }, undefined, handle);
    assert.equal(response.status, 201);
    assert.equal(response.headers.get('Cache-Control'), 'no-store');
    const result = await response.json<{ id: string; url: string; expiresAt: string }>();
    assert.deepEqual(Object.keys(result).sort(), ['expiresAt', 'id', 'url']);
    assert.equal(result.url, PUBLIC_ORIGIN + '/login/email?request=' + result.id + '&state=' + state);
    assert.equal(Date.parse(result.expiresAt), d1.now() + 600_000);
    return { ...result, state, codeVerifier };
  }
  async function approve(session: { id: string; state: string }, assertion: string, origin = PUBLIC_ORIGIN) {
    return post(approvePath, { id: session.id, state: session.state }, { Origin: origin, 'Cf-Access-Jwt-Assertion': assertion });
  }
  async function codeFrom(response: Response, session: { id: string; state: string }) {
    assert.equal(response.status, 200);
    assert.equal(response.headers.get('Cache-Control'), 'no-store');
    const result = await response.json<{ redirectUrl: string }>();
    assert.deepEqual(Object.keys(result), ['redirectUrl']);
    const callback = new URL(result.redirectUrl);
    assert.equal(callback.protocol + '//' + callback.host + callback.pathname, 'katto://open-finance/login');
    assert.equal(callback.searchParams.get('request'), session.id);
    assert.equal(callback.searchParams.get('state'), session.state);
    const code = callback.searchParams.get('code');
    assert.match(code ?? '', /^[A-Za-z0-9_-]{43}$/);
    return code!;
  }
  const exchange = (session: { id: string; codeVerifier: string }, code: string, codeVerifier = session.codeVerifier) =>
    post(startPath + '/exchange', { id: session.id, code, codeVerifier });
  return { ...d1, env, api, jwt, post, start, approve, codeFrom, exchange };
}

test('Cloudflare email approval produces a one-use PKCE grant and a revocable app device', async (t) => {
  const f = await fixture(t);
  const login = await f.start('<script>alert(1)</script>');
  const jwt = await f.jwt();
  const page = await f.api()(new Request(login.url, { headers: { 'Cf-Access-Jwt-Assertion': jwt } }));
  assert.ok(page);
  assert.equal(page.status, 200);
  const html = await page.text();
  assert.match(html, /&lt;script&gt;alert\(1\)&lt;\/script&gt;/);
  assert.ok(!html.includes(jwt));
  assert.ok(!html.includes(login.codeVerifier));
  const code = await f.codeFrom(await f.approve(login, jwt), login);
  const stored = f.row('SELECT * FROM app_email_login_sessions');
  assert.equal(stored?.code_hash, await tokenHash(code));
  assert.equal(stored?.state_hash, await tokenHash(login.state));
  assert.equal(stored?.code_expires_at, f.now() + 120_000);
  assert.ok(!JSON.stringify(stored).includes(login.codeVerifier));
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_devices')?.n, 0);
  assert.equal((await f.exchange(login, code, randomToken())).status, 401);
  const another = await f.start();
  assert.equal((await f.exchange(another, code)).status, 401);
  const exchanges = await Promise.all([f.exchange(login, code), f.exchange(login, code)]);
  assert.deepEqual(exchanges.map(response => response.status).sort(), [200, 401]);
  const success = exchanges.find(response => response.ok)!;
  const session = await success.json<{ accessToken: string; deviceId: string; expiresAt: string }>();
  assert.deepEqual(Object.keys(session).sort(), ['accessToken', 'deviceId', 'expiresAt']);
  assert.equal(Date.parse(session.expiresAt), f.now() + 90 * 24 * 60 * 60_000);
  assert.equal(f.row('SELECT token_hash FROM app_devices')?.token_hash, await tokenHash(session.accessToken));
  const auth = new DeviceAuthStore(f.db, clientId, f.now);
  const request = new Request(PUBLIC_ORIGIN, { headers: { Authorization: 'Bearer ' + session.accessToken } });
  const device = await auth.authenticate(request);
  assert.deepEqual(device, { id: session.deviceId, ownerId: f.row('SELECT owner_id FROM app_email_owners')?.owner_id });
  assert.ok(device);
  await auth.revoke(device);
  assert.equal(await auth.authenticate(request), null);
  assert.equal((await f.approve(login, jwt)).status, 410);
});

test('approval requires signed identity, allowed email, bound state and exact browser origin', async (t) => {
  const f = await fixture(t);
  const login = await f.start();
  const jwt = await f.jwt();
  const other = await generateKeyPair('RS256');
  const invalid = [
    '', await f.jwt({ iss: 'https://another.cloudflareaccess.com' }),
    await f.jwt({ aud: 'wrong-audience' }), await f.jwt({ exp: f.now() / 1000 }),
    await f.jwt({ claims: { email: 'other@example.test' } }), await f.jwt({ claims: { email: null } }),
    await f.jwt({ kid: 'missing' }), await f.jwt({ key: other.privateKey }),
  ];
  for (const assertion of invalid) assert.equal((await f.approve(login, assertion)).status, 401);
  assert.equal((await f.post(approvePath, { id: login.id, state: login.state })).status, 403);
  assert.equal((await f.approve(login, jwt, 'https://other.example.test')).status, 403);
  assert.equal((await f.post(approvePath, { id: login.id, state: login.state, email }, { Origin: PUBLIC_ORIGIN })).status, 400);
  assert.equal((await f.post(approvePath, { id: login.id, state: login.state }, {
    Origin: PUBLIC_ORIGIN, 'Cf-Access-Authenticated-User-Email': email,
  })).status, 401);
  assert.equal((await f.api()(new Request(login.url)))?.status, 401);
  assert.equal((await f.approve({ ...login, state: randomToken() }, jwt)).status, 410);
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_owners')?.n, 0);
  const approvals = await Promise.all([f.approve(login, jwt), f.approve(login, jwt)]);
  assert.deepEqual(approvals.map(response => response.status).sort(), [200, 410]);
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_owners')?.n, 1);
});

test('expired sessions and two-minute approval codes fail closed; later login reuses its email owner', async (t) => {
  const f = await fixture(t);
  const first = await f.start();
  const code = await f.codeFrom(await f.approve(first, await f.jwt()), first);
  const owner = f.row('SELECT owner_id FROM app_email_owners')?.owner_id;
  f.advance(120_000);
  assert.equal((await f.exchange(first, code)).status, 401);
  const second = await f.start();
  f.advance(600_000);
  assert.equal((await f.approve(second, await f.jwt())).status, 410);
  await cleanupEmailLogin(f.env, f.now());
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_email_login_sessions')?.n, 0);
  const third = await f.start();
  const thirdCode = await f.codeFrom(await f.approve(third, await f.jwt()), third);
  assert.equal((await f.exchange(third, thirdCode)).status, 200);
  assert.equal(f.row('SELECT owner_id FROM app_devices')?.owner_id, owner);
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_owners')?.n, 1);
});

test('Firebase requires verified email and official project token claims', async (t) => {
  const f = await fixture(t);
  const env = { ...f.env, AUTH_PROVIDER: 'firebase', FIREBASE_PROJECT_ID: 'katto-fixture',
    FIREBASE_API_KEY: 'AIza' + 'A'.repeat(35) } as Env;
  const api = f.api(env);
  const login = await f.start('Android de teste', api);
  const tokenOptions = { iss: 'https://securetoken.google.com/katto-fixture', aud: 'katto-fixture' };
  const page = await api(new Request(login.url));
  assert.ok(page);
  assert.equal(page.status, 200);
  assert.match(page.headers.get('Content-Security-Policy') ?? '', /connect-src 'self' https:\/\/identitytoolkit\.googleapis\.com/);
  const html = await page.text();
  assert.match(html, /signInWithPassword/);
  assert.match(html, /VERIFY_EMAIL/);
  assert.match(html, /PASSWORD_RESET/);
  assert.doesNotMatch(html, /accounts:signUp|owner@example\.test/);
  const approve = (idToken: string) => f.post(approvePath, { id: login.id, state: login.state, idToken }, { Origin: PUBLIC_ORIGIN }, api);
  assert.equal((await approve(await f.jwt({ ...tokenOptions, claims: { email_verified: false } }))).status, 401);
  assert.equal((await approve(await f.jwt({ ...tokenOptions, aud: ['katto-fixture'] }))).status, 401);
  assert.equal((await approve(await f.jwt({ ...tokenOptions, claims: { auth_time: f.now() / 1000 + 60 } }))).status, 401);
  assert.equal((await approve(await f.jwt({ ...tokenOptions, sub: '' }))).status, 401);
  const result = await approve(await f.jwt(tokenOptions));
  await f.codeFrom(result, login);
});

test('missing configuration fails closed; requests have body limits and rate limits', async (t) => {
  const f = await fixture(t);
  for (const env of [
    { ...f.env, AUTH_ALLOWED_EMAIL_SHA256: undefined },
    { ...f.env, AUTH_TEAM_DOMAIN: issuer + '/unexpected' },
    { ...f.env, AUTH_AUDIENCE: undefined },
    { ...f.env, AUTH_PROVIDER: 'firebase' as const },
  ]) {
    const route = f.api(env);
    assert.equal((await route(new Request(PUBLIC_ORIGIN + '/login/email')))?.status, 503);
    assert.equal((await f.post(startPath, {}, {}, route)).status, 503);
  }
  const api = f.api();
  assert.equal((await api(new Request(PUBLIC_ORIGIN + '/anything'))), null);
  assert.equal((await f.post(startPath, { deviceName: 'X'.repeat(4200) })).status, 413);
  for (let i = 1; i < 12; i++) assert.equal((await f.post(startPath, {})).status, 400);
  const limited = await f.post(startPath, {});
  assert.equal(limited.status, 429);
  assert.equal(limited.headers.get('Retry-After'), '60');
  f.advance(60_000);
  assert.equal((await f.post(startPath, {})).status, 400);
});

test('Firebase browser submits passwords only to Google, supports account recovery, and opens the Katto callback', async (t) => {
  const f = await fixture(t);
  const apiKey = 'AIza' + 'B'.repeat(35);
  const env = { ...f.env, AUTH_PROVIDER: 'firebase', FIREBASE_PROJECT_ID: 'katto-fixture', FIREBASE_API_KEY: apiKey } as Env;
  const api = f.api(env);
  const login = await f.start('Android de teste', api);
  const page = await api(new Request(login.url));
  assert.equal(page?.status, 200);
  const script = (await page!.text()).match(/<script nonce="[^"]+">([\s\S]*?)<\/script>/)?.[1];
  assert.ok(script);
  const password = 'fixture-synthetic-password';
  const keyClaims = { iss: 'https://securetoken.google.com/katto-fixture', aud: 'katto-fixture' };
  let idToken = await f.jwt({ ...keyClaims, claims: { email_verified: false } });
  const calls: Array<{ url: string; data: Record<string, unknown> }> = [];
  const actions = new Map<string, () => Promise<void>>();
  const nodes = new Map(['status', 'login', 'finish', 'reset', 'verify', 'email', 'password'].map(id => [id, {
    hidden: id === 'verify' || id === 'finish',
    value: id === 'email' ? email : id === 'password' ? password : '',
    href: '', textContent: '', reportValidity: () => true, focus: () => {},
    querySelectorAll: () => [],
    addEventListener: (_event: string, run: (event: { preventDefault(): void }) => Promise<void>) => {
      actions.set(id, () => run({ preventDefault: () => {} }));
    },
  }]));
  runInNewContext(script, {
    document: { getElementById: (id: string) => nodes.get(id) },
    history: { replaceState: () => {} }, location: { pathname: '/login/email' },
    URL, atob, AbortSignal,
    fetch: async (url: string, init: { body: string }) => {
      const data = JSON.parse(init.body) as Record<string, unknown>;
      calls.push({ url, data });
      if (url === approvePath) return f.post(url, data, { Origin: PUBLIC_ORIGIN }, api);
      const google = new URL(url);
      assert.equal(google.origin, 'https://identitytoolkit.googleapis.com');
      assert.equal(google.searchParams.get('key'), apiKey);
      if (google.pathname.endsWith('signInWithPassword')) {
        assert.deepEqual(data, { email, password, returnSecureToken: true });
        return Response.json({ idToken });
      }
      assert.ok(google.pathname.endsWith('sendOobCode'));
      return Response.json({});
    },
  });
  await actions.get('reset')!();
  assert.deepEqual(calls[0]?.data, { requestType: 'PASSWORD_RESET', email });
  await actions.get('login')!();
  assert.equal(nodes.get('verify')?.hidden, false);
  assert.equal(nodes.get('password')?.value, '');
  await actions.get('verify')!();
  assert.deepEqual(calls[2]?.data, { requestType: 'VERIFY_EMAIL', idToken });
  assert.equal(nodes.get('verify')?.hidden, true);
  nodes.get('password')!.value = password;
  idToken = await f.jwt(keyClaims);
  await actions.get('login')!();
  assert.deepEqual(calls[4], { url: approvePath, data: { id: login.id, state: login.state, idToken } });
  assert.equal(nodes.get('login')?.hidden, true);
  assert.equal(nodes.get('finish')?.hidden, false);
  const callback = new NodeURL(nodes.get('finish')!.href);
  assert.equal(callback.protocol, 'katto:');
  assert.equal(callback.searchParams.get('state'), login.state);
  assert.ok(callback.searchParams.get('code'));
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_devices')?.n, 0);
});

test('Google entry uses the existing email owner and preserves its connected item', async (t) => {
  const f = await fixture(t);
  const project = 'katto-fixture';
  const env = { ...f.env, AUTH_PROVIDER: 'firebase', FIREBASE_PROJECT_ID: project,
    FIREBASE_API_KEY: 'AIza' + 'A'.repeat(35), FIREBASE_GOOGLE_LOGIN: 'true' } as Env;
  // Simulate an owner originally authorized with a password.
  const old = await f.start();
  const oldCode = await f.codeFrom(await f.approve(old, await f.jwt()), old);
  assert.equal((await f.exchange(old, oldCode)).status, 200);
  const owner = f.row('SELECT owner_id FROM app_email_owners')!.owner_id as string;
  const connection = '00000000-0000-4000-8000-000000000021';
  const item = '00000000-0000-4000-8000-000000000031';
  f.sqlite.prepare('INSERT INTO app_connections(client_id,id,owner_id,provider_user_id,source_session,institution_name,status,observed_at) VALUES (?,?,?,?,?,?,?,?)')
    .run(clientId, connection, owner, item, old.id, 'Banco de teste', 'UPDATED', f.now());
  const api = f.api(env);
  const attempt = await f.start('Android', api);
  const page = await api(new Request(attempt.url));
  const markup = await page!.text();
  const csp = page!.headers.get('Content-Security-Policy')!;
  assert.match(markup, /id="google-login" disabled>Entrar com Google/);
  assert.match(markup, /<details id="password-options">/);
  assert.match(csp, /frame-src https:\/\/katto-fixture\.firebaseapp\.com https:\/\/accounts\.google\.com/);
  assert.doesNotMatch(csp, /unsafe-inline|frame-src \*/);

  const jwtOpts = { iss: 'https://securetoken.google.com/' + project, aud: project, sub: 'different-firebase-uid' };
  const approve = (idToken: string) => f.post(approvePath, { id: attempt.id, state: attempt.state, idToken }, { Origin: PUBLIC_ORIGIN }, api);
  const wrongEmail = await f.jwt({ ...jwtOpts, claims: { email: 'another@example.test', firebase: { sign_in_provider: 'google.com' } } });
  assert.equal((await approve(wrongEmail)).status, 401);

  const script = markup.match(/<script nonce="[^"]+">([\s\S]*?)<\/script>/)![1].replace(
    /import\('https:\/\/www\.gstatic\.com\/firebasejs\/13\.4\.0\/(firebase-(?:app|auth))\.js'\)/g, 'sdkModules["$1"]',
  );
  const googleToken = await f.jwt({ ...jwtOpts, claims: { firebase: { sign_in_provider: 'google.com' } } });
  const handlers = new Map<string, () => Promise<void>>();
  const nodes = new Map(['status', 'login', 'finish', 'google-login'].map(id => [id, {
    hidden: id === 'finish', disabled: id === 'google-login', href: '', textContent: '',
    focus: () => {}, querySelectorAll: () => [nodes.get('google-login')],
    addEventListener: (_event: string, handler: () => Promise<void>) => handlers.set(id, handler),
  }]));
  let signedOut = false;
  let cancel = true;
  runInNewContext(script, { URL, AbortSignal, document: { getElementById: (id: string) => nodes.get(id) },
    sdkModules: {
      'firebase-app': { initializeApp: (options: { authDomain: string }) => {
        assert.equal(options.authDomain, project + '.firebaseapp.com'); return {};
      } },
      'firebase-auth': {
        initializeAuth: () => ({}),
        GoogleAuthProvider: class { setCustomParameters() {} },
        signInWithPopup: async () => {
          if (cancel) throw { code: 'auth/popup-closed-by-user' };
          return { user: { getIdToken: async () => googleToken } };
        },
        signOut: async () => { signedOut = true; },
      },
    },
    fetch: (path: string, init: { body: string }) => {
      assert.equal(path, approvePath);
      const { idToken } = JSON.parse(init.body);
      return approve(idToken);
    },
  });
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(nodes.get('google-login')!.disabled, false);
  await handlers.get('google-login')!();
  assert.match(nodes.get('status')!.textContent, /cancelada/);
  cancel = false;
  await handlers.get('google-login')!();
  assert.equal(signedOut, true);
  const code = new URL(nodes.get('finish')!.href).searchParams.get('code')!;
  const response = await f.post(startPath + '/exchange', { id: attempt.id, code, codeVerifier: attempt.codeVerifier }, {}, api);
  assert.equal(response.status, 200);
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_owners')?.n, 1);
  assert.equal(f.row('SELECT owner_id FROM app_devices WHERE id=?', (await response.json<{ deviceId: string }>()).deviceId)?.owner_id, owner);
  assert.equal(f.row('SELECT provider_user_id FROM app_connections WHERE id=? AND owner_id=?', connection, owner)?.provider_user_id, item);
});

test('an unfinished login request is cancelled at the two-second deadline', async (t) => {
  const f = await fixture(t);
  const api = f.api();
  let reading: () => void = () => {};
  const read = new Promise<void>(resolve => { reading = resolve; });
  let cancelled = false;
  const stream = new ReadableStream<Uint8Array>({
    pull() { reading(); return new Promise<void>(() => {}); },
    cancel() { cancelled = true; },
  }, { highWaterMark: 0 });
  t.mock.timers.enable({ apis: ['setTimeout'] });
  const response = api(new Request(PUBLIC_ORIGIN + startPath, {
    method: 'POST', headers: { 'Content-Type': 'application/json' }, body: stream, duplex: 'half',
  } as RequestInit));
  await read;
  t.mock.timers.tick(2000);
  assert.equal((await response)?.status, 408);
  assert.equal(cancelled, true);
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_email_login_sessions')?.n, 0);
});

test('a failed device insert rolls back the code claim before retry', async (t) => {
  const f = await fixture(t);
  const login = await f.start();
  const code = await f.codeFrom(await f.approve(login, await f.jwt()), login);
  f.sqlite.exec("CREATE TRIGGER reject_fixture_device BEFORE INSERT ON app_devices BEGIN SELECT RAISE(ABORT, 'fixture'); END");
  assert.equal((await f.exchange(login, code)).status, 503);
  assert.equal(f.row('SELECT claimed_device_id FROM app_email_login_sessions')?.claimed_device_id, null);
  assert.equal(f.row('SELECT COUNT(*) AS n FROM app_devices')?.n, 0);
  f.sqlite.exec('DROP TRIGGER reject_fixture_device');
  assert.equal((await f.exchange(login, code)).status, 200);
  assert.equal((await f.exchange(login, code)).status, 401);
});


test('reloading an unconsumed login URL preserves the attempt; a bare URL explains recovery', async (t) => {
  const f = await fixture(t);
  const env = { ...f.env, AUTH_PROVIDER: 'firebase', FIREBASE_PROJECT_ID: 'katto-fixture',
    FIREBASE_API_KEY: 'AIza' + 'A'.repeat(35) } as Env;
  const api = f.api(env);
  const login = await f.start('Android de teste', api);
  for (let reload = 0; reload < 2; reload++) {
    const page = await api(new Request(login.url));
    assert.equal(page?.status, 200);
    const html = await page!.text();
    assert.doesNotMatch(html, /history\.replaceState/);
    assert.match(html, /id="login"/);
    assert.equal(page!.headers.get('Referrer-Policy'), 'no-referrer');
    assert.equal(page!.headers.get('Cache-Control'), 'no-store');
  }
  const bare = await api(new Request(PUBLIC_ORIGIN + '/login/email'));
  assert.equal(bare?.status, 400);
  const html = await bare!.text();
  assert.match(html, /seção Open Finance do Katto/);
  assert.doesNotMatch(html, /id="password"/);
});
