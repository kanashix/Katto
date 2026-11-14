/* Run after `pnpm build`. All provider traffic is blocked; tokens below are test fixtures. */
const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const { once } = require('node:events');
const { mkdir, readFile, writeFile } = require('node:fs/promises');
const net = require('node:net');
const path = require('node:path');
const { setTimeout: delay } = require('node:timers/promises');
const { chromium } = require('playwright');

const outputDir = path.resolve(process.env.KATTO_QA_OUTPUT_DIR || path.join(__dirname, '.qa'));
const report = { status: 'running', checks: [], viewports: [], screenshots: [], externalRequests: 0 };
const privateFixture = 'qa-private-provider-detail';
const fakeToken = 'qa-fake-connect-token-never-sent-to-provider';
let child;
let browser;
let context;
let tokenMode = 'real';
let hold;
let blockChunks = false;
const requests = [];
const tokenRequests = [];
const blockedChunks = [];
const pageErrors = [];

async function check(name, action) {
  const start = Date.now();
  try {
    await action();
    report.checks.push({ name, status: 'passed', durationMs: Date.now() - start });
    process.stdout.write(`PASS ${name}\n`);
  } catch (error) {
    report.checks.push({ name, status: 'failed', durationMs: Date.now() - start });
    throw error;
  }
}

async function freePort() {
  const listener = net.createServer();
  listener.listen(0, '127.0.0.1');
  await once(listener, 'listening');
  const port = listener.address().port;
  await new Promise((resolve, reject) => listener.close((error) => error ? reject(error) : resolve()));
  return port;
}

async function startServer() {
  await readFile(path.join(__dirname, '.next', 'BUILD_ID'), 'utf8');
  const port = await freePort();
  const origin = `http://127.0.0.1:${port}`;
  child = spawn(process.execPath, [require.resolve('next/dist/bin/next'), 'start', '--hostname', '127.0.0.1', '--port', String(port)], {
    cwd: __dirname,
    env: { ...process.env, NODE_ENV: 'production', NEXT_TELEMETRY_DISABLED: '1' },
    stdio: ['ignore', 'ignore', 'ignore'],
  });
  let spawnError;
  child.on('error', (error) => { spawnError = error; });
  const deadline = Date.now() + 30_000;
  while (Date.now() < deadline) {
    if (spawnError) throw spawnError;
    if (child.exitCode !== null) throw new Error('The built Next server exited before becoming ready. Run pnpm build first.');
    try {
      const response = await fetch(`${origin}/open-finance`, { signal: AbortSignal.timeout(1_000) });
      await response.arrayBuffer();
      if (response.ok) return origin;
    } catch { /* Wait for the local production server only. */ }
    await delay(100);
  }
  throw new Error('The built Next server did not become ready within 30 seconds.');
}

async function stopServer() {
  if (!child || !child.pid || child.exitCode !== null || child.signalCode !== null) return;
  const exited = once(child, 'exit');
  child.kill('SIGTERM');
  await Promise.race([exited, delay(3_000)]);
  if (child.exitCode === null && child.signalCode === null) {
    child.kill('SIGKILL');
    await exited;
  }
}

function deferred() {
  let resolve;
  const promise = new Promise((done) => { resolve = done; });
  return { promise, resolve };
}

async function assertReady(page, message, role = 'alert') {
  const status = page.locator('.connection').getByRole(role);
  await status.waitFor();
  assert.match(await status.innerText(), message);
  assert.doesNotMatch(await page.locator('body').innerText(), new RegExp(`${privateFixture}|${fakeToken}`));
  await page.waitForFunction(() => document.querySelector('.connection').getAttribute('aria-busy') === 'false', null, { timeout: 5_000 });
  assert.equal(await page.locator('.primary-button').isEnabled(), true);
  assert.equal(await page.getByRole('button', { name: 'Cancelar', exact: true }).count(), 0);
  assert.equal(await page.locator('iframe').count(), 0);
  try {
    await page.waitForFunction(() => document.activeElement === document.querySelector('.primary-button'), null, { timeout: 5_000 });
  } catch {
    report.focusFailure = await page.evaluate(() => ({ activeTag: document.activeElement?.tagName, activeClass: document.activeElement?.className, disabled: document.querySelector('.primary-button').disabled }));
    throw new Error('The enabled connect button did not regain focus after the terminal state.');
  }
}

async function assertNoStoredToken(page) {
  assert.deepEqual(await page.evaluate(() => ({ local: localStorage.length, session: sessionStorage.length })), { local: 0, session: 0 });
}

async function main() {
  await mkdir(outputDir, { recursive: true });
  const origin = await startServer();
  const loadableManifest = JSON.parse(await readFile(path.join(__dirname, '.next', 'react-loadable-manifest.json'), 'utf8'));
  const widgetChunks = Object.entries(loadableManifest)
    .filter(([name]) => name.includes('react-pluggy-connect'))
    .flatMap(([, entry]) => entry.files.map((file) => `/_next/${file}`));
  assert(widgetChunks.length > 0, 'The production build must declare the lazy provider chunk.');

  browser = await chromium.launch({ headless: true });
  context = await browser.newContext({ viewport: { width: 390, height: 844 }, reducedMotion: 'reduce', serviceWorkers: 'block' });
  await context.route('**/*', async (route) => {
    const request = route.request();
    const url = new URL(request.url());
    if (url.origin !== origin) {
      report.externalRequests += 1;
      await route.abort('blockedbyclient');
      return;
    }
    requests.push({ pathname: url.pathname, method: request.method() });
    if (blockChunks && url.pathname.startsWith('/_next/static/chunks/')) {
      blockedChunks.push(url.pathname);
      await route.abort('failed');
      return;
    }
    if (url.pathname !== '/api/connect-token') {
      await route.continue();
      return;
    }
    tokenRequests.push({ mode: tokenMode, method: request.method(), body: request.postData(), contentType: request.headers()['content-type'] });
    if (tokenMode === 'real') { await route.continue(); return; }
    if (tokenMode === 'hold') {
      const pending = hold;
      pending.received.resolve();
      await pending.release.promise;
      // The browser may already have cancelled the fetch. A released stale response
      // must never cause a provider import or replace the newer result.
      try { await route.fulfill({ status: 200, contentType: 'application/json', body: JSON.stringify({ accessToken: fakeToken }) }); }
      catch { /* Expected when AbortController has closed the request. */ }
      pending.finished.resolve();
      return;
    }
    if (tokenMode === 'network') { await route.abort('failed'); return; }
    const fixtures = {
      rate: { status: 429, body: JSON.stringify({ error: privateFixture }) },
      malformed: { status: 200, body: '{"accessToken":' },
      empty: { status: 200, body: JSON.stringify({ accessToken: '   ', error: privateFixture }) },
      server: { status: 502, body: JSON.stringify({ accessToken: fakeToken, error: privateFixture }) },
      import: { status: 200, body: JSON.stringify({ accessToken: fakeToken }) },
    };
    assert(fixtures[tokenMode], 'Unknown QA fixture.');
    await route.fulfill({ ...fixtures[tokenMode], contentType: 'application/json' });
  });
  const page = await context.newPage();
  page.on('pageerror', () => { pageErrors.push('pageerror'); });
  await page.goto(`${origin}/open-finance`, { waitUntil: 'networkidle' });
  await page.getByRole('button', { name: 'Conectar instituição', exact: true }).waitFor();

  await check('initial render makes no API or provider requests and keeps the widget lazy', async () => {
    assert.equal(requests.filter((request) => request.pathname.startsWith('/api/')).length, 0);
    assert.equal(report.externalRequests, 0);
    assert.equal(requests.filter((request) => widgetChunks.includes(request.pathname)).length, 0);
    assert.equal(await page.locator('iframe').count(), 0);
    await assertNoStoredToken(page);
  });

  await check('320, 390, 768 and 1440px layouts do not overflow and use 48px buttons', async () => {
    for (const width of [320, 390, 768, 1440]) {
      await page.setViewportSize({ width, height: width < 768 ? 844 : 1000 });
      const metrics = await page.evaluate(() => ({
        viewport: innerWidth,
        document: document.documentElement.scrollWidth,
        body: document.body.scrollWidth,
        buttonHeight: document.querySelector('.primary-button').getBoundingClientRect().height,
      }));
      assert(metrics.document <= metrics.viewport && metrics.body <= metrics.viewport, `Horizontal overflow at ${width}px.`);
      assert(metrics.buttonHeight >= 48, `The primary button is too short at ${width}px.`);
      report.viewports.push({ width, ...metrics });
      if (width === 390 || width === 1440) {
        const filename = width === 390 ? 'open-finance-mobile.png' : 'open-finance-desktop.png';
        await page.screenshot({ path: path.join(outputDir, filename), fullPage: true });
        report.screenshots.push(filename);
      }
    }
    await page.setViewportSize({ width: 390, height: 844 });
  });

  await check('keyboard reaches the checkbox and connect button with a visible focus indicator', async () => {
    await page.keyboard.press('Tab');
    assert.equal(await page.getByRole('checkbox').evaluate((element) => element === document.activeElement), true);
    await page.keyboard.press('Tab');
    assert.equal(await page.locator('.primary-button').evaluate((element) => element === document.activeElement), true);
    const focus = await page.locator('.primary-button').evaluate((element) => {
      const style = getComputedStyle(element);
      return { style: style.outlineStyle, width: parseFloat(style.outlineWidth) };
    });
    assert.notEqual(focus.style, 'none');
    assert(focus.width >= 2);
  });

  const chunksBeforeAuth = requests.filter((request) => request.pathname.startsWith('/_next/static/chunks/')).length;
  await check('real endpoint returns 401, renders the login message and supports retry', async () => {
    for (let attempt = 0; attempt < 2; attempt += 1) {
      const responsePromise = page.waitForResponse((response) => response.url() === `${origin}/api/connect-token`);
      await page.locator('.primary-button').click();
      assert.equal((await responsePromise).status(), 401);
      await assertReady(page, /necessário entrar.*login ainda não está disponível/i);
    }
    assert.equal(tokenRequests.length, 2);
    assert.equal(report.externalRequests, 0);
    assert.equal(requests.filter((request) => request.pathname.startsWith('/_next/static/chunks/')).length, chunksBeforeAuth);
    await assertNoStoredToken(page);
    for (const width of [390, 1440]) {
      await page.setViewportSize({ width, height: width === 390 ? 844 : 1000 });
      const filename = width === 390 ? 'open-finance-mobile-auth-required.png' : 'open-finance-desktop-auth-required.png';
      await page.screenshot({ path: path.join(outputDir, filename), fullPage: true });
      report.screenshots.push(filename);
    }
    await page.setViewportSize({ width: 390, height: 844 });
  });

  await check('loading disables duplicate actions; cancellation and a late response preserve the latest result', async () => {
    tokenMode = 'hold';
    hold = { received: deferred(), release: deferred(), finished: deferred() };
    await page.locator('.primary-button').click();
    await hold.received.promise;
    assert.equal(await page.locator('.primary-button').isDisabled(), true);
    assert.equal(await page.getByRole('checkbox').isDisabled(), true);
    assert.equal(await page.locator('.connection').getAttribute('aria-busy'), 'true');
    assert.match(await page.locator('.connection').getByRole('status').innerText(), /Preparando a conexão/);
    const cancel = page.getByRole('button', { name: 'Cancelar', exact: true });
    assert((await cancel.boundingBox()).height >= 48);
    await cancel.click();
    await assertReady(page, /Janela fechada/, 'status');
    tokenMode = 'real';
    const newerResponse = page.waitForResponse((response) => response.url() === `${origin}/api/connect-token`);
    await page.locator('.primary-button').click();
    assert.equal((await newerResponse).status(), 401);
    await assertReady(page, /necessário entrar/);
    hold.release.resolve();
    await hold.finished.promise;
    await page.waitForTimeout(100);
    await assertReady(page, /necessário entrar/);
    assert.equal(requests.filter((request) => request.pathname.startsWith('/_next/static/chunks/')).length, chunksBeforeAuth);
    assert.equal(report.externalRequests, 0);
  });

  for (const [mode, message] of [
    ['network', /Não foi possível iniciar a conexão/],
    ['rate', /Muitas tentativas.*Aguarde/],
    ['malformed', /Não foi possível iniciar a conexão/],
    ['empty', /Não foi possível iniciar a conexão/],
    ['server', /Não foi possível iniciar a conexão/],
  ]) {
    await check(`${mode} response renders a safe error and permits another attempt`, async () => {
      tokenMode = mode;
      await page.locator('.primary-button').click();
      await assertReady(page, message);
      assert.equal(requests.filter((request) => request.pathname.startsWith('/_next/static/chunks/')).length, chunksBeforeAuth);
      assert.equal(report.externalRequests, 0);
      await assertNoStoredToken(page);
    });
  }

  await check('an authorized fixture with blocked lazy chunks renders the generic import error', async () => {
    tokenMode = 'import';
    blockChunks = true;
    await page.locator('.primary-button').click();
    await assertReady(page, /Não foi possível abrir a conexão\. Tente novamente\./);
    assert(blockedChunks.length > 0, 'The provider import should request its lazy chunks.');
    assert.equal(report.externalRequests, 0);
    assert.equal(await page.locator('iframe').count(), 0);
    await assertNoStoredToken(page);
  });

  await check('all token requests use the empty server contract and no uncaught browser error occurs', async () => {
    assert.equal(tokenRequests.length, 10);
    for (const request of tokenRequests) {
      assert.equal(request.method, 'POST');
      assert.equal(request.body, '{}');
      assert.equal(request.contentType, 'application/json');
    }
    assert.equal(pageErrors.length, 0);
    assert.equal(report.externalRequests, 0);
  });
  report.tokenRequests = tokenRequests.map(({ mode, method, body, contentType }) => ({ mode, method, body, contentType }));
  report.blockedLazyChunks = blockedChunks.length;
  report.status = 'passed';
}

(async () => {
  try {
    await main();
  } catch (error) {
    report.status = 'failed';
    report.error = error instanceof Error ? error.message : 'Browser QA failed.';
    process.stderr.write(`${report.error}\n`);
    process.exitCode = 1;
  } finally {
    hold?.release.resolve();
    await context?.close().catch(() => {});
    await browser?.close().catch(() => {});
    await stopServer();
    await mkdir(outputDir, { recursive: true });
    await writeFile(path.join(outputDir, 'report.json'), `${JSON.stringify(report, null, 2)}\n`);
    process.stdout.write(`QA ${report.status}: ${report.checks.filter((check) => check.status === 'passed').length}/${report.checks.length} checks. Report: ${path.join(outputDir, 'report.json')}\n`);
  }
})();
