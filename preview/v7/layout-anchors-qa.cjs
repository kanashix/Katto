'use strict';

const assert = require('node:assert/strict');
const { readFileSync } = require('node:fs');
const { resolve } = require('node:path');
const { chromium } = require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');

const cloud = resolve(__dirname, '../../cloud');
const preview = process.env.KATTO_PREVIEW_URL || 'http://127.0.0.1:8916/v7/';
const widths = [320, 390, 1280];
const deltas = new Map();

async function bounds(controls) {
  return Promise.all(controls.map(control => control.evaluate(element => {
    const { x, y } = element.getBoundingClientRect();
    return { x, y };
  })));
}

function check(name, before, after) {
  const delta = Math.max(...before.map(({ x, y }, index) =>
    Math.max(Math.abs(after[index].x - x), Math.abs(after[index].y - y))));
  assert.ok(delta <= 1, `${name}: moved ${delta}px`);
  deltas.set(name, Math.max(delta, deltas.get(name) || 0));
}

async function previewChecks(page) {
  async function open(screen) {
    await page.goto(`${preview}?screen=${encodeURIComponent(screen)}`);
    await page.evaluate(() => document.fonts.ready);
  }

  await open('Cofrinhos');
  await page.locator('[data-action=goal-create]').click();
  const dialog = page.locator('dialog');
  await dialog.evaluate(element => Promise.allSettled(
    element.getAnimations({ subtree: true }).map(animation => animation.finished)));
  const deadline = dialog.locator('[name=hasDate]');
  const topControls = [dialog.getByRole('button', { name: 'Fechar' }), deadline];
  let before = await bounds(topControls);
  await deadline.selectOption('yes');
  check('Goal deadline: close, deadline', before, await bounds(topControls));

  await dialog.locator('[name=name]').fill('Teste');
  await dialog.locator('[name=target]').fill('1');
  const save = dialog.getByRole('button', { name: 'Salvar', exact: true });
  await save.scrollIntoViewIfNeeded();
  const formControls = [...topControls, save];
  before = await bounds(formControls);
  await save.click();
  assert.match(await dialog.getByRole('alert').textContent(), /data/i);
  check('Goal validation: close, deadline, save', before, await bounds(formControls));

  await open('Extrato');
  await page.locator('#ledger-more summary').click();
  const origin = page.locator('#origin-filter');
  const category = page.locator('#category-filter');
  const filters = [origin, category, page.locator('[data-action=refresh-demo]')];
  before = await bounds(filters);
  await origin.selectOption('Bancários');
  check('Ledger filters: origin, category, refresh', before, await bounds(filters));
  await origin.selectOption('Todas');
  check('Ledger filters: origin, category, refresh', before, await bounds(filters));

  await open('Resumo');
  const tabs = await page.locator('.ease-expandable [role=tab]').all();
  assert.equal(tabs.length, 4);
  before = await bounds(tabs);
  for (const tab of tabs) {
    await tab.click();
    for (let frame = 0; frame < 3; frame++) {
      await page.evaluate(() => new Promise(requestAnimationFrame));
      check('Bottom navigation: all tabs', before, await bounds(tabs));
    }
    assert.equal(await tab.getAttribute('aria-selected'), 'true');
  }
  await tabs[3].press('Home');
  assert.equal(await tabs[0].getAttribute('aria-selected'), 'true');
  check('Bottom navigation: all tabs', before, await bounds(tabs));
}

async function cloudFixtures() {
  require(require.resolve('tsx/cjs', { paths: [cloud] }));
  const { createD1Fixture } = require(resolve(cloud, 'test/d1-fixture.ts'));
  const { createEmailLoginApi } = require(resolve(cloud, 'src/email-auth.ts'));
  const { connectPortal } = require(resolve(cloud, 'src/portal.ts'));
  const { randomToken, tokenHash } = require(resolve(cloud, 'src/device-auth.ts'));
  const { PUBLIC_ORIGIN } = require(resolve(cloud, 'src/openfinance.ts'));
  const fixture = createD1Fixture({ after: () => {} });
  try {
    fixture.sqlite.exec(readFileSync(resolve(cloud, 'migrations/0003_email_login.sql'), 'utf8'));
    const env = {
      DB: fixture.db,
      CLIENT_ID: '00000000-0000-4000-8000-000000000011',
      AUTH_PROVIDER: 'firebase',
      FIREBASE_PROJECT_ID: 'katto-fixture',
      FIREBASE_API_KEY: 'AIza' + 'A'.repeat(35),
      AUTH_ALLOWED_EMAIL_SHA256: await tokenHash('owner@example.test'),
    };
    const api = createEmailLoginApi(env, fixture.now, async () => { throw new Error('Unexpected identity lookup'); });
    const session = await api.handle(new Request(PUBLIC_ORIGIN + '/api/auth/login-sessions', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ codeChallenge: randomToken(), state: randomToken(), deviceName: 'Android de teste' }),
    }));
    assert.equal(session.status, 201);
    const login = await api.handle(new Request((await session.json()).url));
    assert.equal(login.status, 200);
    return { '/login': await login.text(), '/connect': await connectPortal().text() };
  } finally {
    fixture.sqlite.close();
  }
}

async function cloudChecks(page, fixtures) {
  await page.route('https://katto.test/**', route => {
    const { pathname } = new URL(route.request().url());
    if (pathname.endsWith('font.woff2')) {
      return route.fulfill({ path: resolve(cloud, 'public/Satoshi-Variable.woff2'), contentType: 'font/woff2' });
    }
    return route.fulfill({ contentType: 'text/html', body: fixtures[pathname] });
  });
  await page.addInitScript(() => {
    window.fetch = () => new Promise(resolveResponse => {
      window.reply = (status, body = {}) => resolveResponse(new Response(JSON.stringify(body), { status }));
    });
  });

  await page.goto('https://katto.test/login');
  await page.evaluate(() => document.fonts.ready);
  const email = page.locator('#email');
  const password = page.locator('#password');
  const submit = page.getByRole('button', { name: 'Entrar e autorizar' });
  const reset = page.locator('#reset');
  const loginControls = [email, password, submit, reset];
  await email.fill('owner@example.test');
  await password.fill('simulated');
  let before = await bounds(loginControls);
  await submit.click();
  check('Login: email, password, submit, reset', before, await bounds(loginControls));
  await page.evaluate(() => window.reply(400));
  await page.getByText('Confira o e-mail e a senha.', { exact: false }).waitFor();
  check('Login: email, password, submit, reset', before, await bounds(loginControls));
  await password.fill('simulated');
  await submit.click();
  const claims = Buffer.from(JSON.stringify({ email_verified: false })).toString('base64url');
  await page.evaluate(token => window.reply(200, { idToken: token }), `x.${claims}.x`);
  await page.locator('#verify').waitFor();
  check('Login: email, password, submit, reset', before, await bounds(loginControls));

  await page.goto('https://katto.test/connect#ticket=' + 'a'.repeat(43));
  await page.evaluate(() => document.fonts.ready);
  const start = page.locator('#start');
  const returnToApp = page.getByRole('link', { name: 'Voltar ao Katto' });
  const actions = [start, returnToApp];
  before = await bounds(actions);
  await start.click();
  check('Bank connection: continue, return', before, await bounds(actions));
  await page.evaluate(() => window.reply(400));
  await page.getByText('Não foi possível preparar esta tentativa.', { exact: false }).waitFor();
  check('Bank failure: return', before.slice(1), await bounds([returnToApp]));
  assert.equal(await start.isVisible(), false);
}

(async () => {
  const fixtures = await cloudFixtures();
  const browser = await chromium.launch({ executablePath: process.env.KATTO_CHROME });
  try {
    for (const width of widths) {
      for (const reducedMotion of ['reduce', 'no-preference']) {
        const page = await browser.newPage({ viewport: { width, height: width === 320 ? 640 : 844 }, reducedMotion });
        try {
          await previewChecks(page);
          await cloudChecks(page, fixtures);
        } finally {
          await page.close();
        }
      }
    }
    for (const [name, delta] of deltas) console.log(`${name}: max ${delta.toFixed(2)}px`);
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
