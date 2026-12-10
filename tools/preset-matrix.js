/* Preset false-positive matrix: every keyword of every preset (filters.json) against labeled corpus titles,
   real captured titles and tools/corpus/neutral.json. Prints hits that are not expected. */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), bi=src.indexOf('function anyKw'); const b=src.indexOf('}\n',src.indexOf('return false;',bi))+2;
const code=src.slice(a,b);
const build=k=>new Function('CFG','return (function(){function arr(x){return Array.isArray(x)?x:[];}'+code+'; return {decide:function(t){return anyKw(norm(t));}};})()')({keywords:k,hideChannels:[],showKeywords:[],showChannels:[]});
const F=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const P={};for(const p of F.presets)P[p.id]=p.keywords.map(k=>({k,m:build([k])}));
const labeled=[...require('./corpus/corpus.js'),...require('./corpus/heldout.js')].map(c=>[c[0],c[1]]);
const real=[...JSON.parse(fs.readFileSync(path.join(root,'app/src/test/resources/real-titles.json'),'utf8')).cards,...JSON.parse(fs.readFileSync(path.join(root,'tools/fixtures/results-cards.json'),'utf8')).cards].map(c=>c.title).filter(Boolean);
const neutral=JSON.parse(fs.readFileSync(path.join(__dirname,'corpus/neutral.json'),'utf8'));
const rows=[...labeled.map(([t,l])=>({t,l,src:'corpus'})),...real.map(t=>({t,l:null,src:'real'})),...neutral.map(t=>({t,l:[],src:'neutral'}))];
const hits={};let n=0;
for(const r of rows)for(const id of Object.keys(P))for(const {k,m} of P[id])if(m.decide(r.t)){
  const ok=r.l&&r.l.includes(id); if(ok)continue; n++;
  (hits[id+' | '+k]=hits[id+' | '+k]||[]).push('['+r.src+(r.l&&r.l.length?' labels='+r.l:'')+'] '+r.t);}
for(const k of Object.keys(hits).sort()){console.log('## '+k+' ('+hits[k].length+')');hits[k].slice(0,40).forEach(x=>console.log('   '+x));}
{const rec={};for(const [t,l] of labeled)for(const id of l){const r=rec[id]=rec[id]||[0,0];r[1]++;if(P[id].some(({m})=>m.decide(t)))r[0]++}console.log('recall (hit/labeled) '+JSON.stringify(rec))}
console.log('rows',rows.length,'unexpected hits',n);
