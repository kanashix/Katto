const assert = require('node:assert/strict');
const { chromium } = require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');

const previewUrl = process.env.KATTO_PREVIEW_URL || 'http://127.0.0.1:8916/v7/index.html';
const widths = [320, 360, 432, 1280];

async function assertWidth(button, expected, context) {
  const label = (await button.textContent()).trim();
  const { width } = await button.boundingBox();
  assert(Math.abs(width - expected) <= 1,
    `${context} — ${label}: ${width.toFixed(2)} px, esperado ${expected} ± 1 px`);
}

async function assertTabularDigits(page, context) {
  const result = await page.locator('#ledger-list .transaction-amount').first().evaluate(amount => {
    const style = getComputedStyle(amount);
    const probe = document.createElement('span');
    probe.style.cssText = 'position:absolute;white-space:nowrap;letter-spacing:0';
    amount.append(probe);

    function digitSpread() {
      const widths = Array.from('0123456789', digit => {
        probe.textContent = digit;
        return probe.getBoundingClientRect().width;
      });
      return Math.max(...widths) - Math.min(...widths);
    }

    const tabularSpread = digitSpread();
    probe.style.fontVariantNumeric = 'normal';
    probe.style.fontFeatureSettings = 'normal';
    const proportionalSpread = digitSpread();
    probe.remove();
    return {
      family: style.fontFamily,
      figtreeLoaded: [...document.fonts].some(font => font.family === 'Figtree' && font.status === 'loaded'),
      variant: style.fontVariantNumeric,
      tabularSpread,
      proportionalSpread,
    };
  });

  assert.match(result.family, /^Figtree(?:,|$)/, context);
  assert(result.figtreeLoaded, `${context} — Figtree não carregou`);
  assert.equal(result.variant, 'tabular-nums', context);
  assert(result.tabularSpread < 0.01, `${context} — os dígitos têm larguras diferentes`);
  assert(result.proportionalSpread > 0.5, `${context} — desativar números tabulares não mudou as larguras`);
}

async function assertSummaryControls(page, context) {
  assert.equal(await page.locator('#theme-mobile, #theme-desktop, #theme-select').count(), 0, context);
  const info = page.locator('.projection').getByRole('button');
  const details = page.locator('#projection-details');
  const initial = await info.boundingBox();
  assert.equal(await info.getAttribute('aria-expanded'), 'false', context);
  await info.press('Enter');
  assert.equal(await info.getAttribute('aria-expanded'), 'true', context);
  assert(await details.isVisible(), context);
  const expanded = await info.boundingBox();
  assert(Math.abs(initial.x - expanded.x) <= 1 && Math.abs(initial.y - expanded.y) <= 1,
    `${context} — o ícone de cálculo mudou de posição ao abrir`);
  assert.equal(await info.evaluate(button => button === document.activeElement), true, context);

  const cents = text => Number(text.replace(/[^0-9]/g, '')) * (text.trim().startsWith('−') ? -1 : 1);
  const [balance, incoming, outgoing] = (await details.locator('dd').allTextContents()).map(cents);
  assert.equal(balance + incoming + outgoing, cents(await page.locator('.projection strong').textContent()), context);
  await details.getByRole('button', { name: 'Ver lançamentos' }).click();
  assert.equal(await page.locator('#app-header h1').textContent(), 'Extrato', context);
  await page.locator('.bottom-nav').getByRole('tab', { name: 'Resumo', exact: true }).click();
}

(async () => {
  const browser = await chromium.launch();
  try {
    for (const theme of ['light', 'dark']) {
      const page = await browser.newPage({ colorScheme: theme, reducedMotion: 'reduce' });
      for (const width of widths) {
        const context = `${theme} / ${width} px`;
        await page.setViewportSize({ width, height: 960 });
        await page.goto(previewUrl);
        await page.locator('.bottom-nav [role=tab]').first().waitFor();
        await page.evaluate(() => document.fonts.ready);
        assert.equal(await page.locator('body').getAttribute('data-theme'), theme, context);

        await assertSummaryControls(page, context);

        const customize = page.getByRole('button', { name: 'Personalizar resumo', exact: true });
        await assertWidth(customize, 153, context);
        await customize.click();

        const reorder = page.locator('#screen [data-action="toggle-feed-order"]');
        assert.equal(await reorder.getAttribute('aria-pressed'), 'false', context);
        await assertWidth(reorder, 165, context);
        await reorder.click();
        assert.equal(await reorder.getAttribute('aria-pressed'), 'true', context);
        await assertWidth(reorder, 192, context);
        await reorder.click();
        await assertWidth(reorder, 165, context);

        await page.locator('.bottom-nav').getByRole('tab', { name: 'Extrato', exact: true }).click();
        await assertTabularDigits(page, context);
        console.log(`PASS ${context}: botões de 153, 165 e 192 px e dígitos tabulares no Extrato, cabeçalho sem tema e cálculo do saldo previsto`);
      }
      await page.close();
    }
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
