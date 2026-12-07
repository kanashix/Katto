'use strict';
const assert = require('node:assert/strict');
const path = require('node:path');
const { chromium } = require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');

const preview = new URL(process.env.KATTO_PREVIEW_URL || 'http://127.0.0.1:8916/v7/');
const screenshots = process.env.KATTO_SCREENSHOTS_DIR;

async function assertNeutralCategoryIcons(icons, context) {
  const styles = await icons.evaluateAll(nodes => nodes.map(icon => {
    const style = getComputedStyle(icon);
    return [style.backgroundColor, style.outlineStyle, icon.querySelector('svg').getAttribute('stroke-width')];
  }));
  assert.ok(styles.length > 1, context);
  assert.equal(new Set(styles.map(([background]) => background)).size, 1, context);
  assert.ok(styles.every(([background, outline, stroke]) =>
    background !== 'rgb(242, 47, 22)' && outline === 'none' && stroke === '2'), context);
}

async function assertGoogleOneTransparent(row, context) {
  const badge = row.locator('[data-brand="googleone"]');
  await badge.waitFor();
  const result = await badge.evaluate(async element => {
    const image = element.querySelector('img');
    await image.decode();
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 32;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(image, 0, 0, canvas.width, canvas.height);
    const { data } = ctx.getImageData(0, 0, canvas.width, canvas.height);
    let transparent = 0;
    let colored = 0;
    for (let i = 0; i < data.length; i += 4) {
      if (data[i + 3] === 0) transparent++;
      else if (data[i] !== data[i + 1] || data[i] !== data[i + 2]) colored++;
    }
    return {
      source: image.getAttribute('src'),
      backgrounds: [element, image].map(node => {
        const style = getComputedStyle(node);
        return [style.backgroundColor, style.backgroundImage];
      }),
      transparent,
      colored,
    };
  });
  assert.equal(result.source, 'assets/brands/googleone.svg', context);
  assert.deepEqual(result.backgrounds, Array(2).fill(['rgba(0, 0, 0, 0)', 'none']), context);
  assert.ok(result.transparent > 512 && result.colored > 50, `${context}: ${JSON.stringify(result)}`);
}

async function review(page, theme) {
  const open = screen => page.goto(new URL('?' + new URLSearchParams({ screen, theme }),preview).href);
  const button = name => page.getByRole('button', { name, exact:true });
  const dialog = page.getByRole('dialog');
  const category = dialog.getByLabel('Categoria', { exact:true });
  const capture = name => screenshots && page.screenshot({path:path.join(screenshots,`${theme}-${name}.png`),animations:'disabled'});
  const ledger = page.locator('#ledger-list');
  const row = id => ledger.locator(`[data-entry="${id}"]`);

  await page.goto(preview.href);
  await page.locator(`body[data-theme="${theme}"]`).waitFor();
  await button('Ver meus gastos').click();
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
  await assertNeutralCategoryIcons(ledger.locator('.category-icon-neutral'), `${theme} · Extrato`);
  await assertGoogleOneTransparent(row('google-one'), `${theme} · Extrato`);

  await page.getByRole('tab', {name:'Planejar', exact:true}).click();
  await button('Categorias').click();
  await assertNeutralCategoryIcons(page.locator('.category-row .category-icon-neutral'), `${theme} · Categorias`);
  assert.equal(await button('Criar categoria').evaluate(el => getComputedStyle(el).backgroundColor), 'rgb(242, 47, 22)');
  const expectFocus = async name => {
    assert.ok(await button(name).evaluate(el =>
      el === document.activeElement && el.matches(':focus-visible')), `${theme}: foco visível em ${name}`);
  };
  await button('Lista').focus();
  await page.keyboard.press('Tab');
  await expectFocus('Selecionar');
  await page.keyboard.press('Enter');
  await expectFocus('Selecionar');
  assert.equal(await button('Selecionar').getAttribute('aria-pressed'), 'true');
  const food = page.locator('[data-category-toggle="food"]');
  const foodIcon = food.locator('.category-icon-neutral');
  assert.equal(await food.getAttribute('aria-pressed'), 'true');
  assert.equal(await foodIcon.evaluate(el => getComputedStyle(el).outlineColor), 'rgb(242, 47, 22)');
  await food.click();
  assert.equal(await food.getAttribute('aria-pressed'), 'false');
  assert.equal(await foodIcon.evaluate(el => getComputedStyle(el).outlineStyle), 'none');
  await food.click();
  await button('Selecionar').focus();
  await page.keyboard.press('Shift+Tab');
  await page.keyboard.press('Space');
  await expectFocus('Lista');
  assert.equal(await button('Lista').getAttribute('aria-pressed'), 'true');

  await page.keyboard.press('Tab');
  await page.keyboard.press('Tab');
  await page.keyboard.press('Tab');
  await expectFocus('Reordenar');
  await page.keyboard.press('Enter');
  await expectFocus('Concluir');
  await page.getByRole('heading', {name:'Ordem dos seletores'}).waitFor();
  await page.keyboard.press('Space');
  await expectFocus('Reordenar');
  assert.equal(await page.getByRole('heading', {name:'Ordem dos seletores'}).count(), 0);

  await page.keyboard.press('Tab');
  await expectFocus('Criar categoria');
  await page.keyboard.press('Enter');
  await dialog.waitFor();
  await expectFocus('Fechar');
  await page.keyboard.press('Escape');
  await dialog.waitFor({state:'hidden'});
  await expectFocus('Criar categoria');

  await page.keyboard.press('Enter');
  await page.keyboard.press('Tab');
  await page.keyboard.press('Control+a');
  await page.keyboard.type('Categoria de teste');
  await page.keyboard.press('Enter');
  await dialog.waitFor({state:'hidden'});
  await expectFocus('Criar categoria');
  await button('Editar Categoria de teste').waitFor();
  process.stdout.write(`${theme}: Lista, Selecionar, Reordenar e Criar categoria conferidos pelo teclado\n`);
  process.stdout.write(`${theme}: ícones neutros, seleção e ação principal Keyline aprovados\n`);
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

  await page.getByRole('tab', {name:'Planejar', exact:true}).click();
  await button('Assinaturas').click();
  const charges = page.locator('section:has(h2:text-is("Próximas cobranças"))');
  assert.deepEqual(await charges.locator('[data-brand]').evaluateAll(nodes=>nodes.map(el=>el.dataset.brand)), ['netflix','spotify','googleone']);
  await charges.locator('img').evaluateAll(nodes=>Promise.all(nodes.map(img=>img.decode())));
  await assertGoogleOneTransparent(charges.locator('[data-entry="google-one"]'), `${theme} · Assinaturas`);
  process.stdout.write(`${theme}: Google One sem fundo no Extrato e em Assinaturas\n`);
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

  await page.clock.install({time:new Date('2026-11-25T15:00:00Z')});
  const syncPreview = new URL('?' + new URLSearchParams({screen:'Extrato', theme, 'sync-demo':'fail'}), preview);
  await page.goto(syncPreview.href);
  await page.locator('#ledger-more summary').click();
  const syncPanel = page.locator('.sync-panel');
  const status = syncPanel.getByRole('status');
  const refresh = syncPanel.getByRole('button', {name:'Atualizar'});
  const lastSync = status.locator('small');
  const initialTime = await lastSync.textContent();
  const initialBounds = await refresh.boundingBox();
  const originalRows = await ledger.innerText();
  const icon = () => syncPanel.locator('.sync-icon svg').innerHTML();
  assert.equal(await status.locator('strong').textContent(), 'Atualizado');
  assert.equal((await syncPanel.boundingBox()).height, 76, `${theme}: painel compacto a 320 px`);
  const readyIcon = await icon();
  await capture('sincronizacao-atualizada');

  await refresh.focus();
  await page.keyboard.press('Enter');
  assert.equal(await status.locator('strong').textContent(), 'Atualizando…');
  assert.equal(await refresh.getAttribute('aria-disabled'), 'true');
  assert.deepEqual(await refresh.boundingBox(), initialBounds);
  const updatingIcon = await icon();
  await capture('sincronizacao-atualizando');
  await page.clock.runFor(650);
  assert.equal(await status.locator('strong').textContent(), 'Falha ao atualizar');
  assert.equal(await lastSync.textContent(), initialTime);
  assert.equal(new Set([readyIcon,updatingIcon,await icon()]).size, 3);
  assert.equal(await ledger.innerText(), originalRows);
  assert.deepEqual(await refresh.boundingBox(), initialBounds);
  assert.ok(await refresh.evaluate(el => el === document.activeElement));
  await capture('sincronizacao-falha');

  await page.keyboard.press('Enter');
  await page.clock.runFor(650);
  assert.equal(await status.locator('strong').textContent(), 'Atualizado');
  assert.notEqual(await lastSync.textContent(), initialTime);
  assert.equal(await refresh.getAttribute('aria-disabled'), 'false');
  assert.deepEqual(await refresh.boundingBox(), initialBounds);
  process.stdout.write(`${theme}: sincronização, falha e nova tentativa no Extrato aprovadas\n`);
}

(async () => {
  const browser = await chromium.launch({args:['--no-sandbox']});
  try {
    for (const theme of ['light','dark']) {
      const page = await browser.newPage({viewport:{width:390,height:844},colorScheme:theme,reducedMotion:theme==='light'?'reduce':'no-preference'});
      const errors = [];
      page.on('pageerror', error=>errors.push(error.message));
      page.on('response', response=>{if(response.status()>=400)errors.push(response.url());});
      await review(page,theme);
      assert.deepEqual(errors,[]);
      await page.close();
      process.stdout.write(`${theme}: gráfico, Extrato, regras e assinaturas aprovados\n`);
    }
    const legacy = await browser.newPage();
    await legacy.addInitScript(() => {
      const key = 'katto-preview-v7';
      if (!localStorage.getItem(key)) localStorage.setItem(key, JSON.stringify({
        theme:'dark',
        bankCategories:{market:'leisure'},
        bankRules:{'mercado da semana|expense':'other'},
      }));
    });
    await legacy.goto(new URL('?screen=Extrato', preview).href);
    const oldRow = legacy.locator('#ledger-list [data-entry="market"]');
    assert.match(await oldRow.innerText(), /Lazer/);
    assert.match(await legacy.locator('#ledger-list [data-entry="market-second"]').innerText(), /Outros/);
    await legacy.getByRole('button', {name:'Próximo mês'}).click();
    assert.match(await oldRow.innerText(), /Lazer/);
    assert.equal(await legacy.locator('body').getAttribute('data-theme'), 'dark');
    await legacy.close();
    process.stdout.write('Preferências e correções locais anteriores preservadas\n');
  } finally {
    await browser.close();
  }
})().catch(error=>{console.error(error);process.exitCode=1;});
