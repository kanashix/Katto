import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { createHash, randomBytes } from 'node:crypto';
import { mkdtemp, readFile, readdir, rm, writeFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';
import { importPKCS8, SignJWT } from 'jose';

const directory = fileURLToPath(new URL('..', import.meta.url));
const require = createRequire(import.meta.url);
const wranglerRequire = createRequire(require.resolve('wrangler/package.json'));
const { build } = wranglerRequire('esbuild');
const { Miniflare, Log, LogLevel, Response: RuntimeResponse, convertV4MiniflareOptions } = wranglerRequire('miniflare');

const ORIGIN = 'https://katto-pluggy-webhooks.katto-pluggy-cloud.workers.dev';
const CERT_ENDPOINT = 'https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com';
const REDIRECT_TARGET = 'https://redirect.example.test/should-not-be-requested';
const CLIENT_ID = '11111111-1111-4111-8111-111111111111';
const PROJECT = 'katto-firebase-fixture';
const EMAIL = 'owner@example.test';
const KEY_ID = 'synthetic-firebase-key';
const hash = value => createHash('sha256').update(value).digest('hex');

async function smokeFirebase() {
  const temporary = await mkdtemp(join(tmpdir(), 'katto-firebase-runtime-'));
  let runtime;
  try {
    const keyPath = join(temporary, 'fixture-key.pem');
    const certPath = join(temporary, 'fixture-cert.pem');
    execFileSync('openssl', ['req', '-newkey', 'rsa:2048', '-nodes', '-x509', '-days', '1', '-sha256',
      '-subj', '/CN=katto-firebase-runtime-fixture', '-keyout', keyPath, '-out', certPath],
    { stdio: 'ignore', timeout: 15_000 });
    const [keyPem, certPem] = await Promise.all([readFile(keyPath, 'utf8'), readFile(certPath, 'utf8')]);
    const privateKey = await importPKCS8(keyPem, 'RS256');
    const seconds = Math.floor(Date.now() / 1000);
    const sign = (verified, kid = KEY_ID) => new SignJWT({ email: EMAIL, email_verified: verified, auth_time: seconds - 1 })
      .setProtectedHeader({ alg: 'RS256', kid }).setIssuer('https://securetoken.google.com/' + PROJECT)
      .setAudience(PROJECT).setSubject('synthetic-firebase-account').setIssuedAt(seconds - 1)
      .setExpirationTime(seconds + 300).sign(privateKey);
    const [verifiedToken, unverifiedToken, unknownKeyToken] = await Promise.all([
      sign(true), sign(false), sign(true, 'unknown-fixture-key'),
    ]);

    const bundled = await build({ entryPoints: [join(directory, 'src/index.ts')], bundle: true,
      write: false, format: 'esm', platform: 'browser', target: 'es2022', logLevel: 'silent' });
    const scriptPath = join(temporary, 'firebase-worker.mjs');
    await writeFile(scriptPath, bundled.outputFiles[0].text, { mode: 0o600 });
    const outbound = [];
    let serveRedirect = true;
    const options = {
      name: 'katto-firebase-runtime', modules: true, scriptPath,
      rootPath: temporary, modulesRoot: temporary, compatibilityDate: '2026-11-13',
      host: '127.0.0.1', port: 0, cf: false, telemetry: { enabled: false },
      log: new Log(LogLevel.NONE), logRequests: false, unsafeRuntimeEnv: {},
      resourcePersistencePath: join(temporary, 'state'), resourceTmpPath: join(temporary, 'tmp'),
      d1Databases: { DB: 'synthetic-firebase-database' }, queueProducers: { EVENTS: 'synthetic-firebase-queue' },
      bindings: { CLIENT_ID, CLIENT_SECRET: 'synthetic-unused-provider-secret',
        AUTH_PROVIDER: 'firebase', AUTH_ALLOWED_EMAIL_SHA256: hash(EMAIL),
        FIREBASE_PROJECT_ID: PROJECT, FIREBASE_API_KEY: 'AIza' + 'A'.repeat(35) },
      outboundService: async request => {
        const expected = request.url === CERT_ENDPOINT;
        outbound.push(expected ? 'certificates' : 'unexpected');
        if (!expected) return new RuntimeResponse(null, { status: 503 });
        assert.equal(request.method, 'GET');
        assert.equal(request.body, null);
        for (const header of ['Authorization', 'Cookie', 'Cf-Access-Jwt-Assertion', 'Origin', 'Referer']) {
          assert(!request.headers.has(header), 'Certificate request forwarded an incoming header.');
        }
        const headers = JSON.stringify([...request.headers]);
        assert(!headers.includes(verifiedToken) && !headers.includes(unverifiedToken));
        if (serveRedirect) return new RuntimeResponse(null, { status: 302, headers: { Location: REDIRECT_TARGET } });
        return new RuntimeResponse(JSON.stringify({ [KEY_ID]: certPem }), {
          headers: { 'Content-Type': 'application/json', 'Cache-Control': 'public, max-age=300' },
        });
      },
    };
    runtime = new Miniflare(typeof convertV4MiniflareOptions === 'function' ? convertV4MiniflareOptions(options) : options);
    const db = await runtime.getD1Database('DB');
    const migrationDirectory = join(directory, 'migrations');
    const migrations = (await readdir(migrationDirectory)).filter(name => /^\d+.*\.sql$/.test(name)).sort();
    assert(migrations.includes('0003_email_login.sql'));
    for (const file of migrations) {
      const sql = await readFile(join(migrationDirectory, file), 'utf8');
      for (const statement of sql.split(';').map(part => part.trim()).filter(Boolean)) await db.prepare(statement).run();
    }

    const post = (path, body, origin) => runtime.dispatchFetch(ORIGIN + path, {
      method: 'POST', headers: { 'Content-Type': 'application/json', ...(origin ? { Origin: origin } : {}) },
      body: JSON.stringify(body),
    });
    const verifier = randomBytes(32).toString('base64url');
    const state = randomBytes(32).toString('base64url');
    const started = await post('/api/auth/login-sessions', {
      codeChallenge: createHash('sha256').update(verifier).digest('base64url'), state, deviceName: 'Synthetic Firebase login',
    });
    assert.equal(started.status, 201);
    const login = await started.json();
    const page = await runtime.dispatchFetch(login.url);
    assert.equal(page.status, 200);
    assert.match(await page.text(), /Entrar e autorizar/);

    const approve = idToken => post('/login/email/approve', { id: login.id, state, idToken }, ORIGIN);
    const blocked = await approve(verifiedToken);
    assert.equal(blocked.status, 401);
    assert.equal(blocked.headers.get('Cache-Control'), 'no-store');
    const rejectedBody = await blocked.text();
    assert(!rejectedBody.includes(verifiedToken) && !rejectedBody.includes(REDIRECT_TARGET));
    assert.deepEqual(outbound, ['certificates']);
    assert.equal((await db.prepare('SELECT code_hash FROM app_email_login_sessions').first()).code_hash, null);
    assert.equal((await db.prepare('SELECT COUNT(*) AS count FROM app_email_owners').first()).count, 0);

    serveRedirect = false;
    assert.equal((await approve(unverifiedToken)).status, 401);
    assert.equal((await approve(unknownKeyToken)).status, 401);
    const approved = await approve(verifiedToken);
    assert.equal(approved.status, 200);
    const grant = await approved.json();
    assert.deepEqual(Object.keys(grant), ['redirectUrl']);
    const callback = new URL(grant.redirectUrl);
    assert.equal(callback.protocol + '//' + callback.host + callback.pathname, 'katto://open-finance/login');
    assert.equal(callback.searchParams.get('request'), login.id);
    assert.equal(callback.searchParams.get('state'), state);
    const code = callback.searchParams.get('code');
    assert.match(code, /^[A-Za-z0-9_-]{43}$/);
    assert.deepEqual(outbound, ['certificates', 'certificates']);

    const swapped = await post('/api/auth/login-sessions/exchange', { id: login.id, code, codeVerifier: verifier });
    assert.equal(swapped.status, 200);
    const device = await swapped.json();
    const stored = await db.prepare('SELECT token_hash FROM app_devices WHERE id=?').bind(device.deviceId).first();
    assert.equal(stored.token_hash, hash(device.accessToken));
    assert.equal((await db.prepare('SELECT code_hash FROM app_email_login_sessions').first()).code_hash, hash(code));
    assert.equal((await db.prepare('SELECT email_hash FROM app_email_owners').first()).email_hash, hash(EMAIL));
    const list = await runtime.dispatchFetch(ORIGIN + '/api/open-finance/connections', {
      headers: { Authorization: 'Bearer ' + device.accessToken },
    });
    assert.equal(list.status, 200);
    assert.deepEqual(await list.json(), { connections: [] });
    assert.deepEqual(outbound, ['certificates', 'certificates']);
    return { ok: true, runtime: 'workerd/Miniflare', firebaseX509: true, redirectRejected: true,
      certificateFetches: outbound.length, certificateCacheReused: true,
      verifiedEmailRequired: true, deviceBearerWorks: true, realProviderRequests: 0 };
  } finally {
    try { await runtime?.dispose(); }
    finally { await rm(temporary, { recursive: true, force: true }); }
  }
}

try { process.stdout.write(JSON.stringify(await smokeFirebase()) + '\n'); }
catch (error) {
  process.stdout.write(JSON.stringify({ ok: false, error: error instanceof Error ? error.message : 'Firebase runtime smoke failed.' }) + '\n');
  process.exitCode = 1;
}
