/* Matcher stress: 500 keywords x 10k titles, per-title hide/show decision time (norm + all keywords), real injection.js code. */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), bIdx=src.indexOf('function anyKw'); const b=src.indexOf('}\n',src.indexOf('return false;',bIdx))+2;
const code=src.match(/function arr\(x\)[^\n]*\n/)[0]+src.slice(a,b);   /* arr() sits above norm() in injection.js, outside the slice */
function build(keywords){return new Function('CFG','return (function(){'+code+'; return {norm:norm,anyKw:anyKw,kws:kws,decide:function(t){return anyKw(norm(t));}};})()')({keywords,hideChannels:[],showKeywords:[],showChannels:[]});}
// ---- keyword list (500)
const pk=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
let base=[];for(const m of pk.matchAll(/Preset\("(\w+)",\s*(true|false),\s*listOf\(([\s\S]*?)\)\)/g)) for(const x of m[3].matchAll(/"([^"]*)"/g)) base.push(x[1]);
const C=[...require('./corpus/corpus.js'),...require('./corpus/heldout.js')];
const titles0=C.map(c=>c[0]);
const words=[...new Set(titles0.join(' ').toLowerCase().split(/[^\p{L}\p{N}]+/u).filter(w=>w.length>=3))];
let seed=12345;const rnd=()=>(seed=(seed*1664525+1013904223)>>>0)/4294967296;const pick=a=>a[Math.floor(rnd()*a.length)];
const strip=s=>s.normalize('NFD').replace(/\p{M}/gu,'').replace(/đ/g,'d');
const kws=[...base];
while(kws.length<500){
 const w=pick(words),w2=pick(words),r=rnd();
 kws.push(r<0.30?w:r<0.50?'='+w:r<0.60?'^'+w:r<0.75?w+' '+w2:r<0.85?w+' !'+w2:r<0.92?'='+w+' !='+w2:strip(w));
}
kws.length=500;
// ---- titles (10k): corpus + variants
const real=[];try{const h=fs.readFileSync('/tmp/cap/nhac+tre+remix.html','utf8');for(const m of h.matchAll(/id="video-title"[^>]*title="([^"]*)"/g))real.push(m[1])}catch(e){}
const T=[];const pool=[...titles0,...real];
while(T.length<10000){const t=pick(pool),r=rnd();
 T.push(r<0.25?t:r<0.45?t.toUpperCase():r<0.6?strip(t):r<0.75?t+' | '+pick(pool):r<0.85?'['+t+'] '+pick(words)+' '+pick(words):r<0.95?t.split('').join('\u200d'):t+' '+'#'+pick(words)+' #'+pick(words)+' #'+pick(words));}
const M=build(kws);
for(let i=0;i<2000;i++)M.decide(T[i]); // warm up
const times=new Float64Array(T.length);let hits=0;
const t0=process.hrtime.bigint();
for(let i=0;i<T.length;i++){const s=process.hrtime.bigint();const h=M.decide(T[i]);times[i]=Number(process.hrtime.bigint()-s)/1e6;if(h)hits++;}
const total=Number(process.hrtime.bigint()-t0)/1e6;
const sorted=Float64Array.from(times).sort();const q=p=>sorted[Math.min(sorted.length-1,Math.floor(p*sorted.length))];
const mean=times.reduce((x,y)=>x+y,0)/times.length;
const f=x=>x.toFixed(4);
let mi=0;for(let i=1;i<times.length;i++)if(times[i]>times[mi])mi=i;console.log(`slowest mixed decision: index ${mi}, title length ${T[mi].length}, ${times[mi].toFixed(3)} ms`);
console.log(`keywords=${kws.length} (parsed ${M.kws.length}; modes contains=${M.kws.filter(k=>k.mode=='contains').length} word=${M.kws.filter(k=>k.mode=='word').length} starts=${M.kws.filter(k=>k.mode=='starts').length} with-exclusions=${M.kws.filter(k=>k.excl.length).length}) titles=${T.length} (real vi titles in pool: ${real.length})`);
console.log(`hidden=${hits}/${T.length} (${(100*hits/T.length).toFixed(1)}%)`);
console.log(`per-title ms: mean=${f(mean)} p50=${f(q(.5))} p95=${f(q(.95))} p99=${f(q(.99))} max=${f(sorted[sorted.length-1])}; total ${total.toFixed(0)} ms for ${T.length}`);
// full-scan case: titles that match none of the 500 keywords, so every keyword is evaluated (no early exit)
const kwTexts=M.kws.filter(k=>!k.excl.length).map(k=>k.text);
const miss=[];const alpha='qzxjvwk';
while(miss.length<10000){const n=5+Math.floor(rnd()*10);let t='';for(let i=0;i<n;i++){let w='';for(let j=0;j<3+Math.floor(rnd()*6);j++)w+=alpha[Math.floor(rnd()*alpha.length)];t+=(i?' ':'')+w;} if(!M.decide(t)) miss.push(t);}
for(let i=0;i<2000;i++)M.decide(miss[i]);
const mt=new Float64Array(miss.length);for(let i=0;i<miss.length;i++){const s0=process.hrtime.bigint();M.decide(miss[i]);mt[i]=Number(process.hrtime.bigint()-s0)/1e6;}
const ms=Float64Array.from(mt).sort();const mq=p=>ms[Math.min(ms.length-1,Math.floor(p*ms.length))];
console.log(`full scan (no title matches, all 500 keywords evaluated) per-title ms: mean=${f(mt.reduce((x,y)=>x+y,0)/mt.length)} p50=${f(mq(.5))} p95=${f(mq(.95))} p99=${f(mq(.99))} max=${f(ms[ms.length-1])}`);
// worst cases
const long='a'.repeat(5000)+' remix '+'b'.repeat(5000);
const wk=build(Array.from({length:500},(_,i)=>'=word'+i+' !=zzz'+i));
let s=process.hrtime.bigint();for(let i=0;i<200;i++)wk.decide(long);
console.log(`worst case: 10k-char title vs 500 "=" keywords with word exclusions, mean ${(Number(process.hrtime.bigint()-s)/1e6/200).toFixed(3)} ms/title`);
const bad='aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa!';const bk=build(['=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa']);
s=process.hrtime.bigint();bk.decide(bad.repeat(50));console.log(`regex-backtracking probe (repeated near-miss): ${(Number(process.hrtime.bigint()-s)/1e6).toFixed(3)} ms`);
const BUDGET=+process.env.P95_BUDGET_MS||5;
const ok=q(.95)<BUDGET&&mq(.95)<BUDGET;console.log((ok?'PASS':'FAIL')+` p95 mixed ${f(q(.95))} ms and full-scan ${f(mq(.95))} ms < budget ${BUDGET} ms`);process.exit(ok?0:1);
