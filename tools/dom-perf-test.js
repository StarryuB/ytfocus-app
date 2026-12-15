/* Time gate is paired in the same run: the first pass (index build included) is timed on a fresh instance and the plain loop is timed right after it on that same instance, 5 pairs, median of first/plain must stay at or under 0.45 (measured, normal runs: build box 4 cores, 12 runs at load 0 to 8, ratio 0.13-0.34; rig-a, AMD EPYC 4 cores, node v22.23.3, 10 paired runs at load1 1.4-1.9 with 3 fuzz processes running, ratio 0.14-0.36; 0.45 is 1.25x over the worst of both, one limit for both machines, no per-machine profile; a build of the index that costs 3x or more is red, smaller constant-factor slowdowns are left to the work counters; the old absolute 100 ms clause is gone because it excused a slow first pass). A failing attempt is repeated (up to 3) only when it looks noisy: load1 above 2.8 or the ratios of the attempt spread by more than 1.5x. Test-only slowdown for proving the gate: YTF_PERF_MUTANT_BUILD2=1 makes the index build run twice.
   lane dom-perf: injection.js keyword matching at 20 000 keywords.
   RED before the change: no ytfStats counters, anyOf = plain loop over every keyword (K x cards kwMatches calls).
   Measured in Node (V8) on the build box, NOT a phone: numbers show the ratio, a phone is several times slower. */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), b=src.indexOf('function anyKw');
const MUTB=process.env.YTF_PERF_MUTANT_BUILD2==='1';
let slice=src.slice(a,b);
if(MUTB){const s2=slice.replace('ix = buildIdx(list); list._ytfIx = ix;','buildIdx(list); ix = buildIdx(list); list._ytfIx = ix;');if(s2===slice){console.log('FAIL mutant hook not found (index build line moved)');process.exit(1)}slice=s2;console.log('MUTANT: index build runs twice');}
const make=(kwl)=>new Function('var CFG={keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};function arr(x){return Array.isArray(x)?x:[]}var location={pathname:"/"};'+slice+';return {norm,parseKw,kwMatches,anyOf,stats:(typeof ytfStats!=="undefined"?ytfStats:null)};')();
const f=make();
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
let seed=7;const rnd=()=>{seed=(seed*1103515245+12345)&0x7fffffff;return seed/0x7fffffff;};
const pick=a=>a[Math.floor(rnd()*a.length)];
const C=require(path.join(root,'tools/corpus/corpus.js')).map(x=>x[0]);
const words=[...new Set(C.join(' ').toLowerCase().split(/[^\p{L}\p{N}]+/u).filter(w=>w.length>1))];
const word=()=>{let s='zq';for(let i=0,n=4+Math.floor(rnd()*5);i<n;i++)s+=String.fromCharCode(97+Math.floor(rnd()*26));return s;};
const ref=(list,hay)=>list.some(k=>f.kwMatches(k,hay));

/* 1. same decisions as the plain loop: real corpus titles, random keyword lists with =, ^, !, !=, phrases, accents */
let diff=0,n=0,hits=0;
for(let r=0;r<150;r++){
  const lines=[];for(let i=0,m=1+Math.floor(rnd()*12);i<m;i++){
    let w=pick(words); if(rnd()<.3)w+=' '+pick(words);
    const pre=pick(['','','=','^']); const ex=rnd()<.3?' !'+pick(['','=',''])+pick(words):'';
    lines.push(pre+w+ex);}
  const list=lines.map(f.parseKw).filter(Boolean);
  for(let t=0;t<60;t++){const h=f.norm(pick(C));n++;const e=ref(list,h),g=f.anyOf(list,h);if(e)hits++;if(e!==g){diff++;if(diff<4)console.log('  DIFF',JSON.stringify(lines),'|',h,e,g);}}
}
check('equivalent to plain loop on corpus ('+n+' checks, '+hits+' hits)',diff===0&&hits>200,'diff='+diff);
const edge=[['=nhac','nhac_remix'],['=音','音楽'],['=nhac','anhac'],['^nhac','nhac vang'],['^nhac','a nhac'],['game !nba','game nba'],['game !=nba','game nbas'],['night live','night'],['=c++','learn c++ now'],['=điện','dien thoai'],['a','']];
for(const [k,t] of edge){const l=[f.parseKw(k)].filter(Boolean),h=f.norm(t);check('edge '+k+' | '+t,ref(l,h)===f.anyOf(l,h));}

/* 2. 20 000 keywords x 500 cards: counts and Node time */
const bigRaw=[];for(let i=0;i<20000;i++)bigRaw.push((i%5==0?'=':i%7==0?'^':'')+word()+i);
const big=bigRaw.map(s=>f.parseKw(s));
const cardRaw=[];for(let i=0;i<500;i++)cardRaw.push('Ordinary title number '+i+' about cooking and '+pick(words));
const cards=cardRaw.map(s=>f.norm(s));
let t0=process.hrtime.bigint();let hit=0;for(const c of cards)if(f.anyOf(big,c))hit++;
const ms=Number(process.hrtime.bigint()-t0)/1e6;
console.log('  20000 kw x 500 cards: '+ms.toFixed(0)+' ms (Node, first pass incl. index build), hits='+hit);
check('stats counter exists',!!f.stats);
check('500 non-matching cards: <= 2000 verifications',f.stats&&f.stats.verif<=2000,f.stats&&('verif='+f.stats.verif));
t0=process.hrtime.bigint();for(const c of cards)f.anyOf(big,c);
const ms2=Number(process.hrtime.bigint()-t0)/1e6;
console.log('  second pass (memo): '+ms2.toFixed(1)+' ms');
/* gate: paired in the same run (see the header): first pass on a fresh instance, then the plain loop on it, 5 pairs, median of the ratio. build box: first pass 33 ms, plain loop 187 ms at idle (0.17), 0.15-0.28 under load. The index build is a small part of the first pass, so this gate sees a first pass 2.5x slower, not +50%; the work counters are the guard for smaller changes */
const medOf=a=>[...a].sort((x,y)=>x-y)[Math.floor(a.length/2)];
function pairRun(){
  const g=make(),bl=bigRaw.map(s=>g.parseKw(s)),cs=cardRaw.map(s=>g.norm(s));
  let t=process.hrtime.bigint();for(const c of cs)g.anyOf(bl,c);
  const first=Number(process.hrtime.bigint()-t)/1e6;
  t=process.hrtime.bigint();for(const c of cs)bl.some(k=>g.kwMatches(k,c));
  return {first,plain:Number(process.hrtime.bigint()-t)/1e6};
}
let gate,att=0;
while(true){
  att++;const ps=[];for(let i=0;i<5;i++)ps.push(pairRun());
  const rs=ps.map(p=>p.first/p.plain),l1=require('os').loadavg()[0];
  gate={first:medOf(ps.map(p=>p.first)),plain:medOf(ps.map(p=>p.plain)),ratio:medOf(rs),spread:Math.max(...rs)/Math.min(...rs),load1:l1};
  const ok=gate.ratio<=0.45;
  if(ok||(l1<=2.8&&gate.spread<=1.5)||att>=3)break;
  console.log('  noisy attempt '+att+' (load1 '+l1.toFixed(1)+', ratio spread x'+gate.spread.toFixed(2)+', ratio '+gate.ratio.toFixed(2)+'), retrying');
}
check('first pass incl. index build <= 0.45 x plain loop (paired median: first pass '+gate.first.toFixed(0)+' ms, plain loop '+gate.plain.toFixed(0)+' ms, ratio '+gate.ratio.toFixed(2)+', attempts '+att+', load1 '+gate.load1.toFixed(1)+')',gate.ratio<=0.45,gate.first.toFixed(0)+' ms vs plain '+gate.plain.toFixed(0)+' ms');
/* 3. repeated card text is answered from the memo */
if(f.stats){const v0=f.stats.verif,h0=f.stats.hits||0;for(let i=0;i<100;i++)f.anyOf(big,cards[0]);check('repeat text: 0 new verifications',f.stats.verif===v0);}
console.log(fails?'FAIL dom-perf':'PASS dom-perf');process.exit(fails?1:0);
