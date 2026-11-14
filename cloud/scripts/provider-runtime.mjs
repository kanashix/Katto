import { mkdtemp, rm, writeFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { fileURLToPath } from 'node:url';

// All credentials, Item IDs and provider replies in this test are fixed synthetic fixtures.
const require = createRequire(import.meta.url);
const wranglerRequire = createRequire(require.resolve('wrangler/package.json'));
const { build } = wranglerRequire('esbuild');
const { Miniflare, Log, LogLevel, Response: RuntimeResponse, convertV4MiniflareOptions } = wranglerRequire('miniflare');
const cloudDirectory = fileURLToPath(new URL('..', import.meta.url));
const clientId = '11111111-1111-4111-8111-111111111111';
const itemId = '33333333-3333-4333-8333-333333333333';
const clientSecret = 'fake-runtime-client-secret-never-for-live';
const apiKey = 'fake-valid-key';

async function check() {
  const temporaryDirectory = await mkdtemp(join(tmpdir(), 'katto-provider-runtime-'));
  let runtime;
  const outbound = [];
  const fixtureFailures = [];
  let fixtureMode = 'notFound';
  try {
    const source = `
      import { createPluggyReader } from './src/provider.ts';
      export default {
        async fetch() {
          const attempts = [];
          const nativeFailures = [];
          let unsupportedRedirect;
          try { new Request('https://api.pluggy.ai/auth', { redirect: 'error' }); }
          catch (error) { unsupportedRedirect = { name: String(error?.name ?? 'Error'), message: String(error?.message ?? '').slice(0, 240) }; }
          const request = async (url, init) => {
            const headers = new Headers(init?.headers);
            attempts.push({ method: init?.method ?? 'GET', path: new URL(url).pathname,
              acceptsJson: headers.get('accept') === 'application/json', hasApiKey: headers.has('x-api-key') });
            try { return await fetch(url, init); }
            catch (error) {
              // Only native exception metadata from fixed fake requests is exposed, never bodies or headers.
              nativeFailures.push({ name: String(error?.name ?? 'Error').slice(0, 80),
                message: String(error?.message ?? '').slice(0, 240) });
              throw error;
            }
          };
          const reader = createPluggyReader(${JSON.stringify({ clientId, clientSecret })}, request);
          try {
            await reader.fetchItem(${JSON.stringify(itemId)});
            return Response.json({ code: 'unexpected_success', attempts, nativeFailures, unsupportedRedirect });
          } catch (error) {
            return Response.json({ code: error?.code ?? 'unexpected_error', retryable: error?.retryable,
              attempts, nativeFailures, unsupportedRedirect });
          }
        }
      };
    `;
    const bundled = await build({
      stdin: { contents: source, resolveDir: cloudDirectory, sourcefile: 'provider-runtime-fixture.ts' },
      bundle: true, write: false, format: 'esm', platform: 'browser', target: 'es2022', logLevel: 'silent',
    });
    const scriptPath = join(temporaryDirectory, 'provider-worker.mjs');
    await writeFile(scriptPath, bundled.outputFiles[0].text, { mode: 0o600 });
    const options = {
      name: 'katto-provider-runtime', modules: true, scriptPath, rootPath: temporaryDirectory,
      modulesRoot: temporaryDirectory, compatibilityDate: '2026-11-13',
      host: '127.0.0.1', port: 0, cf: false, telemetry: { enabled: false },
      log: new Log(LogLevel.NONE), logRequests: false, unsafeRuntimeEnv: {},
      resourcePersistencePath: join(temporaryDirectory, 'state'), resourceTmpPath: join(temporaryDirectory, 'tmp'),
      outboundService: async (request) => {
        const url = new URL(request.url);
        outbound.push({ method: request.method, path: url.pathname,
          acceptsJson: request.headers.get('accept') === 'application/json',
          hasApiKey: request.headers.has('x-api-key') });
        // This mock is the only outbound service. No request can reach any network provider.
        if (url.origin !== 'https://api.pluggy.ai') {
          fixtureFailures.push('Unexpected outbound origin.');
          return new RuntimeResponse(null, { status: 503 });
        }
        if (url.pathname === '/auth' && request.method === 'POST') {
          const body = await request.json();
          if (body.clientId !== clientId || body.clientSecret !== clientSecret) fixtureFailures.push('Incorrect synthetic auth body.');
          if (fixtureMode === 'redirect') {
            return new RuntimeResponse(null, { status: 302, headers: { location: 'https://must-not-follow.invalid/blocked' } });
          }
          return new RuntimeResponse(JSON.stringify({ apiKey }), { headers: { 'content-type': 'application/json' } });
        }
        if (url.pathname === `/items/${itemId}` && request.method === 'GET') {
          if (request.headers.get('x-api-key') !== apiKey) fixtureFailures.push('Missing synthetic Item API key.');
          return new RuntimeResponse(JSON.stringify({ message: 'Synthetic Item does not exist.' }), {
            status: 404, headers: { 'content-type': 'application/json' },
          });
        }
        fixtureFailures.push('Unexpected outbound route or method.');
        return new RuntimeResponse(null, { status: 503 });
      },
    };
    runtime = new Miniflare(typeof convertV4MiniflareOptions === 'function' ? convertV4MiniflareOptions(options) : options);
    const response = await runtime.dispatchFetch('http://provider-runtime.invalid/');
    const result = await response.json();
    const notFoundOutbound = outbound.splice(0);
    fixtureMode = 'redirect';
    const redirectResponse = await runtime.dispatchFetch('http://provider-runtime.invalid/redirect');
    const redirectResult = await redirectResponse.json();
    const ok = response.status === 200 && result.code === 'provider_not_found' && result.retryable === false
      && notFoundOutbound.length === 2 && fixtureFailures.length === 0
      && redirectResult.code === 'provider_unavailable' && redirectResult.retryable === true
      && outbound.length === 1 && outbound[0].path === '/auth'
      && result.unsupportedRedirect?.name === 'TypeError';
    return { ok, runtime: 'workerd/Miniflare', ...result,
      outboundCalls: notFoundOutbound.length, outbound: notFoundOutbound,
      redirectRejected: redirectResult.code === 'provider_unavailable',
      redirectOutboundCalls: outbound.length, redirectOutbound: outbound, fixtureFailures };
  } finally {
    try { await runtime?.dispose(); }
    finally { await rm(temporaryDirectory, { recursive: true, force: true }); }
  }
}

try {
  const result = await check();
  process.stdout.write(`${JSON.stringify(result)}\n`);
  if (!result.ok) process.exitCode = 1;
} catch (error) {
  process.stdout.write(`${JSON.stringify({ ok: false, error: error instanceof Error ? error.message : 'Runtime test failed.' })}\n`);
  process.exitCode = 1;
}
