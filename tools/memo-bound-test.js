// anyOf memo memory bound. The memo keeps its KEY strings alive: 4096 entries x long text = GBs. Budget: total key chars <= 1 Mi per list.
// Usage: node tools/memo-bound-test.js   (real injection.js, synthetic texts)
const fs=require('fs'),path=require('path');
const src=fs.readFileSync(path.join(__dirname,'../app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function isWordAt')>=0?0:0;
const m=src.match(/function norm\(/);if(!m)throw new Error('norm not found');
const s0=src.indexOf('function norm(');
const e0=src.indexOf('function onChannelPage');
const f=new Function('var CFG={keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};function arr(x){return Array.isArray(x)?x:[]}var location={pathname:"/"};'+src.slice(s0,e0)+';return {parseKw,anyOf};')();
let fail=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)fail++;};
const L=['zzqq','foo bar baz','speedrun'].map(f.parseKw).filter(Boolean);
/* 8cf530c packs an object list once into L._ytfP = {F, E} and the index/memo lives on those packed lists, not on the
   array the harness holds; read the real cache instead of re-adding one */
const idxLists=()=>{const out=[];if(L._ytfP){if(L._ytfP.F)out.push(L._ytfP.F);if(L._ytfP.E)out.push(L._ytfP.E);}if(L._ytfIx)out.push(L);return out;};
const sum=()=>{let t=0,n=0;for(const l of idxLists()){const ix=l._ytfIx;if(ix)for(const k of ix.memo.keys()){t+=k.length;n++;}}return {t,n};};
// 1. many distinct long texts (no hit): 300 x 100 KB = 30 Mi chars if all kept
for(let i=0;i<300;i++){f.anyOf(L,('x'+i+' ').repeat(1).padEnd(100000,'abc '+i));}
let r=sum();ok(r.t<=(1<<20),'300 x 100K-char texts: memo key chars '+r.t+' (entries '+r.n+') <= 1048576');
// 2. many short texts still memoised (hit on repeat)
for(let i=0;i<3000;i++)f.anyOf(L,'short text '+i);
r=sum();ok(r.n>=1000&&r.t<=(1<<20),'3000 short texts: entries '+r.n+', chars '+r.t);
// 3. answers unchanged
ok(f.anyOf(L,'a speedrun b')===true&&f.anyOf(L,'nothing here')===false,'answers');
ok(f.anyOf(L,'x'.repeat(2e6)+' speedrun')===true,'hit in a 2M text');
// 4. 5000 texts of 1 MiB would be 5 Gi chars: peak heap stays small
const h0=process.memoryUsage().heapUsed;for(let i=0;i<200;i++)f.anyOf(L,('q'+i+' ').padEnd(1<<20,'lmn '));
const dh=(process.memoryUsage().heapUsed-h0)/1048576;ok(dh<64,'200 x 1Mi-char texts: heap growth '+dh.toFixed(1)+' MiB (<64)');
process.exit(fail?1:0);
