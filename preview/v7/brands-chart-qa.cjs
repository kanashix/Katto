'use strict';
const assert = require('node:assert/strict');
const { chromium } = require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');
const path = require('node:path');

const preview = process.env.KATTO_PREVIEW_URL || 'http://127.0.0.1:8916/v7/index.html';
const screenshots = process.env.KATTO_SCREENSHOTS_DIR;
const url = (screen, theme) => {
  const target = new URL(preview);
  target.searchParams.set('screen', screen);
  if (theme) target.searchParams.set('theme', theme);
  return target.href;
};
const issues = [];

(async () => {
  const browser = await chromium.launch({ args: ['--no-sandbox'] });
  const page = await browser.newPage({ reducedMotion: 'reduce' });
  const network = [];
  page.on('pageerror', error => network.push(error.message));
  page.on('console', message => {
    if (['error', 'warning'].includes(message.type())) network.push(message.text());
  });
  page.on('response', response => {
    if (!response.ok() && response.status() !== 304) network.push(`HTTP ${response.status()} ${response.url()}`);
  });
  await page.route('**/*', route => {
    const request = new URL(route.request().url());
    if (request.origin === new URL(preview).origin) return route.continue();
    network.push(`Pedido externo ${request.origin}`);
    return route.abort();
  });
  try {
    for (const theme of ['light', 'dark']) {
      for (const width of [320, 360, 1280]) {
        await page.setViewportSize({ width, height: width === 360 ? 1200 : width > 600 ? 1080 : 800 });
        await page.goto(url('Gráficos', theme));
        const card = page.locator('.donut-wrap').locator('..');
        const ring = await card.evaluate(element => {
          const total = element.querySelector('.donut-center .money').textContent;
          const firstSegment = element.querySelector('[data-chart-category]');
          const svg = element.querySelector('.donut-wrap svg');
          const amount = element.querySelector('.donut-center .money');
          const ringInnerDiameter = (2 * Number(firstSegment.getAttribute('r')) - parseFloat(getComputedStyle(firstSegment).strokeWidth)) * svg.getBoundingClientRect().width / 208;
          const context = document.createElement('canvas').getContext('2d', { willReadFrequently: true });
          function luminance(color) {
            context.fillStyle = color;
            context.fillRect(0, 0, 1, 1);
            return [...context.getImageData(0, 0, 1, 1).data].slice(0, 3)
              .map(channel => channel / 255)
              .map(channel => channel <= 0.04045 ? channel / 12.92 : ((channel + 0.055) / 1.055) ** 2.4)
              .reduce((sum, channel, index) => sum + channel * [0.2126, 0.7152, 0.0722][index], 0);
          }
          const background = luminance(getComputedStyle(element).backgroundColor);
          const parts = [...element.querySelectorAll('[data-chart-category]')].map(segment => {
            const id = segment.dataset.chartCategory;
            const legend = element.querySelector(`button[data-segment="${CSS.escape(id)}"]`);
            const swatch = legend?.querySelector('.swatch-dot');
            const color = getComputedStyle(segment).stroke;
            const foreground = luminance(color);
            return {
              id,
              color,
              contrast: (Math.max(foreground, background) + 0.05) / (Math.min(foreground, background) + 0.05),
              colorLegend: swatch && getComputedStyle(swatch).backgroundColor,
              value: legend?.querySelector('.money').textContent,
              percent: legend?.querySelector('.legend-percent').textContent,
              label: segment.getAttribute('aria-label'),
              dash: parseFloat(segment.getAttribute('stroke-dasharray')),
              target: legend?.getBoundingClientRect().height || 0,
              overflow: legend && legend.scrollWidth > legend.clientWidth + 1,
            };
          });
          return { total, parts, amountFits: amount.getBoundingClientRect().width <= ringInnerDiameter + 1, horizontalOverflow: element.scrollWidth > element.clientWidth + 1 };
        });
        assert.match(ring.total, /4\.176,40/);
        assert.equal(ring.parts.length, 6);
        assert.equal(new Set(ring.parts.map(part => part.color)).size, 6);
        assert.equal(ring.horizontalOverflow, false);
        if (!ring.amountFits) issues.push(`Valor cruza anel em ${width}px / ${theme}`);
        for (const part of ring.parts) {
          assert.equal(part.color, part.colorLegend, part.id);
          assert(part.label.includes(part.value), part.id);
          assert(part.label.includes(part.percent.replace('%', ' por cento')), part.id);
          assert(part.dash > 0, part.id);
          if (part.contrast < 3) issues.push(`Contraste ${part.id} ${part.contrast.toFixed(2)}:1 em ${theme}`);
          assert(part.target >= 44, part.id);
          assert.equal(part.overflow, false, part.id);
        }
        const home = card.locator('button[data-segment="home"]');
        await home.focus();
        await home.press('Enter');
        assert.equal(await home.getAttribute('aria-pressed'), 'true');
        assert.match(await card.locator('.donut-center').innerText(), /Moradia/);
        if (!await home.evaluate(element => element === document.activeElement)) {
          issues.push(`Legenda perde foco após Enter em ${width}px / ${theme}`);
        }
        await home.press('Space');
        assert.equal(await home.getAttribute('aria-pressed'), 'false');
        if (screenshots && (width === 360 || width === 1280)) {
          await page.locator('.donut-center .money').evaluate(element => {
            if (document.activeElement instanceof HTMLElement) document.activeElement.blur();
          });
          await card.screenshot({ path: path.join(screenshots, `katto-chart-${theme}${width === 1280 ? '-desktop' : ''}.png`) });
        }

        await page.goto(url('Assinaturas', theme));
        const brand = page.locator('[data-entry="subscription"] img');
        assert.equal(await brand.getAttribute('src'), 'assets/brands/netflix.svg');
        await brand.scrollIntoViewIfNeeded();
        await brand.evaluate(element => element.decode());
        assert(await brand.evaluate(element => element.naturalWidth > 0));
        assert.equal(await page.locator('[data-service]').count(), 34);
        await page.getByText('Catálogo de assinaturas', {exact:false}).first().click();
        const artwork = await page.locator('#subscription-catalog .brand-icon[data-artwork="true"]').evaluateAll(badges =>
          badges.map(badge => [badge.dataset.brand, getComputedStyle(badge).backgroundColor,
            badge.clientWidth, badge.clientHeight, badge.firstElementChild.clientWidth, badge.firstElementChild.clientHeight]));
        for (const [id, background, width, height, imageWidth, imageHeight] of artwork) {
          assert.equal(background, 'rgba(0, 0, 0, 0)', id);
          assert.deepEqual([width, height, imageWidth, imageHeight], [44, 44, 44, 44], id);
        }
        assert(artwork.some(([id]) => id === 'disneyplus'));
        for (const id of ['max', 'eaplay', 'ubisoftplus']) {
          const logo = page.locator(`#subscription-catalog [data-brand="${id}"] img`);
          assert.equal(await logo.evaluate(image => getComputedStyle(image).filter),
            theme === 'dark' ? 'invert(1)' : 'none', id);
        }
        const googleOne = page.locator('#subscription-catalog [data-brand="googleone"]');
        assert.equal(await googleOne.locator('img').getAttribute('src'), 'assets/brands/googleone.svg');
        assert.equal(await googleOne.evaluate(badge => getComputedStyle(badge).backgroundColor), 'rgba(0, 0, 0, 0)');
        await page.goto(url('Extrato', theme));
        const googleOneCharge = page.locator('[data-entry="google-one"] [data-brand="googleone"]');
        assert.equal(await googleOneCharge.locator('img').getAttribute('src'), 'assets/brands/googleone.svg');
        assert.equal(await googleOneCharge.evaluate(badge => getComputedStyle(badge).backgroundColor), 'rgba(0, 0, 0, 0)');
        await page.goto(url('Assinaturas', theme));
        await page.getByText('Catálogo de assinaturas', {exact:false}).first().click();
        const search = page.getByRole('textbox', { name: 'Buscar assinatura no catálogo' });
        await search.fill('Netflix');
        assert.equal(await page.locator('[data-service]').count(), 1);
        const netflix = page.locator('[data-service="netflix"]');
        await netflix.focus();
        await netflix.press('Enter');
        const modal = page.getByRole('dialog', { name: 'Netflix' });
        assert(await modal.isVisible());
        for (const key of ['Tab', 'Tab', 'Shift+Tab', 'Shift+Tab']) {
          await page.keyboard.press(key);
          assert(await modal.evaluate(element => element.contains(document.activeElement)));
        }
        await page.keyboard.press('Escape');
        assert(!await modal.isVisible());
        assert(await netflix.evaluate(element => element === document.activeElement));
        await search.fill('não existe 123');
        assert.match(await page.locator('#subscription-catalog').innerText(), /Nenhuma assinatura encontrada/);
        await search.fill('');
        if (screenshots && width === 360) {
          await search.blur();
          await page.screenshot({ path: path.join(screenshots, `katto-subscriptions-${theme}.png`) });
        }
      }
    }

    await page.goto(url('Gráficos', 'dark'));
    await page.evaluate(() => {
      const key = 'katto-preview-v7';
      const data = JSON.parse(localStorage.getItem(key) || '{}');
      data.custom = { 1: [{ id: 'qa-small', name: 'Gasto mínimo de teste', kind: 'expense', amount: 1,
        date: '2026-11-10', category: 'other', paid: true }] };
      localStorage.setItem(key, JSON.stringify(data));
    });
    await page.reload();
    const tinySegment = page.locator('[data-chart-category="other"]');
    if (parseFloat(await tinySegment.getAttribute('stroke-dasharray')) <= 0) {
      issues.push('Segmento de R$ 0,01 perdeu todo o comprimento por causa da lacuna fixa');
    }
    assert.match(await page.locator('button[data-segment="other"]').innerText(), /0,01/);

    await page.goto(url('Extrato', 'dark'));
    assert.equal(await page.locator('[data-entry="subscription"] img').getAttribute('src'), 'assets/brands/netflix.svg');
    assert.equal(await page.locator('[data-entry="market"] img').count(), 0);
    const icons = await page.evaluate(() => {
      const parser = new DOMParser();
      return window.KattoIcons.names.map(name => {
        const icon = parser.parseFromString(window.KattoIcons.svg(name), 'image/svg+xml').documentElement;
        return [name, icon.getAttribute('viewBox'), icon.getAttribute('stroke'),
          icon.getAttribute('stroke-width'), !!icon.children.length];
      });
    });
    const manifest = await (await page.request.get(new URL('assets/keyline/manifest.json', page.url()).href)).json();
    assert.deepEqual(icons.map(([name]) => name).sort(), Object.keys(manifest.mapping).sort());
    for (const [name, grid, stroke, weight, draws] of icons) {
      assert.deepEqual([grid, stroke, weight, draws], ['0 0 24 24', 'currentColor', '2', true], name);
    }
    assert.deepEqual(network, []);
    assert.deepEqual(issues, []);
    console.log('PASS: seis categorias, legenda, teclado, catálogo, Netflix, ícones do manifesto e rede local.');
  } finally {
    await browser.close();
  }
})().catch(error => {
  console.error(error);
  process.exitCode = 1;
});
