// Inspect computed paint, including SVG, pseudo-elements and component states.
// Anti-aliasing and alpha blending are rasterization, not extra authored colors.
async function auditPalette(page) {
  return page.evaluate(() => {
    const palette = [[4,112,78], [255,243,195], [222,233,227], [3,47,50]];
    const violations = [];
    const colors = new Set();
    let inspected = 0;
    const parse = value => {
      if (!value || ['none', 'transparent', 'normal'].includes(value)) return null;
      const srgb=value.match(/^color\(srgb\s+([^)]+)\)$/);
      const match = value.match(/^rgba?\(([^)]+)\)$/);
      if (!match && !srgb) return null;
      const numbers = (match||srgb)[1].split(/[\s,/]+/).map(Number);
      if(srgb)for(let i=0;i<3;i++)numbers[i]*=255;
      return {rgb:numbers.slice(0,3), alpha:numbers[3] ?? 1};
    };
    const describe = el => el.id ? '#'+el.id : el.tagName.toLowerCase()+
      (typeof el.className==='string' && el.className ? '.'+el.className.trim().split(/\s+/).join('.') : '');
    const check = (el, property, value, suffix='') => {
      const parsed = parse(value);
      if (!parsed || parsed.alpha===0) return;
      colors.add(parsed.rgb.join(','));
      if (!palette.some(rgb=>rgb.every((n,i)=>Math.abs(n-parsed.rgb[i])<.6))) {
        violations.push({element:describe(el)+suffix,property,value});
      }
    };
    const checkEmbedded = (el, property, value, suffix) => {
      for (const color of value.match(/rgba?\([^)]+\)|color\(srgb\s+[^)]+\)/g) || []) check(el,property,color,suffix);
    };
    const inspect = (el, css, suffix='', text=false) => {
      check(el,'background-color',css.backgroundColor,suffix);
      if (text) check(el,'color',css.color,suffix);
      for (const side of ['Top','Right','Bottom','Left']) {
        if (parseFloat(css['border'+side+'Width'])>0 && !['none','hidden'].includes(css['border'+side+'Style'])) {
          check(el,'border-'+side.toLowerCase()+'-color',css['border'+side+'Color'],suffix);
        }
      }
      if (parseFloat(css.outlineWidth)>0 && css.outlineStyle!=='none') check(el,'outline-color',css.outlineColor,suffix);
      for (const property of ['backgroundImage','boxShadow','textShadow','filter']) checkEmbedded(el,property,css[property],suffix);
      if (el.matches('input,textarea')) check(el,'caret-color',css.caretColor,suffix);
    };
    for (const el of document.querySelectorAll('body *')) {
      const css=getComputedStyle(el);
      const inDefs=!!el.closest('svg defs');
      if ((!el.getClientRects().length && !inDefs) || css.display==='none' || css.visibility==='hidden' || css.opacity==='0') continue;
      inspected++;
      const hasText=[...el.childNodes].some(n=>n.nodeType===Node.TEXT_NODE && n.textContent.trim());
      inspect(el,css,'',hasText || el.matches('input:not([type="checkbox"]):not([type="radio"]):not([type="range"]):not([type="color"]),select,textarea'));
      for (const pseudo of ['::before','::after',...(el.matches('dialog[open]')?['::backdrop']:[])]) {
        const computed=getComputedStyle(el,pseudo);
        if ((pseudo==='::backdrop' || (computed.content && !['none','normal'].includes(computed.content))) && computed.display!=='none') {
          const hasPseudoText=!['none','normal','""',"''"].includes(computed.content);
          inspect(el,computed,pseudo,hasPseudoText);
        }
      }
      if (el.matches('svg path,svg circle,svg rect,svg ellipse,svg polygon,svg polyline,svg text,svg tspan')) {
        // Independent horizontal/vertical path segments enclose no fillable area;
        // the SVG default black fill is therefore not painted on a chart grid.
        const emptyPathFill=el.matches('path') && /^(?:M[-\d.]+[ ,]+[-\d.]+(?:H[-\d.]+|V[-\d.]+)\s*)+$/i.test(el.getAttribute('d')||'');
        if(!emptyPathFill)check(el,'fill',css.fill);
        if (parseFloat(css.strokeWidth)>0) check(el,'stroke',css.stroke);
      } else if (el.matches('svg line') && parseFloat(css.strokeWidth)>0) check(el,'stroke',css.stroke);
    }
    inspect(document.body,getComputedStyle(document.body),'',false);
    const unique=[...new Map(violations.map(x=>[JSON.stringify(x),x])).values()];
    return {inspected,colors:[...colors],violations:unique.slice(0,50),violationCount:unique.length};
  });
}

async function auditTextContrast(page) {
  return page.evaluate(() => {
    const parse=value=>{
      const match=value.match(/^rgba?\(([^)]+)\)$/);
      if(!match)return null;
      const numbers=match[1].split(/[\s,/]+/).map(Number);
      return [...numbers.slice(0,3),numbers[3]??1];
    };
    const over=(fg,bg)=>{const alpha=fg[3]+bg[3]*(1-fg[3]);return [0,1,2].map(i=>(fg[i]*fg[3]+bg[i]*bg[3]*(1-fg[3]))/(alpha||1)).concat(alpha);};
    const luminance=c=>c.slice(0,3).map(v=>v/255).map(v=>v<=.04045?v/12.92:((v+.055)/1.055)**2.4).reduce((n,v,i)=>n+v*[.2126,.7152,.0722][i],0);
    const background=el=>{
      const chain=[];
      for(let n=el;n;n=n.parentElement)chain.push(n);
      let result=[255,243,195,1];
      for(const n of chain.reverse()){const color=parse(getComputedStyle(n).backgroundColor);if(color)result=over(color,result);}
      return result;
    };
    const selectors=['.app-title','.balance-block p','.balance-value','.projection span','.projection strong','.section-head h2','.body-copy','.transaction-name','.transaction-detail','.transaction-amount','.nav-item','.text-btn','.button','.field','.wallet-name','.wallet-micro','.wallet-bottom small','.wallet-bottom strong','.legend-row','.comparison-labels strong','.comparison-labels span','.pill','.subtle-badge','.calendar-hint','.chart-note','.preview-note','.aside-nav button','.category-tile','.category-view-tabs button','.category-selection h2','.template'];
    const failures=[];
    let inspected=0;
    for(const el of document.querySelectorAll(selectors.join(','))){
      const css=getComputedStyle(el);
      if(!el.getClientRects().length || css.visibility==='hidden' || css.opacity==='0' || el.closest('[disabled]') || !el.textContent.trim())continue;
      // An element's own opacity intentionally changes rasterized contrast; disabled
      // controls are excluded. Active text is checked against its actual surface.
      const fg=parse(css.color);if(!fg)continue;
      const bg=background(el),ink=over(fg,bg),l1=luminance(ink),l2=luminance(bg),ratio=(Math.max(l1,l2)+.05)/(Math.min(l1,l2)+.05);
      const large=parseFloat(css.fontSize)>=24 || (parseFloat(css.fontSize)>=18.66 && parseInt(css.fontWeight,10)>=700);
      const minimum=large?3:4.5;
      inspected++;
      if(ratio+.015<minimum)failures.push({element:el.className,text:el.textContent.trim().slice(0,70),ratio:Number(ratio.toFixed(2)),minimum,color:css.color,background:bg});
    }
    return {inspected,failures};
  });
}

async function auditDialogFooter(page) {
  return page.evaluate(async()=>{
    const dialog=document.querySelector('dialog[open]');
    const form=dialog?.querySelector('form');
    const footer=form?.querySelector('.form-submit');
    const button=footer?.querySelector('button[type="submit"]');
    if(!dialog||!form||!footer||!button)return {present:false,buttonVisible:false,fields:[]};
    const initialScroll=dialog.scrollTop;
    const visible=el=>{
      const rect=el.getBoundingClientRect(),clip=dialog.getBoundingClientRect();
      return rect.top>=Math.max(0,clip.top)-1 && rect.bottom<=Math.min(innerHeight,clip.bottom)+1 && rect.left>=Math.max(0,clip.left)-1 && rect.right<=Math.min(innerWidth,clip.right)+1;
    };
    const buttonVisible=visible(button);
    const fields=[];
    for(const field of form.querySelectorAll('input,select,textarea,[data-category-icon],[data-category-color],[data-card-color]')){
      field.focus({preventScroll:true});
      field.scrollIntoView({block:'center',inline:'nearest',behavior:'instant'});
      await new Promise(resolve=>requestAnimationFrame(()=>requestAnimationFrame(resolve)));
      const rect=field.getBoundingClientRect();
      const point=document.elementFromPoint(rect.left+rect.width/2,rect.top+rect.height/2);
      fields.push({field:field.name||field.dataset.categoryIcon||field.dataset.categoryColor||field.dataset.cardColor||field.tagName.toLowerCase(),visible:visible(field),uncovered:point===field||field.contains(point)});
    }
    dialog.scrollTop=initialScroll;
    return {present:true,buttonVisible,fields};
  });
}

module.exports={auditPalette,auditTextContrast,auditDialogFooter};
