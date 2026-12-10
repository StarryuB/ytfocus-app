/* matcher perf: real injection.js norm+anyKw (sliced), node, NOT a phone. Table: keywords 10/100/500/2000 x title length. Pins a generous ceiling.
   node tests/dom-regression/matcher-perf-test.cjs [--table] */
const fs=require('fs'),path=require('path');const {build}=require('./vi-keyword-model.cjs');
const rd=f=>fs.readFileSync(path.join(__dirname,'corpus',f),'utf8').split('\n').slice(1).filter(Boolean).map(l=>l.split('\t'));
const rows=[...rd('vi-titles-20261207.tsv'),...rd('en-titles-20261207.tsv')];
const titles=rows.map(r=>r[4]+' '+(r[5]||'')).filter(t=>t.trim());
let seed=12345;const rnd=()=>(seed=(seed*1664525+1013904223)>>>0)/4294967296;
const words=[...new Set(titles.join(' ').split(/\s+/).filter(w=>w.length>=3))];
function kwset(n,fill){const out=[];for(let i=0;i<n;i++){const k=1+Math.floor(rnd()*3);let w=[];for(let j=0;j<k;j++)w.push(words[Math.floor(rnd()*words.length)]);let s=w.join(' ');
  const r=rnd();if(r<.2)s='='+s;else if(r<.3)s='^'+s;if(rnd()<.15)s+=' !'+words[Math.floor(rnd()*words.length)];out.push(s)}return out}
const pct=(a,p)=>a[Math.min(a.length-1,Math.floor(a.length*p))];
/* COLD per-card time: injection.js memoises a decision per normalised title, so a repeat call is a Map hit. Every title is timed once, first call only. */
function measure(dec,ts){const t=[];for(const x of ts){const s=process.hrtime.bigint();dec(x);t.push(Number(process.hrtime.bigint()-s)/1e6)}t.sort((a,b)=>a-b);return {mean:t.reduce((a,b)=>a+b,0)/t.length,p99:pct(t,.99),max:t[t.length-1]}}
const base=titles.join(' ');
const mk=n=>{let s='';while(s.length<n)s+=titles[Math.floor(rnd()*titles.length)]+' ';return s.slice(0,n)};
const hostile={
 'a x5000':'a'.repeat(5000),
 'a-space x2500':'a '.repeat(2500),
 'combining x2000':'e'+'\u0301\u0323'.repeat(1000),
 'vi-diacritics x3000':'Việt Nam Đà Nẵng '.repeat(170).slice(0,3000),
 'fullwidth x3000':'ＶｉｅｔＮａｍ'.repeat(430).slice(0,3000),
 'zalgo words x100':('a'+'\u0301'.repeat(30)+' ').repeat(100),
 '=word near-miss x3000':'game'.repeat(750),
};
const rowsOut=[];let worst=0;const table=process.argv.includes('--table');
for(const n of [10,100,500,2000]){
  const ks=kwset(n),e=build(ks),dec=e.decide;
  const tb=process.hrtime.bigint();dec('warm up '+n);const buildMs=Number(process.hrtime.bigint()-tb)/1e6;rowsOut.push(['index build (1st call)',n,{mean:buildMs,p99:buildMs,max:buildMs}]);
  const R=measure(dec,titles);rowsOut.push(['corpus('+titles.length+' cards)',n,R]);
  for(const L of [100,500,2000,10000]){const ts=Array.from({length:30},()=>mk(L));const r=measure(dec,ts);rowsOut.push(['len '+L,n,r]);if(L<=500)worst=Math.max(worst,r.max)}
  for(const h in hostile){const r=measure(dec,[hostile[h]]);rowsOut.push([h,n,r])}
  worst=Math.max(worst,R.max);
}
// adversarial dense-hit set: many keywords that all hit and are then vetoed by an exclusion, on a long run of one letter
{const ks=[];for(let L=1;L<=200;L++)for(const ex of [' !a',' !=a',' !aa',' !b'])ks.push('a'.repeat(L)+ex);
 const e=build(ks);const hay=['a'.repeat(5000),'a'.repeat(500),'a'.repeat(100)];for(const h of hay){const r=measure(e.decide,[h+'b'.repeat(0)]);rowsOut.push(['DENSE '+ks.length+'kw hay a x'+h.length,ks.length,r]);if(h.length<=500)worst=Math.max(worst,r.max)}}
const f=x=>x.toFixed(3);
if(table||true)for(const [name,n,r] of rowsOut)console.log(String(n).padStart(5),'kw',name.padEnd(26),'mean',f(r.mean),'p99',f(r.p99),'max',f(r.max),'ms/card');
const CEIL=+process.env.PERF_CEIL_MS||20;
console.log('worst cold ms/card (corpus, <=500 chars, dense<=500) max ms/card at 2000 kw:',f(worst),'ceiling',CEIL);
if(worst>CEIL){console.log('FAIL over ceiling');process.exit(1)}console.log('ok');
