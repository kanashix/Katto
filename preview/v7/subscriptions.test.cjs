'use strict';
const assert=require('node:assert/strict');
const catalog=require('./subscriptions.js');
const data=require('./data/subscriptions.json');
assert.deepEqual(catalog.services,data.services,'O catálogo JavaScript deve refletir o JSON versionado.');
assert.equal(catalog.services.length,34);
assert.equal(new Set(catalog.services.map(x=>x.id)).size,34);
assert.equal(catalog.identify({description:'NETFLIX.COM 0800',categoryId:'subscriptions'}).service.id,'netflix');
assert.equal(catalog.identify({description:'COBRANCA NETFLIX',categoryId:'other'}),null);
assert.equal(catalog.identify({description:'OPENAI CHATGPT PLUS',isSubscription:true}).service.id,'chatgpt');
assert.equal(catalog.identify({description:'GOOGLE',categoryId:'subscriptions'}),null);
assert.equal(catalog.identify({description:'AMAZON',categoryId:'subscriptions'}),null);
assert.equal(catalog.identify({description:'APPLE.COM/BILL',categoryId:'subscriptions'}),null);
assert.equal(catalog.identify({description:'NETFLIX ESTORNO',categoryId:'subscriptions'}),null);
assert.equal(catalog.identify({description:'NETFLIX',categoryId:'subscriptions',kind:'transfer'}),null);
assert.equal(catalog.identify({description:'NETFLIX SPOTIFY',categoryId:'subscriptions'}),null);
assert.equal(catalog.identify({description:'X',serviceId:'spotify'}).confidence,'explicit');
assert.equal(catalog.identify({description:'X',serviceId:'not-in-catalog'}),null);
assert(catalog.search('musica').some(x=>x.id==='spotify'));
assert.equal(catalog.icon(catalog.services.find(x=>x.id==='netflix')),'assets/brands/netflix.svg');
for (const service of catalog.services) {
 assert(service.website.startsWith('https://'));
 if(service.icon){assert(/^assets\/brands\/[a-z0-9]+\.svg$/.test(service.icon));assert(require('node:fs').existsSync(require('node:path').join(__dirname,service.icon)));}
}
console.log('PASS catálogo: identidade explícita, aliases seguros, ambiguidades, estornos e transferências.');
