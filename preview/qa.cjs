const {chromium}=require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');
const assert=require('node:assert/strict');
const fs=require('node:fs');
const path=require('node:path');
const project=path.resolve(__dirname,'..');
const url='file://'+path.join(project,'preview','index.html');
const out=process.env.KATTO_QA_OUTPUT || path.join(project,'build','preview-qa');
fs.mkdirSync(out,{recursive:true});
const report={checks:[],errors:[],network:[],viewports:[]};
const pass=name=>{report.checks.push(name);console.log('PASS '+name);};
(async()=>{
 const browser=await chromium.launch({headless:true,args:['--no-sandbox']});
 const context=await browser.newContext({viewport:{width:1440,height:1080},reducedMotion:'reduce'});
 const page=await context.newPage();
 page.on('pageerror',e=>report.errors.push(e.message));
 page.on('request',r=>{if(/^https?:/.test(r.url()))report.network.push(r.url());});
 const nav=async name=>{
  if(name==='Gráficos') {await page.locator('[data-page="Resumo"]:visible').first().click();await page.locator('[data-page="Gráficos"]:visible').first().click();return;}
  const direct=page.locator(`[data-page="${name}"]:visible`).first();
  if(await direct.count())await direct.click();
  else {await page.locator('.bottom-nav [data-page="Planejar"]').click();await page.locator(`[data-page="${name}"]:visible`).first().click();}
 };
 const saved=()=>page.evaluate(()=>JSON.parse(localStorage.getItem('katto-preview-v2')||'{}'));
 try {
  await page.goto(url);await page.evaluate(()=>localStorage.clear());await page.reload();
  assert.match(await page.locator('#app-header').textContent(),/Katto/);pass('file:// abre sem dependências de rede');
  await page.screenshot({path:out+'/v2-preview-desktop.png',fullPage:true});
  await nav('Categorias');await page.locator('[data-edit-category="food"]').click();
  await page.locator('#category-form [name="name"]').fill('Mercado da casa');
  await page.locator('#category-form [name="group"]').selectOption('everyday');
  await page.locator('[data-category-icon="home"]').click();
  await page.locator('#category-form button[type="submit"]').click();
  assert.equal((await saved()).categories.find(x=>x.id==='food').name,'Mercado da casa');
  await page.reload();await nav('Categorias');assert.match(await page.locator('#screen').textContent(),/Mercado da casa/);pass('categoria editada preserva ID e persiste após recarregar');
  await page.locator('[data-edit-category="food"]').click();await page.keyboard.press('Escape');
  assert.equal(await page.locator('#editor').evaluate(x=>x.open),false);
  assert.equal(await page.evaluate(()=>document.activeElement.dataset.editCategory),'food');pass('Escape fecha editor e devolve foco');
  await nav('Editar resumo');assert.equal(await page.locator('#fab').isVisible(),false);await page.locator('[data-move="accounts"][data-direction="-1"]').click();
  assert.equal((await saved()).order[0],'accounts');
  await page.locator('[data-widget="upcoming"]').uncheck();
  assert((await saved()).hidden.includes('upcoming'));await page.reload();
  assert.equal((await saved()).order[0],'accounts');pass('ordem e visibilidade do resumo persistem');
  await nav('Editar resumo');
  const handle=page.locator('[data-drag="accounts"]');
  const target=page.locator('[data-reorder-id="categories"]');
  const h=await handle.boundingBox(),t=await target.boundingBox();
  await page.mouse.move(h.x+h.width/2,h.y+h.height/2);await page.mouse.down();
  await page.mouse.move(t.x+t.width/2,t.y+t.height/2,{steps:12});await page.mouse.up();
  assert.notEqual((await saved()).order[0],'accounts');pass('alça permite arrastar blocos com Pointer Events');
  await nav('Cartões');await page.locator('[data-action="edit-card"]').click();
  const cardChoice=page.locator('[data-card-color]').nth(1);const chosen=await cardChoice.getAttribute('data-card-color');
  await cardChoice.click();await page.locator('#card-form [name="name"]').fill('Cartão de testes');
  await page.locator('#card-form button[type="submit"]').click();assert.equal((await saved()).card.color,chosen);pass('modelo e nome do cartão são salvos');
  await nav('Gráficos');await page.locator('circle[data-segment="home"]').focus();await page.keyboard.press('Enter');assert.match(await page.locator('.donut-wrap').first().textContent(),/Moradia/);await page.locator('button[data-segment="food"]').first().click();
  assert.match(await page.locator('.donut-wrap').first().textContent(),/Mercado da casa/);pass('seleção de categoria atualiza o centro do gráfico');
  const beforeMonth=await page.locator('.comparison-labels').textContent();
  await page.locator('[data-action="month-prev"]').click();
  assert.notEqual(await page.locator('.comparison-labels').textContent(),beforeMonth);pass('mudar mês atualiza os valores do cenário');
  await nav('Extrato');await page.locator('#ledger-search').fill('Salário');
  assert.equal(await page.locator('#ledger-list .transaction').count(),1);pass('busca filtra o extrato');
  await page.locator('[data-action="new-entry"]:visible').click();
  await page.locator('#entry-form [name="name"]').fill('Despesa grande de teste');
  await page.locator('#entry-form [name="amount"]').fill('50000,00');
  await page.locator('#entry-form button[type="submit"]').click();await nav('Gráficos');
  const negative=await page.locator('.comparison .bar-col').nth(2).locator('.bar-fill').evaluate(el=>({top:el.style.top,bottom:el.style.bottom,height:el.style.height}));
  assert(negative.top && !negative.bottom);assert(parseFloat(negative.height)>0);pass('previsão negativa fica abaixo do eixo zero');
  await page.evaluate(()=>localStorage.clear());await page.reload();
  await page.locator('[data-action="theme"]:visible').first().click();assert.equal(await page.locator('body').getAttribute('data-theme'),'dark');const theme=await page.locator('body').evaluate(el=>({color:getComputedStyle(el).color,background:getComputedStyle(el).backgroundColor}));assert.equal(theme.color,'rgb(237, 242, 236)');assert.equal(theme.background,'rgb(18, 27, 22)');
  await page.screenshot({path:out+'/v2-preview-dark.png',fullPage:true});pass('tema escuro aplicado');
  await page.locator('[data-action="theme"]:visible').first().click();await page.locator('[data-action="hide"]:visible').click();
  assert.match(await page.locator('.balance-value').textContent(),/••/);await nav('Gráficos');
  assert(!(await page.locator('.comparison').getAttribute('aria-label')).includes('R$'));pass('ocultar valores inclui descrição acessível do gráfico');
  await page.evaluate(()=>localStorage.clear());await page.reload();
  for(const width of [320,390,768,1440]) {
   await page.setViewportSize({width,height:width===1440?1080:900});
   for(const name of ['Resumo','Extrato','Agenda','Planejar','Cartões','Categorias','Editar resumo']) {
    await nav(name);
    const sizes=await page.evaluate(()=>({viewport:innerWidth,outer:document.documentElement.scrollWidth,screen:document.querySelector('#screen').clientWidth,content:document.querySelector('#screen').scrollWidth}));
    assert(sizes.outer<=width+1,`${name} em ${width}: overflow externo`);
    assert(sizes.content<=sizes.screen+1,`${name} em ${width}: overflow no app`);
   }
   report.viewports.push({width,pages:7,overflow:false});
  }
  pass('sete telas sem overflow horizontal em 320,390,768,1440px');
  await page.setViewportSize({width:390,height:844});await nav('Resumo');
  await page.screenshot({path:out+'/v2-preview-mobile.png',fullPage:true});
  await nav('Categorias');await page.screenshot({path:out+'/v2-preview-categories.png',fullPage:true});
  await page.locator('[data-edit-category="food"]').click();await page.screenshot({path:out+'/v2-preview-category-editor.png',fullPage:true});await page.keyboard.press('Escape');
  await nav('Cartões');await page.screenshot({path:out+'/v2-preview-cards.png',fullPage:true});
  await page.locator('[data-action="edit-card"]').click();await page.screenshot({path:out+'/v2-preview-card-editor.png',fullPage:true});await page.keyboard.press('Escape');
  await nav('Editar resumo');await page.screenshot({path:out+'/v2-preview-reorder.png',fullPage:true});
  assert.equal(report.errors.length,0);assert.equal(report.network.length,0);pass('nenhum erro JavaScript ou chamada de rede');
  report.status='passed';
 }catch(e){report.status='failed';report.failure=e.message;await page.screenshot({path:out+'/v2-preview-qa-failure.png',fullPage:true});throw e;}
 finally{fs.writeFileSync(out+'/v2-preview-qa.json',JSON.stringify(report,null,2));await browser.close();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
