from pathlib import Path
import json
p=Path(__file__).resolve().parent.parent
catalog=json.loads((p/'data/subscriptions.json').read_text())
data=json.dumps(catalog['services'],ensure_ascii=False,separators=(',',':'))
code='''/* Katto local subscription catalog. Source data: data/subscriptions.json; see docs/design/subscription-catalog.md. */
(function(root,factory){if(typeof module==='object'&&module.exports)module.exports=factory();else root.KattoSubscriptions=factory();})(typeof globalThis!=='undefined'?globalThis:this,function(){
'use strict';
const services=DATA;
const normalize=value=>String(value??'').normalize('NFKD').replace(/[\\u0300-\\u036f]/g,'').toUpperCase().replace(/\\+/g,' PLUS ').replace(/[^A-Z0-9]+/g,' ').trim().replace(/\\s+/g,' ');
const byId=new Map(services.map(service=>[service.id,service]));
const includesAlias=(description,alias)=>(' '+description+' ').includes(' '+normalize(alias)+' ');
function identify(input={}){
 const {serviceId,categoryId,kind,isSubscription}=input;
 const text=normalize(input.description);
 // Identity of a subscription does not establish that a transfer, refund or reversal is a subscription charge.
 if(['transfer','refund','reversal'].includes(String(kind||'').toLowerCase()) || /(?:^| )(?:ESTORNO|REEMBOLSO|DEVOLUCAO)(?: |$)/.test(text))return null;
 if(serviceId){const service=byId.get(String(serviceId));return service?{service,confidence:'explicit'}:null;}
 if(categoryId!=='subscriptions' && isSubscription!==true)return null;
 if(!text)return null;
 const matches=services.filter(service=>service.aliases.some(alias=>includesAlias(text,alias)));
 return matches.length===1?{service:matches[0],confidence:'alias'}:null;
}
function search(query=''){
 const words=normalize(query).split(' ').filter(Boolean);
 return services.filter(service=>words.every(word=>normalize([service.name,service.category,...service.aliases].join(' ')).includes(word)));
}
function icon(service){return service&&byId.get(service.id)?.icon||null;}
return {services,identify,search,icon};
});
'''.replace('DATA',data)
(p/'subscriptions.js').write_text(code)
