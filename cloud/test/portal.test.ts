import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createContext, Script } from 'node:vm';
import { connectPortal } from '../src/portal';

const TICKET = 'T'.repeat(43);
const BROWSER_TOKEN = 'B'.repeat(43);
const DEVICE_SENTINEL = 'D'.repeat(43);
const ITEM = '33333333-3333-4333-8333-333333333333';
type BrowserRequestInit = RequestInit & { credentials?: 'omit' | 'same-origin' | 'include' };

function inlineScript(html: string) {
  const found = /<script nonce="([a-f0-9]+)">([\s\S]*?)<\/script>/.exec(html);
  assert(found, 'expected exactly one nonce-protected inline script');
  return { nonce: found[1], source: found[2] };
}

/** Execute only our gateway script, with no SDK, storage or external network. */
async function gateway(options: {
  ticket?: string;
  completeFailures?: number;
  cancelFailures?: number;
  cancelAlreadyConnected?: boolean;
  sdkFailure?: boolean;
  sdkStalls?: boolean;
  duringInit?: 'load-error' | 'success';
  destroyFailure?: boolean;
  oauthReturn?: boolean;
} = {}) {
  const response = connectPortal(options.oauthReturn);
  const html = await response.text(), script = inlineScript(html);
  const operations: string[] = [];
  const listeners = new Map<string, () => Promise<void>>();
  const status = { textContent: '' };
  const start = { textContent: 'Continuar para o banco', hidden: false, disabled: false,
    focus: () => operations.push('start:focus'),
    addEventListener: (event: string, handler: () => Promise<void>) => listeners.set(event, handler) };
  const calls: Array<{ path: string; init: BrowserRequestInit; body: Record<string, unknown> }> = [];
  const sdkScripts: Array<Record<string, unknown>> = [];
  let widgetOptions: Record<string, any> | undefined;
  let failures = options.completeFailures ?? 0;
  let cancelFailures = options.cancelFailures ?? 0;
  let destroyed = false;
  class SyntheticConnect {
    constructor(config: Record<string, any>) { widgetOptions = config; }
    async init() {
      operations.push('widget:init');
      if (options.duringInit === 'load-error') widgetOptions?.onLoadError();
      if (options.duringInit === 'success') await widgetOptions?.onSuccess({ item: { id: ITEM } });
    }
    async destroy() {
      destroyed = true;
      operations.push('widget:destroy');
      if (options.destroyFailure) throw new Error('Widget teardown failed.');
      await widgetOptions?.onClose();
    }
  }
  const environment = {
    URLSearchParams,
    location: { hash: options.ticket === undefined ? '#ticket=' + TICKET : options.ticket ? '#ticket=' + options.ticket : '', pathname: '/open-finance/connect' },
    history: { replaceState: (_state: unknown, _title: string, url: string) => { operations.push('history:clear'); assert.equal(url, '/open-finance/connect'); } },
    document: {
      getElementById: (id: string) => {
        if (id === 'status') return status;
        if (id === 'start') return start;
        if (id === 'return-to-app') return { focus: () => operations.push('return-to-app:focus') };
        throw new Error('Unexpected DOM lookup.');
      },
      createElement: (name: string) => {
        assert.equal(name, 'script');
        return { remove: () => operations.push('sdk:remove') };
      },
      head: { appendChild: (element: Record<string, any>) => {
        operations.push('sdk:append'); sdkScripts.push(element);
        if (!options.sdkStalls) {
          if (options.sdkFailure) element.onerror(); else element.onload();
        }
      } },
    },
    fetch: async (path: string, init: BrowserRequestInit) => {
      operations.push('fetch:' + path);
      assert(!/^https?:/.test(path), 'gateway requests must stay first party');
      const body = JSON.parse(String(init.body)) as Record<string, unknown>;
      calls.push({ path, init, body });
      if (path.endsWith('/bootstrap')) return Response.json({ accessToken: BROWSER_TOKEN, connectToken: 'synthetic-limited-connect-token', deviceAccessToken: DEVICE_SENTINEL });
      if (path.endsWith('/complete')) {
        if (failures-- > 0) return Response.json({ error: 'synthetic failure' }, { status: 503 });
        return Response.json({ connected: true });
      }
      if (path.endsWith('/cancel')) {
        if (cancelFailures-- > 0) return Response.json({ error: 'synthetic failure' }, { status: 503 });
        return Response.json({ received: true, connected: options.cancelAlreadyConnected });
      }
      throw new Error('Unexpected gateway request.');
    },
    AbortSignal,
    setTimeout: (callback: () => void, milliseconds: number) => {
      assert.equal(milliseconds, 10_000);
      return setTimeout(callback, 5);
    },
    clearTimeout,
    window: { PluggyConnect: SyntheticConnect },
    localStorage: new Proxy({}, { get() { throw new Error('Browser capability must not persist.'); } }),
    sessionStorage: new Proxy({}, { get() { throw new Error('Browser capability must not persist.'); } }),
    console: { log() { throw new Error('Gateway must not log capabilities.'); }, error() { throw new Error('Gateway must not log capabilities.'); } },
  };
  new Script(script.source, { filename: 'synthetic-connect-gateway.js' }).runInContext(createContext(environment), { timeout: 200 });
  async function click() {
    if (start.hidden || start.disabled) return false;
    const listener = listeners.get('click'); assert(listener);
    await listener(); return true;
  }
  return { response, html, status, start, calls, sdkScripts, operations, click,
    widget: () => { assert(widgetOptions); return widgetOptions; }, destroyed: () => destroyed };
}

test('gateway headers pin script execution, isolate framing, and prevent caching or referrer leakage', async () => {
  const response = connectPortal();
  const html = await response.text();
  const { nonce } = inlineScript(html);
  const csp = response.headers.get('Content-Security-Policy');
  assert(csp);
  assert(csp.includes(`script-src 'nonce-${nonce}' https://cdn.pluggy.ai`));
  for (const directive of ["default-src 'none'", "font-src 'self'", "frame-src https://connect.pluggy.ai", "base-uri 'none'", "form-action 'none'", "frame-ancestors 'none'"]) assert(csp.includes(directive));
  assert(!csp.includes("script-src 'unsafe-inline'"));
  assert(!csp.includes('unsafe-eval'));
  assert.equal(response.headers.get('Cache-Control'), 'no-store');
  assert.equal(response.headers.get('Referrer-Policy'), 'no-referrer');
  assert.equal(response.headers.get('X-Frame-Options'), 'DENY');
  assert.equal(response.headers.get('X-Content-Type-Options'), 'nosniff');
  assert.equal(response.headers.get('Permissions-Policy'), 'camera=(), microphone=(), geolocation=()');
  assert.notEqual(inlineScript(await connectPortal().text()).nonce, nonce);
  for (const forbidden of ['CLIENT_SECRET', 'CLIENT_ID', 'deviceAccessToken', 'localStorage', 'sessionStorage', 'document.cookie']) assert(!html.includes(forbidden));
});

test('fragment capability is cleared before any request or SDK load and invalid tickets stay inactive', async () => {
  const page = await gateway();
  assert.deepEqual(page.operations, ['history:clear']);
  assert.equal(page.calls.length, 0);
  for (const ticket of ['', 'invalid', TICKET + 'extra']) {
    const inactive = await gateway({ ticket });
    assert.equal(inactive.start.hidden, true);
    assert.equal(await inactive.click(), false);
    assert.equal(inactive.calls.length, 0);
    assert.match(inactive.status.textContent, /aplicativo Katto/);
  }
});

test('browser SDK is version-pinned with SRI and has sandbox disabled', async () => {
  const page = await gateway();
  assert.equal(await page.click(), true);
  assert.equal(page.sdkScripts.length, 1);
  const script = page.sdkScripts[0];
  assert.equal(script.src, 'https://cdn.pluggy.ai/pluggy-connect/v2.10.1/pluggy-connect.js');
  assert.match(String(script.integrity), /^sha384-[A-Za-z0-9+/]{64}$/);
  assert.equal(script.crossOrigin, 'anonymous');
  const options = page.widget();
  assert.equal(options.connectToken, 'synthetic-limited-connect-token');
  assert.equal(options.includeSandbox, false);
  assert.equal(options.forceOauthInBrowser, true);
  assert.equal(options.language, 'pt');
  assert.deepEqual(Array.from(options.countries), ['BR']);
  assert(page.operations.indexOf('history:clear') < page.operations.findIndex(operation => operation.startsWith('fetch:')));
  assert(page.operations.findIndex(operation => operation.startsWith('fetch:')) < page.operations.indexOf('sdk:append'));
});

test('bootstrap is anonymous and completion uses only the narrowly scoped browser bearer', async () => {
  const page = await gateway();
  await page.click();
  const bootstrap = page.calls[0];
  assert.deepEqual(bootstrap.body, { ticket: TICKET });
  assert.equal(new Headers(bootstrap.init.headers).get('Authorization'), null);
  await page.widget().onSuccess({ item: { id: ITEM }, extraSensitiveData: 'not-forwarded' });
  assert.equal(page.calls.length, 2, 'destroy must not send a cancellation after success');
  const complete = page.calls[1];
  assert.deepEqual(complete.body, { itemId: ITEM });
  assert.equal(new Headers(complete.init.headers).get('Authorization'), 'Bearer ' + BROWSER_TOKEN);
  assert(!JSON.stringify(page.calls).includes(DEVICE_SENTINEL));
  for (const call of page.calls) {
    assert.equal(call.init.credentials, 'omit'); assert.equal(call.init.cache, 'no-store');
    assert.equal(call.init.redirect, 'error'); assert.equal(call.init.method, 'POST');
  }
  assert(page.destroyed());
  assert.match(page.status.textContent, /Autorização confirmada/);
});

test('closing the widget cancels only its browser session', async () => {
  const page = await gateway(); await page.click();
  await page.widget().onClose();
  assert.equal(page.calls.length, 2);
  assert(page.calls[1].path.endsWith('/cancel'));
  assert.deepEqual(page.calls[1].body, {});
  assert.equal(new Headers(page.calls[1].init.headers).get('Authorization'), 'Bearer ' + BROWSER_TOKEN);
  assert.equal(page.start.hidden, true);
  assert.match(page.status.textContent, /Tentativa encerrada/);
  assert(page.operations.includes('return-to-app:focus'));
});

test('a failed cancellation can retry the same session without announcing completion early', async () => {
  const page = await gateway({ cancelFailures: 1 });
  await page.click();
  await page.widget().onClose();
  assert.match(page.status.textContent, /Não foi possível confirmar o cancelamento/);
  assert.equal(page.start.textContent, 'Tentar cancelar novamente');
  assert(page.operations.includes('start:focus'));
  assert.equal(await page.click(), true);
  assert.deepEqual(page.calls.map(call => call.path.split('/').at(-1)), ['bootstrap', 'cancel', 'cancel']);
  assert.match(page.status.textContent, /Tentativa encerrada/);
});

test('closing after server completion preserves the confirmed authorization message', async () => {
  const page = await gateway({ cancelAlreadyConnected: true });
  await page.click();
  await page.widget().onClose();
  assert.match(page.status.textContent, /Autorização já confirmada/);
  assert.equal(page.start.hidden, true);
});

test('a failed final confirmation exposes a usable retry action without minting another token', async () => {
  const page = await gateway({ completeFailures: 1 }); await page.click();
  await page.widget().onSuccess({ item: { id: ITEM } });
  assert.equal(page.start.hidden, false);
  assert.equal(page.start.disabled, false, 'the visible retry action must be enabled');
  assert.equal(await page.click(), true);
  assert.equal(page.calls.filter(call => call.path.endsWith('/bootstrap')).length, 1);
  assert.equal(page.calls.filter(call => call.path.endsWith('/complete')).length, 2);
  assert.match(page.status.textContent, /Autorização confirmada/);
});

test('a widget teardown failure preserves the confirmed authorization', async () => {
  const page = await gateway({ destroyFailure: true });
  await page.click();
  await page.widget().onSuccess({ item: { id: ITEM } });
  assert(page.destroyed());
  assert.match(page.status.textContent, /Autorização confirmada/);
  assert.equal(page.start.hidden, true);
  assert.deepEqual(page.calls.map(call => call.path.split('/').at(-1)), ['bootstrap', 'complete']);
});

test('a blocked or invalid SDK never opens the widget or forwards a capability elsewhere', async () => {
  const page = await gateway({ sdkFailure: true }); await page.click();
  assert.equal(page.calls.length, 1);
  assert.equal(page.start.hidden, true);
  assert.match(page.status.textContent, /Volte ao Katto/);
  assert(!page.operations.includes('widget:init'));
});

test('a stalled SDK leaves the loading state and removes its script at the deadline', { timeout: 500 }, async () => {
  const page = await gateway({ sdkStalls: true });
  await page.click();
  assert.match(page.status.textContent, /Volte ao Katto/);
  assert.equal(page.calls.length, 1);
  assert(page.operations.includes('sdk:remove'));
  assert(!page.operations.includes('widget:init'));
});

test('results reported while the widget opens survive initialization', async () => {
  const failed = await gateway({ duringInit: 'load-error' });
  await failed.click();
  assert.match(failed.status.textContent, /Não foi possível abrir o Connect/);
  const succeeded = await gateway({ duringInit: 'success' });
  await succeeded.click();
  assert.match(succeeded.status.textContent, /Autorização confirmada/);
  const retry = await gateway({ duringInit: 'success', completeFailures: 1 });
  await retry.click();
  assert.equal(retry.start.hidden, false);
  assert.equal(retry.start.disabled, false);
  await retry.click();
  assert.match(retry.status.textContent, /Autorização confirmada/);
  assert.equal(retry.calls.filter(call => call.path.endsWith('/bootstrap')).length, 1);
});

test('OAuth return clears response parameters and does not load scripts or issue provider requests', async () => {
  const page = await gateway({ oauthReturn: true });
  assert.deepEqual(page.operations, ['history:clear']);
  assert.equal(page.calls.length, 0);
  assert.equal(page.sdkScripts.length, 0);
  assert(!page.html.includes('id="start"'));
  assert(page.html.includes('katto://open-finance/complete'));
});
