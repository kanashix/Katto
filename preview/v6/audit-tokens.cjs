const fs=require('node:fs');
const path=require('node:path');
const css=fs.readFileSync(path.join(__dirname,'styles.css'),'utf8');
const html=fs.readFileSync(path.join(__dirname,'index.html'),'utf8');
const errors=[];
const property=/(?:^|[;{])\s*([\w-]+)\s*:\s*([^;}]+)/gm;
for(const match of css.matchAll(property)){
  const [,name,value]=match;
  if(name.startsWith('--'))continue;
  if((/^(padding|margin|gap|row-gap|column-gap|border|outline|box-shadow|transition|animation)/.test(name)||/^(color|background|background-color|stroke|fill)$/.test(name)) && /#[0-9a-f]|\d+(?:\.\d+)?(?:px|ms|s)\b|rgba?\(/i.test(value))errors.push(`${name}: ${value}`);
}
for(const match of html.matchAll(/style="([^"]*)"/g)){
  const value=match[1].replace(/font-size:\s*\d+px/g,''); // type sizing, not layout spacing
  if(/#[0-9a-f]|(?:padding|margin|gap|border|box-shadow)[^;"\n]*\d+px/i.test(value))errors.push(`inline style: ${value}`);
}
for(const [index,size] of [4,8,16,24,32,48,64].entries()){
  if(!css.includes(`--space-${index+1}:${size}px`))errors.push(`missing spacing token ${size}px`);
}
if(errors.length){console.error(errors.join('\n'));process.exitCode=1;}
else console.log('Katto v6: componentes consomem tokens de cor, espaço, borda, raio, sombra e movimento.');
