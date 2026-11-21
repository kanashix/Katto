const assert=require('node:assert/strict');
const {chromium}=require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');
const {pathToFileURL}=require('node:url');
const path=require('node:path');
(async()=>{
  const browser=await chromium.launch({headless:true,args:['--no-sandbox']});
  const page=await browser.newPage({viewport:{width:390,height:844},reducedMotion:'reduce'});
  const errors=[];page.on('pageerror',error=>errors.push(error.message));
  const url=pathToFileURL(path.join(__dirname,'index.html')).href;
  await page.goto(url);await page.evaluate(()=>localStorage.removeItem('katto-preview-v6'));await page.reload();
  assert.equal(await page.locator('.balance-value').count(),1);
  for(const screen of ['Extrato','Agenda','Planejar']){
    await page.locator(`.bottom-nav [data-page="${screen}"]`).click();
    assert.equal(await page.locator('.app-title').textContent(),screen);
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
  }
  await page.locator('.bottom-nav [data-page="Extrato"]').click();
  await page.selectOption('#origin-filter','Bancários');
  assert.match(await page.locator('.list-count').textContent(),/2 lançamentos/);
  await page.locator('[data-entry="market"]').click();
  await page.selectOption('[name="bank-category"]','transport');
  await page.locator('#bank-category-form button[type="submit"]').click();
  await page.reload();await page.locator('.bottom-nav [data-page="Extrato"]').click();
  await page.locator('[data-entry="market"]').click();
  assert.equal(await page.locator('[name="bank-category"]').inputValue(),'transport');
  const focus=page.locator('dialog button:visible:not([disabled]),dialog input:visible:not([disabled]),dialog select:visible:not([disabled]),dialog a[href]:visible');
  const count=await focus.count();assert(count>1);
  await focus.last().focus();await page.keyboard.press('Tab');assert.equal(await focus.first().evaluate(el=>el===document.activeElement),true);
  await page.keyboard.press('Shift+Tab');assert.equal(await focus.last().evaluate(el=>el===document.activeElement),true);
  await page.keyboard.press('Escape');assert.equal(await page.locator('dialog').isVisible(),false);
  await page.locator('.bottom-nav [data-page="Planejar"]').click();
  await page.locator('#screen [data-page="Dados e privacidade"]').click();
  await page.locator('#screen [data-page="Open Finance"]').click();
  await page.locator('#screen [data-page="Entrar"]').click();
  assert.equal(await page.locator('#login-demo').count(),1);
  await page.setViewportSize({width:1440,height:1000});
  await page.selectOption('#theme-select','dark');assert.equal(await page.locator('body').getAttribute('data-theme'),'dark');
  await page.selectOption('#theme-select','light');assert.equal(await page.locator('body').getAttribute('data-theme'),'light');
  await page.selectOption('#theme-select','system');
  await page.setViewportSize({width:320,height:700});assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
  await page.setViewportSize({width:360,height:800});
  for(const screen of ['Resumo','Extrato','Agenda','Planejar','Cartões','Categorias','Editar resumo','Open Finance','Entrar']) {
    await page.goto(url+'?screen='+encodeURIComponent(screen));
    if(screen==='Categorias') await page.locator('[data-action="toggle-reorder"]').click();
    const small=await page.evaluate(()=>[...document.querySelectorAll('button:not([disabled]),input,select')].filter(el=>{
      const rect=el.getBoundingClientRect();return rect.width>0&&rect.height>0&&getComputedStyle(el).visibility!=='hidden'&&(rect.width<44||rect.height<44);
    }).map(el=>el.getAttribute('aria-label')||el.textContent||el.type));
    assert.deepEqual(small,[],`Alvos menores que 44px em ${screen}: ${small.join(', ')}`);
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth>innerWidth),false);
  }
  await page.goto(url+'?screen=Extrato');await page.locator('[data-entry="market"]').click();
  const smallDialog=await page.evaluate(()=>[...document.querySelectorAll('dialog button:not([disabled]),dialog input,dialog select')].filter(el=>{
    const rect=el.getBoundingClientRect();return rect.width>0&&rect.height>0&&(rect.width<44||rect.height<44);
  }).length);
  assert.equal(smallDialog,0);
  assert.deepEqual(errors,[]);await browser.close();console.log('Katto v6: temas, navegação, filtros, categoria persistida, diálogo e responsividade aprovados.');
})().catch(error=>{console.error(error);process.exitCode=1});
