// Correção idempotente após inspeção visual; executar no arquivo Katto informado.
// As seis telas continuam em camadas editáveis. Não importa screenshots.
const screenIds=['5:1016','5:1097','5:1160','5:1223','5:1286','5:1342'];
const screens=await Promise.all(screenIds.map(id=>figma.getNodeByIdAsync(id)));
if(screens.some(n=>!n))throw new Error('Tela ausente. Interrompido antes de alterar o canvas.');
const nodes=screens.flatMap(s=>[s,...s.findAll(()=>true)]);
const fonts=new Map();
for(const t of nodes.filter(n=>n.type==='TEXT')){
  for(const segment of t.getStyledTextSegments(['fontName'])){
    const f=segment.fontName;fonts.set(f.family+'|'+f.style,f);
  }
}
await Promise.all([...fonts.values()].map(f=>figma.loadFontAsync(f)));
const changed=new Set(),created=[];
// Rows created at 1px high were clipping their related children.
// Fix the horizontal sizing modes while preserving each row's existing width.
for(const n of nodes){
  if(n.type==='FRAME'&&n.layoutMode==='HORIZONTAL'&&n.height<=1.1){
    n.primaryAxisSizingMode='FIXED';n.counterAxisSizingMode='AUTO';changed.add(n.id);
  }
}
const rgb=h=>({r:parseInt(h.slice(1,3),16)/255,g:parseInt(h.slice(3,5),16)/255,b:parseInt(h.slice(5,7),16)/255});
const green=rgb('#275C45'),soft=rgb('#DCEBDC'),white=rgb('#FFFFFF');
const variables=await figma.variables.getLocalVariablesAsync('COLOR');
const greenVar=variables.find(v=>v.name==='color/green'),softVar=variables.find(v=>v.name==='color/greenSoft');
function paint(color,variable){const p={type:'SOLID',color};return variable?figma.variables.setBoundVariableForPaint(p,'color',variable):p;}
// Override Material defaults only within the product's instances.
for(const root of nodes.filter(n=>n.type==='INSTANCE'&&(n.name.startsWith('Ação /')||n.name.startsWith('Navegação')))){
  const isButton=root.name.startsWith('Ação /');
  if(isButton){root.fills=[];changed.add(root.id);}
  for(const n of root.findAll(()=>true)){
    if(!('fills'in n)||!Array.isArray(n.fills))continue;
    const next=n.fills.map(p=>{
      if(p.type!=='SOLID')return p;
      // Default M3 purple has a blue channel greater than green.
      if(p.color.b>p.color.g+0.07&&p.color.r>p.color.g+0.025){
        const dark=p.color.r<0.75;changed.add(n.id);return paint(dark?green:soft,dark?greenVar:softVar);
      }
      return p;
    });
    n.fills=next;
    if(isButton&&n.type==='TEXT'){n.fills=[{type:'SOLID',color:white}];changed.add(n.id);}
  }
}
// Editable SVG geometry for navigation symbols where the kit defaults to stars.
const symbols={
  Resumo:'M3 11l9-8 9 8v10h-6v-7H9v7H3z',
  Extrato:'M6 3v18l3-2 3 2 3-2 3 2V3l-3 2-3-2-3 2z M9 9h6 M9 13h6',
  Agenda:'M4 5h16v16H4z M4 10h16 M8 3v4 M16 3v4 M8 14h2 M14 14h2 M8 18h2',
  Planejar:'M4 10c0-4 4-6 8-6 3 0 6 1 7 4h3v6h-3l-2 5h-3v-3H9v3H6l-1-5H3v-4z M13 7h3'
};
const components={};let slot=0;
for(const [name,path] of Object.entries(symbols)){
  let c=figma.currentPage.children.find(n=>n.type==='COMPONENT'&&n.name==='Katto / ícone / '+name);
  if(!c){c=figma.createComponent();c.name='Katto / ícone / '+name;c.resize(24,24);c.x=1500;c.y=128+slot*48;c.fills=[];
    const vector=figma.createNodeFromSvg('<svg xmlns="http://www.w3.org/2000/svg" width="24" height="24" viewBox="0 0 24 24" fill="none"><path d="'+path+'" stroke="#275C45" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg>');c.appendChild(vector);
    created.push(c.id,vector.id,...vector.findAll(()=>true).map(n=>n.id));}
  components[name]=c;slot++;
}
const labels=['Resumo','Extrato','Agenda','Planejar'];
for(let i=0;i<screens.length;i++){
  const nav=screens[i].children.find(n=>n.name.startsWith('Navegação'));
  const selected=[0,1,2,3,3,3][i];
  for(let j=0;j<nav.children.length;j++){
    const item=nav.children[j];if(item.type!=='INSTANCE')continue;
    item.setProperties({'Icon#70754:196':components[labels[j]].id,'Icon (selected)#58027:0':components[labels[j]].id,'Label text#70754:66':labels[j],'Selected':j===selected?'True':'False'});changed.add(item.id);
  }
}
const bounds=screens.map(s=>{const b=s.children.find(n=>n.name.startsWith('Conteúdo'));return {id:s.id,name:s.name,bodyHeight:b.height,bottom:Math.max(...b.children.map(c=>c.y+c.height)),right:Math.max(...b.children.map(c=>c.x+c.width))};});
await screens[0].screenshot({scale:1});await screens[2].screenshot({scale:1});await screens[4].screenshot({scale:1});
return {createdNodeIds:created,mutatedNodeIds:[...changed],bounds};
