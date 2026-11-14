import assert from 'node:assert/strict';
import { mkdtemp, readFile, readdir, rm } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

// Resolve Wrangler's pinned transitive dependency with both npm and pnpm layouts.
const require = createRequire(import.meta.url);
const wranglerRequire = createRequire(require.resolve('wrangler/package.json'));
const { Miniflare, Log, LogLevel, Response: RuntimeResponse, convertV4MiniflareOptions } = wranglerRequire('miniflare');
const cloudDirectory = fileURLToPath(new URL('..', import.meta.url));
const clientId = '11111111-1111-4111-8111-111111111111';
const eventId = '22222222-2222-4222-8222-222222222222';
const itemId = '33333333-3333-4333-8333-333333333333';
const secret = 'fake-smoke-webhook-secret-never-for-live';
const sensitiveSentinel = 'fake-sensitive-field-must-not-persist';
const route = 'http://smoke.invalid/api/webhooks/pluggy';

async function smoke() {
  const temporaryDirectory = await mkdtemp(join(tmpdir(), 'katto-cloud-smoke-'));
  let runtime;
  let outboundAttempts = 0;
  try {
    const options = {
      name: 'katto-smoke',
      modules: true,
      scriptPath: join(cloudDirectory, 'dist/index.js'),
      rootPath: cloudDirectory,
      compatibilityDate: '2026-11-13',
      host: '127.0.0.1',
      port: 0,
      cf: false,
      telemetry: { enabled: false },
      log: new Log(LogLevel.NONE),
      logRequests: false,
      unsafeRuntimeEnv: {},
      resourcePersistencePath: join(temporaryDirectory, 'state'),
      resourceTmpPath: join(temporaryDirectory, 'tmp'),
      d1Databases: { DB: 'katto-smoke-database' },
      queueProducers: { EVENTS: 'katto-smoke-queue' },
      // Deliberately no queueConsumers: synthetic Item IDs must never reach a provider.
      bindings: {
        CLIENT_ID: clientId,
        CLIENT_SECRET: 'fake-smoke-provider-secret-never-for-live',
        PLUGGY_WEBHOOK_SECRET: secret,
      },
      outboundService: () => {
        outboundAttempts += 1;
        return new RuntimeResponse('External requests are disabled in this smoke test.', { status: 503 });
      },
    };
    // Miniflare 5 exposes the v4 converter rather than accepting the legacy option shape.
    const configured = typeof convertV4MiniflareOptions === 'function' ? convertV4MiniflareOptions(options) : options;
    runtime = new Miniflare(configured);
    const db = await runtime.getD1Database('DB');
    const migrationDirectory = join(cloudDirectory, 'migrations');
    const migrations = (await readdir(migrationDirectory)).filter((name) => /^\d+.*\.sql$/.test(name)).sort();
    assert(migrations.length > 0, 'No D1 migration was found.');
    for (const migration of migrations) {
      const sql = await readFile(join(migrationDirectory, migration), 'utf8');
      // Current migrations contain ordinary DDL statements, without trigger bodies or SQL strings containing semicolons.
      for (const statement of sql.split(';').map((part) => part.trim()).filter(Boolean)) {
        await db.prepare(statement).run();
      }
    }

    const checks = {};
    const request = async (body, authenticated = true, url = route) => {
      const response = await runtime.dispatchFetch(url, {
        method: 'POST',
        headers: { 'content-type': 'application/json', ...(authenticated ? { 'x-pluggy-webhook-secret': secret } : {}) },
        body: JSON.stringify(body),
      });
      const result = { status: response.status, body: await response.json() };
      assert.equal(response.headers.get('cache-control'), 'no-store');
      return result;
    };

    checks.unauthorized = (await request({}, false)).status;
    assert.equal(checks.unauthorized, 401);
    checks.invalidBody = (await request({})).status;
    assert.equal(checks.invalidBody, 400);
    const signal = { clientId, eventId, event: 'item/updated', itemId, extraFinancialData: sensitiveSentinel };
    checks.inserted = (await request(signal)).status;
    assert.equal(checks.inserted, 202);
    checks.duplicate = (await request(signal)).status;
    assert.equal(checks.duplicate, 200);
    const ignored = await request({ clientId, eventId: '44444444-4444-4444-8444-444444444444', event: 'transactions/created' });
    checks.unsupported = ignored.status;
    assert.equal(checks.unsupported, 200);
    assert.equal(ignored.body.ignored, true);
    checks.unknownPath = (await request({}, true, 'http://smoke.invalid/unknown')).status;
    assert.equal(checks.unknownPath, 404);

    const stored = await db.prepare('SELECT * FROM webhook_events').all();
    assert.equal(stored.results.length, 1);
    const row = stored.results[0];
    assert.equal(row.client_id, clientId);
    assert.equal(row.event_id, eventId);
    assert.equal(row.event, 'item/updated');
    assert.equal(row.item_id, itemId);
    assert.equal(row.state, 'pending');
    assert.equal(row.attempts, 0);
    assert.equal(row.lease_token, null);
    assert.equal(row.lease_expires_at, null);
    assert.equal(JSON.stringify(stored.results).includes(sensitiveSentinel), false);
    assert.equal((await db.prepare('SELECT COUNT(*) AS count FROM item_observations').first()).count, 0);
    // Even if the no-consumer Queue wake-up fails, the durable row remains eligible for scheduled recovery.
    const recoverable = await db.prepare(`
      SELECT client_id, event_id FROM webhook_events
      WHERE client_id = ? AND state = 'pending' AND attempts < 5 AND available_at <= ?
    `).bind(clientId, Date.now()).all();
    assert.equal(recoverable.results.length, 1);
    assert.equal(outboundAttempts, 0, 'The smoke test attempted an external provider request.');
    return {
      ok: true, runtime: 'workerd/Miniflare', checks,
      durableEvents: stored.results.length, cronRecoverable: recoverable.results.length,
      financialFieldsStored: false, queueConsumers: 0, outboundAttempts,
    };
  } finally {
    try { await runtime?.dispose(); }
    finally { await rm(temporaryDirectory, { recursive: true, force: true }); }
  }
}

try {
  process.stdout.write(`${JSON.stringify(await smoke())}\n`);
} catch (error) {
  process.stdout.write(`${JSON.stringify({ ok: false, error: error instanceof Error ? error.message : 'Smoke test failed.' })}\n`);
  process.exitCode = 1;
}
