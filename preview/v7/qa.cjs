const assert = require('node:assert/strict');
const { chromium } = require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');

const previewUrl = process.env.KATTO_PREVIEW_URL || 'http://127.0.0.1:8916/v7/index.html';
const views = ['Resumo', 'Extrato', 'Agenda', 'Planejar', 'Cartões', 'Categorias',
  'Editar resumo', 'Open Finance', 'Entrar'];
const widths = [320, 360, 432, 1280];

function contrast(foreground, background) {
  function luminance(rgb) {
    return rgb.map(value => value / 255)
      .map(value => value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4)
      .reduce((sum, value, index) => sum + value * [0.2126, 0.7152, 0.0722][index], 0);
  }
  const values = [luminance(foreground), luminance(background)].sort((a, b) => a - b);
  return (values[1] + 0.05) / (values[0] + 0.05);
}

(async () => {
  const browser = await chromium.launch({ args: ['--no-sandbox'] });
  const warnings = [];
  const external = [];
  const failingResponses = [];
  const origin = new URL(previewUrl).origin;
  async function pageFor(options) {
    const page = await browser.newPage(options);
    page.setDefaultTimeout(3000);
    page.on('pageerror', error => warnings.push(error.message));
    page.on('console', message => {
      if (['error', 'warning'].includes(message.type())) warnings.push(message.text());
    });
    page.on('response', response => {
      if (response.status() >= 400) failingResponses.push(response.url() + ' ' + response.status());
    });
    await page.route('**/*', route => {
      const url = new URL(route.request().url());
      if (url.origin === origin) return route.continue();
      external.push(url.origin);
      return route.abort();
    });
    return page;
  }

  try {
    const mobile = await pageFor({ viewport: { width: 320, height: 750 }, reducedMotion: 'reduce' });
    const navTab = name => mobile.locator('.bottom-nav').getByRole('tab', { name, exact: true });
    const ledgerTab = name => mobile.locator('#ledger-tabs').getByRole('tab', { name, exact: true });
    const ids = () => mobile.locator('#ledger-list [data-entry]').evaluateAll(elements =>
      elements.map(element => element.dataset.entry).sort());
    const selected = async tab => {
      assert.equal(await tab.getAttribute('aria-selected'), 'true');
      assert.equal(await tab.evaluate(element => element === document.activeElement), true);
    };
    const hasRealPanel = async tab => {
      const panelId = await tab.getAttribute('aria-controls');
      assert(panelId, 'Aba deve indicar o painel controlado');
      const panel = mobile.locator('#' + panelId);
      assert.equal(await panel.getAttribute('role'), 'tabpanel');
      assert.equal(await panel.getAttribute('aria-labelledby'), await tab.getAttribute('id'));
    };

    await mobile.goto(previewUrl);
    await mobile.keyboard.press('Tab');
    const skip = mobile.getByRole('link', { name: 'Ir para o conteúdo' });
    assert.equal(await skip.evaluate(element => element === document.activeElement), true);
    await mobile.keyboard.press('Enter');
    assert.equal(await mobile.locator('#screen').evaluate(element => element === document.activeElement), true);
    await navTab('Resumo').focus();
    await mobile.keyboard.press('End');
    await selected(navTab('Planejar'));
    await hasRealPanel(navTab('Planejar'));
    await mobile.keyboard.press('Home');
    await selected(navTab('Resumo'));
    await mobile.keyboard.press('ArrowLeft');
    await selected(navTab('Planejar'));
    await mobile.keyboard.press('ArrowRight');
    await selected(navTab('Resumo'));
    await mobile.keyboard.press('ArrowRight');
    await selected(navTab('Extrato'));
    const navVisibility = await mobile.locator('.bottom-nav [role=tab]').evaluateAll(tabs =>
      tabs.map(tab => {
        const label = tab.querySelector('.ease-expandable__label');
        return { selected: tab.getAttribute('aria-selected') === 'true',
          labelWidth: label.getBoundingClientRect().width };
      }));
    for (const item of navVisibility) assert.equal(item.labelWidth > 0, item.selected);
    assert.equal(await mobile.locator('#screen').evaluate(element => getComputedStyle(element).animationName), 'none');

    await ledgerTab('Todos').focus();
    await mobile.keyboard.press('ArrowRight');
    await selected(ledgerTab('Receitas'));
    await hasRealPanel(ledgerTab('Receitas'));
    assert.deepEqual(await ids(), ['freelance', 'salary']);
    await mobile.keyboard.press('End');
    await selected(ledgerTab('Pendentes'));
    assert.deepEqual(await ids(), ['freelance', 'google-one', 'health', 'installment', 'spotify', 'subscription']);
    await mobile.keyboard.press('Home');
    await selected(ledgerTab('Todos'));
    await ledgerTab('Despesas').click();
    await mobile.locator('#ledger-more summary').click();
    await mobile.selectOption('#origin-filter', 'Bancários');
    assert.deepEqual(await ids(), ['market', 'market-second', 'transport']);
    await mobile.selectOption('#category-filter', 'food');
    assert.deepEqual(await ids(), ['market', 'market-second']);
    const movement = mobile.locator('[data-entry="market"]');
    await movement.click();
    const dialog = mobile.getByRole('dialog');
    const focusable = dialog.locator('button:visible:not([disabled]), input:visible:not([disabled]), select:visible:not([disabled])');
    await focusable.last().focus();
    await mobile.keyboard.press('Tab');
    assert.equal(await focusable.first().evaluate(element => element === document.activeElement), true);
    await mobile.keyboard.press('Shift+Tab');
    assert.equal(await focusable.last().evaluate(element => element === document.activeElement), true);
    await mobile.keyboard.press('Escape');
    assert.equal(await dialog.isVisible(), false);
    assert.equal(await movement.evaluate(element => element === document.activeElement), true);
    await movement.click();
    await dialog.locator('[name="bank-category"]').selectOption('transport');
    await dialog.getByRole('button', { name: 'Salvar categoria' }).click();
    assert.deepEqual(await ids(), ['market-second']);
    await mobile.reload();
    await navTab('Extrato').click();
    await mobile.locator('[data-entry="market"]').click();
    assert.equal(await dialog.locator('[name="bank-category"]').inputValue(), 'transport');
    await dialog.getByRole('button', { name: 'Fechar' }).click();
    await mobile.locator('#ledger-search').fill('teste-sem-resultado');
    assert.deepEqual(await ids(), []);
    assert.equal(await mobile.getByText('Nenhum lançamento encontrado.', { exact: false }).isVisible(), true);

    await mobile.emulateMedia({ colorScheme: 'light' });
    await mobile.locator('#app-header [data-action=settings]').click();
    await mobile.getByRole('combobox', { name: 'Aparência' }).selectOption('dark');
    assert.equal(await mobile.locator('body').getAttribute('data-theme'), 'dark');
    assert.equal(await mobile.locator('html').getAttribute('data-theme-reveal'), null);
    await mobile.reload();
    assert.equal(await mobile.locator('body').getAttribute('data-theme'), 'dark');
    await mobile.setViewportSize({ width: 1280, height: 920 });
    await mobile.locator('#app-header [data-action=settings]').click();
    await mobile.selectOption('#theme-select', 'system');
    assert.equal(await mobile.locator('body').getAttribute('data-theme'), 'light');
    await mobile.emulateMedia({ colorScheme: 'dark' });
    await mobile.waitForFunction(() => document.body.dataset.theme === 'dark');
    await mobile.reload();
    await mobile.locator('#app-header [data-action=settings]').click();
    assert.equal(await mobile.locator('#theme-select').inputValue(), 'system');
    await mobile.close();
    console.log('PASS navegação, painel acessível, foco, filtros, categoria persistente, diálogo e tema com movimento reduzido');

    const responsive = await pageFor({ reducedMotion: 'reduce' });
    const issues = [];
    for (const colorScheme of ['light', 'dark']) {
      await responsive.emulateMedia({ colorScheme });
      for (const width of widths) {
        await responsive.setViewportSize({ width, height: width < 600 ? 800 : 960 });
        for (const view of views) {
          const url = new URL(previewUrl);
          url.searchParams.set('screen', view);
          url.searchParams.set('theme', 'system');
          await responsive.goto(url.href);
          await responsive.locator('.bottom-nav [role=tab]').first().waitFor();
          if (view === 'Categorias') await responsive.locator('[data-action="toggle-reorder"]').click();
          const status = await responsive.evaluate(() => {
            const overflowing = ['.preview-shell', '.device', '#screen', '.bottom-nav']
              .filter(selector => {
                const el = document.querySelector(selector);
                return el.scrollWidth > el.clientWidth + 1;
              });
            if (document.documentElement.scrollWidth > innerWidth) overflowing.push('document');
            const small = [...document.querySelectorAll('button:not([disabled]),input:not([disabled]),select:not([disabled])')]
              .filter(element => {
                const rect = element.getBoundingClientRect();
                return rect.width > 0 && rect.height > 0 && getComputedStyle(element).visibility !== 'hidden'
                  && (rect.width < 44 || rect.height < 44);
              }).map(el => el.getAttribute('aria-label') || el.textContent.trim() || el.name || el.type);
            const left = getComputedStyle(document.body).getPropertyValue('--color-action').trim();
            const list = document.querySelector('#ledger-tabs');
            const clippedTabs = list ? [...list.querySelectorAll('[role="tab"] span.ease-tabs__text')]
              .filter(label => {
                const bounds = label.getBoundingClientRect();
                const container = list.getBoundingClientRect();
                return bounds.right > container.right + 1 || bounds.left < container.left - 1;
              }).map(label => label.textContent) : [];
            return { overflowing, small, clippedTabs, accent: left };
          });
          if (status.overflowing.length || status.small.length || status.clippedTabs.length) {
            issues.push({ colorScheme, width, view, ...status });
          }
          assert.equal(status.accent, '#F22F16');
        }
      }
      await responsive.setViewportSize({ width: 360, height: 800 });
      const url = new URL(previewUrl);
      url.searchParams.set('screen', 'Extrato');
      await responsive.goto(url.href);
      await responsive.locator('.bottom-nav [role=tab]').first().waitFor();
      if (process.env.KATTO_SCREENSHOTS_DIR) {
        await responsive.screenshot({ path: process.env.KATTO_SCREENSHOTS_DIR + '/katto-v7-extrato-' + colorScheme + '.png' });
      }
      await responsive.locator('.bottom-nav').getByRole('tab', { name: 'Resumo' }).click();
      if (process.env.KATTO_SCREENSHOTS_DIR) {
        await responsive.screenshot({ path: process.env.KATTO_SCREENSHOTS_DIR + '/katto-v7-resumo-' + colorScheme + '.png' });
      }
      const pair = await responsive.locator('.balance-block').evaluate(element => {
        const style = getComputedStyle(element);
        const numbers = css => css.match(/\d+/g).slice(0, 3).map(Number);
        return [numbers(style.color), numbers(style.backgroundColor)];
      });
      assert(contrast(...pair) >= 4.5, 'Texto principal sobre a cor de ação');
      console.log(`Contraste sobre o vermelho no tema ${colorScheme}: ${contrast(...pair).toFixed(2)}:1`);
    }
    await responsive.close();
    assert.deepEqual(issues, [], JSON.stringify(issues, null, 2));

    const animated = await pageFor({ viewport: { width: 360, height: 800 }, colorScheme: 'light' });
    await animated.goto(previewUrl);
    await animated.locator('#app-header [data-action=settings]').click();
    await animated.getByRole('combobox', { name: 'Aparência' }).selectOption('dark');
    await animated.waitForFunction(() => document.body.dataset.theme === 'dark');
    await animated.waitForFunction(() => !document.documentElement.hasAttribute('data-theme-reveal'));
    await animated.close();

    assert.deepEqual(warnings, []);
    assert.deepEqual(failingResponses, []);
    assert.deepEqual(external, []);
    console.log(`PASS ${views.length * widths.length * 2} combinações de tela/tema/largura, contraste do saldo e transição de tema, sem falhas HTTP ou pedidos externos`);
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
