const fs=require('fs');const R='/data/ytfocus-build/wt-own/';const {build}=require(R+'tests/dom-regression/vi-keyword-model.cjs');
const D=R+'tests/dom-regression/corpus/';
const rows=['vi','en'].flatMap(l=>fs.readFileSync(D+l+'-titles-20261207.tsv','utf8').split('\n').slice(1).filter(Boolean).map(x=>x.split('\t')));
const L=JSON.parse(fs.readFileSync(R+'filters/filters.json','utf8'));
const dr=L.presets.find(p=>p.id==='drama').keywords;
const SOC='=soc !=trang !=cham !=nau !=bay !=nhiet !=nang';
const drOther=dr.filter(k=>k!==SOC);
const hitBy=(kws,fn)=>{const e=build(kws);return rows.filter(r=>e.decide(fn(r)))};
const full=r=>(r[4]||'')+' '+(r[5]||'');
console.log('--- drama preset, =soc entry variants (corpus',rows.length,')');
const variants={
 'A current':SOC,
 'B drop =soc':null,
 'C +!aov !game':SOC+' !aov !game',
 'D title-only intent: !aov !game !lien !quan !mobile !arena':SOC+' !aov !game !lien !quan !mobile !arena'};
const base=hitBy(drOther,full).map(r=>r[3]+r[0]);
for(const v in variants){
  const kws=variants[v]?[...drOther,variants[v]]:drOther;
  const e=build(kws);const hit=rows.filter(r=>e.decide(full(r)));
  const socOnly=hit.filter(r=>!base.includes(r[3]+r[0]));
  const ch=socOnly.filter(r=>/\bso?c\b|sóc/i.test(r[5]||'')&&!/s[oố]c/i.test(r[4]||''));
  console.log(v.padEnd(60),'preset hits',hit.length,'| hits only thanks to the soc entry',socOnly.length,'| of those channel-only (title has no soc)',ch.length);
  if(v==='A current'||v.startsWith('C')||v.startsWith('B'))for(const r of socOnly)console.log('     ',(r[4]||'').slice(0,70),'|',r[5]);
}
console.log('--- all titles with a whole word "soc"/"sốc" in the TITLE (the case the entry was written for)');
const eT=build(['=soc']);for(const r of rows)if(eT.decide(r[4]||''))console.log('     ',r[4].slice(0,90),'|',r[5]);
console.log('--- all 4 presets: "=word" style entries (whole-word, no space in the word part) that hit the CHANNEL name but not the title');
const out=[];
for(const p of L.presets)for(const k of p.keywords){
  const head=k.split(/(?:^|\s)!/)[0];if(!head.startsWith('=')||/\s/.test(head.trim()))continue;
  const e=build([k]);let t=0,c=0;const ex=new Set();
  for(const r of rows){const ht=e.decide(r[4]||''),hc=e.decide(r[5]||'');if(hc&&!ht){c++;ex.add(r[5])}if(ht)t++}
  if(c)out.push([p.id,k,head.length-1,t,c,[...ex].slice(0,4).join(' ; ')])}
out.sort((a,b)=>b[4]-a[4]);
for(const o of out)console.log(`[${o[0]}] ${o[1].slice(0,50).padEnd(50)} len${o[2]} title-hits ${o[3]} channel-only-hits ${o[4]}  e.g. ${o[5]}`);
const short=out.filter(o=>o[2]<=5);console.log('short (<=5 chars):',short.length,'of',out.length,'entries with channel-only hits');
console.log('--- synthetic check of variant C (title wording kept, game channel dropped)');
const eC=build([SOC+' !aov !game']);
for(const [t,c] of [['SỐC: chồng bỏ vợ giữa đám cưới','Phim ngắn'],['Phản ứng sốc khi xem','Kênh X'],['Hero guide','Sóc AOV'],['Top plays','Sóc Game'],['Sóc nâu ngoài vườn','Thiên nhiên'],['Hot clip','Sóc TV']])console.log('     ',t,'|',c,'->',eC.decide(t+' '+c));
