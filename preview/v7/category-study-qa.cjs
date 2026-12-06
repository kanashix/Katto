'use strict';
const assert = require('node:assert/strict');
const path = require('node:path');
const { chromium } = require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');

const preview = new URL(process.env.KATTO_PREVIEW_URL || 'http://127.0.0.1:8916/v7/');
const screenshots = process.env.KATTO_SCREENSHOTS_DIR;

async function review(page, theme) {
  const open = screen => page.goto(new URL('?' + new URLSearchParams({ study:'categories', screen, theme }),preview).href);
  const button = name => page.getByRole('button', { name, exact:true });
  const dialog = page.getByRole('dialog');
  const category = dialog.getByLabel('Categoria', { exact:true });
  const capture = name => screenshots && page.screenshot({path:path.join(screenshots,`${theme}-${name}.png`),animations:'disabled'});
  const ledger = page.locator('#ledger-list');
  const row = id => ledger.locator(`[data-entry="${id}"]`);

  await open('Gráficos');
  await page.locator(`body[data-theme="${theme}"]`).waitFor();
  await page.getByText('Total do mês', { exact:true }).waitFor();
  const measure = button('% do total');
  await measure.scrollIntoViewIfNeeded();
  const original = await measure.boundingBox();
  await measure.press('Space');
  assert.equal(await measure.getAttribute('aria-pressed'), 'true');
  assert.ok(Math.abs((await measure.boundingBox()).y - original.y) <= 1);
  const home = page.locator('button[data-segment="home"]');
  assert.match(await home.locator('.money').textContent(), /%/);
  const ring = page.locator('.donut-wrap svg').first();
  await ring.scrollIntoViewIfNeeded();
  const arc = await ring.boundingBox();
  await page.mouse.click(arc.x+arc.width*187/208,arc.y+arc.height/2);
  assert.equal(await home.getAttribute('aria-pressed'), 'true');
  await home.press('Space');
  assert.equal(await home.getAttribute('aria-pressed'), 'false');
  await home.press('Space');
  assert.equal(await home.getAttribute('aria-pressed'), 'true');
  await page.locator('.donut-wrap').scrollIntoViewIfNeeded();
  await capture('grafico');
  await button('Ver lançamentos').click();
  await button('Remover filtro Moradia').waitFor();
  assert.match(await ledger.innerText(), /Aluguel/);
  assert.equal(await ledger.locator('[data-entry]').count(), 1);
  await capture('extrato');
  await button('Remover filtro Moradia').click();
  assert.ok(await ledger.locator('[data-entry]').count() > 1);

  await open('Categorias');
  await button('Regras de categorização').click();
  const editRule = button('Editar regra de Mercado da semana');
  await editRule.click();
  assert.equal(await dialog.locator('.study-matches li').count(), 2);
  await capture('regra');
  await category.selectOption('other');
  await button('Salvar regra').click();
  await button('Ver despesas bancárias').click();
  assert.match(await row('market').innerText(), /Outros/);
  assert.match(await row('market-second').innerText(), /Outros/);
  await row('market').click();
  await category.selectOption('leisure');
  await button('Salvar categoria').click();
  assert.match(await row('market').innerText(), /Lazer/);
  assert.match(await row('market-second').innerText(), /Outros/);
  await open('Regras de categorização');
  await editRule.click();
  assert.equal(await category.inputValue(), 'other');
  assert.equal(await dialog.locator('.study-matches li').count(), 1);
  await button('Remover regra').click();
  await button('Remover regra').click();
  await button('Ver despesas bancárias').click();
  assert.match(await row('market').innerText(), /Lazer/);
  assert.match(await row('market-second').innerText(), /Alimentação/);
  await row('market-second').click();
  await category.selectOption('other');
  await dialog.getByRole('radio', { name:'Aplicar a semelhantes' }).check();
  await button('Salvar categoria').click();
  await open('Regras de categorização');
  assert.match(await editRule.innerText(), /Outros/);

  await open('Assinaturas');
  const charges = page.locator('section:has(h2:text-is("Próximas cobranças"))');
  assert.deepEqual(await charges.locator('[data-brand]').evaluateAll(nodes=>nodes.map(el=>el.dataset.brand)), ['netflix','spotify','googleone']);
  await charges.locator('img').evaluateAll(nodes=>Promise.all(nodes.map(img=>img.decode())));
  assert.match(await charges.innerText(), /18\/11 · Fatura do cartão/);
  assert.match(await charges.innerText(), /24\/11 · Pix · anual/);
  assert.match(await page.locator('#screen').innerText(), /1\.221,60/);
  assert.match(await page.locator('#screen').innerText(), /101,80/);
  await capture('assinaturas');
  await charges.locator('[data-entry="spotify"]').click();
  await button('Ver fatura').click();
  await page.getByRole('heading', {name:'Cartões',exact:true}).waitFor();
  assert.equal(await page.locator('#screen [data-entry="spotify"]').count(), 1);
  assert.match(await page.locator('.wallet-card').innerText(), /867,50/);
  await open('Assinaturas');
  await button('Próximo mês').click();
  assert.equal(await charges.locator('[data-entry="google-one"]').count(), 0);
  assert.match(await page.locator('#screen').innerText(), /1\.221,60/);
  await page.setViewportSize({width:320,height:740});
  assert.ok(await page.evaluate(()=>document.documentElement.scrollWidth<=innerWidth));
  await button('Dados e privacidade').click();
  await page.locator('#theme-select').selectOption(theme==='light'?'dark':'light');
  await page.locator(`body[data-theme="${theme==='light'?'dark':'light'}"]`).waitFor();
}

(async () => {
  const browser = await chromium.launch({args:['--no-sandbox']});
  try {
    for (const theme of ['light','dark']) {
      const page = await browser.newPage({viewport:{width:390,height:844},reducedMotion:theme==='light'?'reduce':'no-preference'});
      const errors = [];
      page.on('pageerror', error=>errors.push(error.message));
      page.on('response', response=>{if(response.status()>=400)errors.push(response.url());});
      await review(page,theme);
      await page.goto(preview.href);
      assert.equal(await page.locator('[data-chart-measure]').count(),0);
      assert.deepEqual(errors,[]);
      await page.close();
      process.stdout.write(`${theme}: gráfico, Extrato, regras e assinaturas aprovados\n`);
    }
  } finally {
    await browser.close();
  }
})().catch(error=>{console.error(error);process.exitCode=1;});
