const {chromium}=require(process.env.KATTO_PLAYWRIGHT_MODULE || 'playwright');
const assert=require('node:assert/strict');
const {auditPalette,auditTextContrast,auditDialogFooter}=require('./audit-palette.cjs');
const fs=require('node:fs');
const path=require('node:path');
const project=path.resolve(__dirname,'..');
const url='file://'+path.join(project,'preview','index.html');
const out=process.env.KATTO_QA_OUTPUT || path.join(project,'build','preview-v3-qa');
fs.mkdirSync(out,{recursive:true});
const report={checks:[],errors:[],network:[],viewports:[],palette:[],contrast:[]};
const paletteHex=['#04704e','#fff3c3','#dee9e3','#032f32'];
const pass=name=>{report.checks.push(name);console.log('PASS '+name);};
(async()=>{
 const browser=await chromium.launch({headless:true,args:['--no-sandbox']});
 const context=await browser.newContext({viewport:{width:1440,height:1080},reducedMotion:'reduce'});
 const page=await context.newPage();
 page.on('pageerror',e=>report.errors.push(e.message));
 page.on('request',r=>{if(/^https?:/.test(r.url()))report.network.push(r.url());});
 const nav=async name=>{
  if(name==='Gráficos') {await page.locator('[data-page="Resumo"]:visible').first().click();await page.locator('[data-page="Gráficos"]:visible').first().click();return;}
  if(name==='Open Finance') {await nav('Dados e privacidade');await page.locator('[data-page="Open Finance"]:visible').first().click();return;}
  const direct=page.locator(`[data-page="${name}"]:visible`).first();
  if(await direct.count())await direct.click();
  else {await page.locator('.bottom-nav [data-page="Planejar"]').click();await page.locator(`[data-page="${name}"]:visible`).first().click();}
 };
 const saved=()=>page.evaluate(()=>JSON.parse(localStorage.getItem('katto-preview-v3')||'{}'));
 const audit=async name=>{
  const palette=await auditPalette(page),contrast=await auditTextContrast(page);
  report.palette.push({name,...palette});report.contrast.push({name,...contrast});
  assert.equal(palette.violationCount,0,`${name}: cores fora da paleta ${JSON.stringify(palette.violations.slice(0,8))}`);
  assert.equal(contrast.failures.length,0,`${name}: contraste insuficiente ${JSON.stringify(contrast.failures.slice(0,8))}`);
 };
 const capture=async name=>{
  await page.evaluate(()=>document.fonts.ready);
  await page.locator('#toast').waitFor({state:'hidden',timeout:5000});
  await page.screenshot({path:out+'/v3-preview-'+name+'.png',fullPage:true});
 };
 const checkFooter=async name=>{
  const result=await auditDialogFooter(page);
  assert(result.present&&result.buttonVisible,`${name}: ação principal fora do diálogo visível`);
  assert(result.fields.every(field=>field.visible&&field.uncovered),`${name}: campo coberto ${JSON.stringify(result.fields.filter(field=>!field.visible||!field.uncovered))}`);
  return result;
 };
 try {
  await page.goto(url);await page.evaluate(()=>localStorage.clear());await page.reload();
  await page.evaluate(()=>document.fonts.ready);
  assert.match(await page.locator('#app-header').textContent(),/Katto/);pass('file:// abre sem dependências de rede');
  const fonts=await page.evaluate(()=>({family:getComputedStyle(document.body).fontFamily,loaded:[...document.fonts].filter(f=>f.family.replace(/[\"']/g,'')==='Satoshi'&&f.status==='loaded').length}));
  assert.match(fonts.family,/Satoshi/);assert(fonts.loaded>0,'Satoshi precisa carregar a fonte local, sem depender de fallback');pass('Satoshi local carregada');
  await audit('Resumo claro');await capture('desktop');
  await nav('Categorias');await page.locator('[data-edit-category="food"]').click();
  await checkFooter('Editor de categoria');
  await page.locator('#category-form [name="name"]').fill('Mercado da casa');
  await page.locator('#category-form [name="group"]').selectOption('everyday');
  await page.locator('[data-category-icon="home"]').click();
  const categoryColors=await page.locator('[data-category-color]').evaluateAll(es=>es.map(e=>e.dataset.categoryColor.toLowerCase()));
  assert(categoryColors.length>=4&&categoryColors.every(c=>paletteHex.includes(c)));await audit('Editor de categoria claro');
  await page.locator('#category-form button[type="submit"]').click();
  assert.equal((await saved()).categories.find(x=>x.id==='food').name,'Mercado da casa');
  await page.reload();await nav('Categorias');assert.match(await page.locator('#screen').textContent(),/Mercado da casa/);pass('categoria editada preserva ID e persiste após recarregar');
  await page.locator('[data-edit-category="food"]').click();await page.keyboard.press('Escape');
  assert.equal(await page.locator('#editor').evaluate(x=>x.open),false);
  assert.equal(await page.evaluate(()=>document.activeElement.dataset.editCategory),'food');pass('Escape fecha editor e devolve foco');
  await page.locator('[data-category-view="select"]').click();
  const foodSelection=page.locator('[data-category-toggle="food"]');
  assert.equal(await foodSelection.getAttribute('aria-pressed'),'true');
  await foodSelection.focus();await page.keyboard.press('Space');
  assert.equal(await page.locator('[data-category-toggle="food"]').getAttribute('aria-pressed'),'false');
  assert((await saved()).excludedCategories.includes('food'));await audit('Grade de seleção com categoria desmarcada');
  await nav('Extrato');assert.equal(await page.locator('[data-entry="market"]').count(),1,'desmarcar categoria preserva o histórico');
  await page.locator('[data-action="new-entry"]:visible').click();
  assert.equal(await page.locator('#entry-form [name="category"] option[value="food"]').count(),0);
  await page.keyboard.press('Escape');await page.reload();await nav('Categorias');
  await page.locator('[data-category-view="select"]').click();
  assert.equal(await page.locator('[data-category-toggle="food"]').getAttribute('aria-pressed'),'false');
  await page.locator('[data-category-toggle="food"]').click();await page.locator('[data-action="finish-categories"]').click();
  pass('seleção por teclado persiste, filtra novos lançamentos e preserva histórico');
  await page.locator('[data-category-view="select"]').click();
  const selectionIds=await page.locator('[data-category-toggle]').evaluateAll(es=>es.map(e=>e.dataset.categoryToggle));
  for(const id of selectionIds.slice(1))await page.locator(`[data-category-toggle="${id}"]`).click();
  await page.locator(`[data-category-toggle="${selectionIds[0]}"]`).click();
  assert.equal(await page.locator(`[data-category-toggle="${selectionIds[0]}"]`).getAttribute('aria-pressed'),'true');
  assert.match(await page.locator('#toast').textContent(),/Mantenha ao menos uma categoria/);
  assert.equal((await saved()).excludedCategories.length,selectionIds.length-1);
  await nav('Extrato');await page.locator('[data-action="new-entry"]:visible').click();
  assert.equal(await page.locator('#entry-form [name="category"] option').count(),1);
  assert.equal(await page.locator('#entry-form [name="category"]').inputValue(),selectionIds[0]);
  assert.equal(await page.locator('#entry-form [name="category"]').evaluate(el=>el.required),true);
  await page.keyboard.press('Escape');await nav('Categorias');await page.locator('[data-category-view="select"]').click();
  for(const id of selectionIds.slice(1))await page.locator(`[data-category-toggle="${id}"]`).click();
  await page.locator('[data-action="finish-categories"]').click();
  pass('última categoria permanece selecionada e impede seletor vazio em novo lançamento');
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
  await checkFooter('Editor de cartão');
  const templates=await page.locator('[data-card-color]').evaluateAll(es=>es.map(e=>e.dataset.cardColor.toLowerCase()));
  assert(templates.length>=4&&templates.every(c=>paletteHex.includes(c)));await audit('Editor de cartão claro');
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
  await checkFooter('Novo lançamento');
  await page.locator('#entry-form [name="name"]').fill('Despesa grande de teste');
  await page.locator('#entry-form [name="amount"]').fill('50000,00');
  await page.locator('#entry-form button[type="submit"]').click();await nav('Gráficos');
  const negative=await page.locator('.comparison .bar-col').nth(2).locator('.bar-fill').evaluate(el=>({top:el.style.top,bottom:el.style.bottom,height:el.style.height}));
  assert(negative.top && !negative.bottom);assert(parseFloat(negative.height)>0);pass('previsão negativa fica abaixo do eixo zero');
  await page.evaluate(()=>localStorage.clear());await page.reload();
  const lightBackground=await page.locator('body').evaluate(el=>getComputedStyle(el).backgroundColor);
  await page.locator('[data-action="theme"]:visible').first().click();assert.equal(await page.locator('body').getAttribute('data-theme'),'dark');
  assert.notEqual(await page.locator('body').evaluate(el=>getComputedStyle(el).backgroundColor),lightBackground);
  await audit('Resumo escuro');await capture('dark');pass('tema escuro aplicado dentro da paleta');
  await page.locator('[data-action="theme"]:visible').first().click();await page.locator('[data-action="hide"]:visible').click();
  assert.match(await page.locator('.balance-value').textContent(),/••/);await nav('Gráficos');
  assert(!(await page.locator('.comparison').getAttribute('aria-label')).includes('R$'));pass('ocultar valores inclui descrição acessível do gráfico');
  await page.evaluate(()=>localStorage.clear());await page.reload();
  // Legacy or malformed stored colors cannot reintroduce the previous palette.
  await nav('Categorias');await page.locator('[data-edit-category="food"]').click();
  await page.locator('#category-form button[type="submit"]').click();
  const stored=await saved();
  await page.evaluate(stored=>{
   const legacy={...stored,categories:stored.categories.map(c=>({...c,color:'#ff00ff'})),card:{...stored.card,color:'#0000ff'}};
   localStorage.setItem('katto-preview-v2',JSON.stringify(legacy));
   localStorage.setItem('katto-preview-v3',JSON.stringify(legacy));
  },stored);
  await page.reload();await nav('Categorias');await audit('Cores antigas normalizadas nas categorias');
  await nav('Cartões');await audit('Cor antiga normalizada no cartão');
  pass('estado persistido com cores antigas não recupera cores fora da paleta');
  await page.evaluate(()=>localStorage.clear());await page.reload();
  const surfaces=['Resumo','Extrato','Agenda','Planejar','Cartões','Categorias','Editar resumo','Gráficos','Cofrinhos','Investimentos','Recorrências','Assinaturas','Dados e privacidade','Open Finance'];
  for(const theme of ['light','dark']) {
   if((await page.locator('body').getAttribute('data-theme'))!==theme)await page.locator('[data-action="theme"]:visible').first().click();
   for(const name of surfaces){await nav(name);await audit(name+' '+theme);}
   await nav('Categorias');await page.locator('[data-category-view="select"]').click();await audit('Grade de seleção '+theme);await page.locator('[data-action="finish-categories"]').click();
   await page.locator('[data-edit-category="food"]').click();await audit('Editor categoria '+theme);await page.keyboard.press('Escape');
   await nav('Cartões');await page.locator('[data-action="edit-card"]').click();await audit('Editor cartão '+theme);await page.keyboard.press('Escape');
  }
  pass('paleta e contraste verificados nas 14 telas e editores, nos dois temas');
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
  await capture('mobile');
  await nav('Categorias');await capture('categories');
  await page.locator('[data-edit-category="food"]').click();await capture('category-editor');await page.keyboard.press('Escape');
  await page.locator('[data-category-view="select"]').click();await capture('category-selection');await page.locator('[data-action="finish-categories"]').click();
  await nav('Cartões');await capture('cards');
  await page.locator('[data-action="edit-card"]').click();await capture('card-editor');await page.keyboard.press('Escape');
  await nav('Editar resumo');await capture('reorder');
  await nav('Gráficos');await capture('graphs');
  await nav('Agenda');await capture('calendar');
  await page.setViewportSize({width:1440,height:1080});await nav('Resumo');await capture('desktop');
  assert.equal(report.errors.length,0);assert.equal(report.network.length,0);pass('nenhum erro JavaScript ou chamada de rede');
  const boardPage=await context.newPage();
  const boardUrl=process.env.KATTO_QA_BOARD_URL || new URL('board.html',url).href;
  const boardOrigin=new URL(boardUrl).origin;
  const boardErrors=[],externalRequests=[];
  boardPage.on('pageerror',error=>boardErrors.push(error.message));
  boardPage.on('request',request=>{if(/^https?:/.test(request.url())&&new URL(request.url()).origin!==boardOrigin)externalRequests.push(request.url());});
  await boardPage.setViewportSize({width:1440,height:1180});
  await boardPage.goto(boardUrl);
  assert.deepEqual(await boardPage.locator('article h2').allTextContents(),['Resumo','Categorias','Cartões','Gráficos','Editar resumo','Agenda']);
  const expectedTitles=['Katto','Categorias','Cartões','Gráficos','Editar resumo','Agenda'];
  await boardPage.locator('iframe').last().waitFor();
  const boardFrames=[];
  for(let i=0;i<6;i++){
   const frame=boardPage.frameLocator('iframe').nth(i);
   await frame.locator('#app-header .app-title').waitFor();
   assert.equal((await frame.locator('#app-header .app-title').textContent()).trim(),expectedTitles[i]);
   const element=await boardPage.locator('iframe').nth(i).elementHandle(),content=await element.contentFrame();
   await content.evaluate(()=>document.fonts.ready);
   const fontLoaded=await content.evaluate(()=>[...document.fonts].some(f=>f.family.replace(/[\"']/g,'')==='Satoshi'&&f.status==='loaded'));
   assert(fontLoaded,`Satoshi não carregada no frame ${expectedTitles[i]}`);
   boardFrames.push(content);
  }
  assert.equal(await boardPage.frameLocator('iframe').nth(1).locator('[data-category-view="select"]').getAttribute('aria-pressed'),'true');
  const boardSizes=[];
  for(const width of [320,768,1440]){
   await boardPage.setViewportSize({width,height:1180});
   const outer=await boardPage.evaluate(()=>document.documentElement.scrollWidth);
   assert(outer<=width+1,`Galeria em ${width}: overflow externo`);
   for(let i=0;i<boardFrames.length;i++){
    const size=await boardFrames[i].evaluate(()=>({viewport:innerWidth,outer:document.documentElement.scrollWidth,screen:document.querySelector('#screen').clientWidth,content:document.querySelector('#screen').scrollWidth}));
    assert(size.outer<=size.viewport+1,`${expectedTitles[i]} da galeria em ${width}: overflow externo`);
    assert(size.content<=size.screen+1,`${expectedTitles[i]} da galeria em ${width}: overflow interno`);
   }
   boardSizes.push({width,frames:6,overflow:false});
  }
  await boardPage.setViewportSize({width:320,height:1180});
  const firstFrame=boardPage.frameLocator('iframe').first();
  assert.equal(await firstFrame.locator('.bottom-nav .nav-item:visible').count(),4);
  await firstFrame.locator('.bottom-nav [data-page="Planejar"]').click();
  assert.equal((await firstFrame.locator('.app-title').textContent()).trim(),'Planejar');
  await firstFrame.locator('.bottom-nav [data-page="Resumo"]').click();
  await boardPage.setViewportSize({width:1440,height:1180});
  await boardPage.evaluate(()=>document.fonts.ready);
  assert.equal(await firstFrame.locator('#fab').isVisible(),false,'galeria Resumo não deve cobrir Ver tudo com o botão flutuante');
  const viewAll=firstFrame.getByRole('button',{name:'Ver tudo',exact:true});
  assert(await viewAll.evaluate(el=>{const r=el.getBoundingClientRect(),hit=document.elementFromPoint(r.left+r.width/2,r.top+r.height/2);return hit===el||el.contains(hit);}), 'Ver tudo deve receber clique sem sobreposição na galeria');
  await nav('Resumo');assert.equal(await page.locator('#fab').isVisible(),true,'Resumo individual mantém Adicionar lançamento');
  assert.equal(boardErrors.length,0);assert.equal(externalRequests.length,0);
  await boardPage.screenshot({path:out+'/v3-preview-board.png',fullPage:false});
  await boardPage.screenshot({path:out+'/v3-preview-board-full.png',fullPage:true});
  report.board={frames:6,titles:expectedTitles,viewports:boardSizes,mobileNavigation:true,localFonts:true,errors:boardErrors,externalRequests};
  await boardPage.close();
  pass('galeria com seis rotas corretas, Satoshi local, menu móvel e sem overflow em 320,768,1440px');
  report.status='passed';
  fs.rmSync(out+'/v3-preview-qa-failure.png',{force:true});
 }catch(e){report.status='failed';report.failure=e.message;await page.screenshot({path:out+'/v3-preview-qa-failure.png',fullPage:true});throw e;}
 finally{fs.writeFileSync(out+'/v3-preview-qa.json',JSON.stringify(report,null,2));await browser.close();}
})().catch(e=>{console.error(e.message);process.exitCode=1;});
