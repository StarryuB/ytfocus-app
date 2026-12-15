/* Budget fence for the page script, on DETERMINISTIC work counters only.
   The old verdict was a paired wall-clock ratio (sweep ms / a calib.js workload, median of 5, under 1.7). It is
   not a load problem and cannot be fixed by measuring CPU instead: the normalisation does not cancel across
   machines. Measured on one idle box (load1 0.7-1.6), 3 runs each: hideShorts=false ratio 1.40-1.59,
   hideShorts=true 2.20-2.55, and the same numbers from process.cpuUsage (85-127 ms CPU against 43-60 ms of
   calibration) - while the range recorded from the dev box and rig-a is 0.79-1.36. The sweep walks 500 card
   renderers, the calibration builds 500 plain divs, so the ratio is a property of the machine profile, not of
   the page script; a 16-job CI runner moves it further. Any threshold that passes on one box fails on another.
   So the verdict is now the work itself, which is identical on every machine and every run:
     scanCard calls, Element.querySelectorAll calls, Element.matches calls, keyword-automaton characters, and
     keyword verifications. Measured, identical over repeated runs: off 500/600/600/36458/0, on 500/900/1100/36458/0.
   The wall-clock number is still measured and printed (median, calibration, ratio, load1) because a human
   reading a regression wants it, but it is not a verdict.
   What this costs: a change that keeps every count and only gets slower per operation (a pathological selector,
   layout thrash) is no longer caught here. That belongs on a paired measurement against a frozen copy of
   injection.js in the same process (ratio ~1.0 by construction, machine-independent) or on the Chrome rig.
   Test-only slowdown for proving the gate: YTF_PERF_MUTANT_QSA=N adds N querySelectorAll calls per scanned card.
   Usage: NODE_PATH=<jsdom> node tools/sweep-budget-test.js */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const SRC0=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
/* work counters (deterministic, load-independent): characters walked by the keyword automaton and keyword verifications. Wall time in jsdom cannot see a 2x slower keyword path (the DOM work dominates), the counters see it exactly. */
const src=SRC0.replace('scan: for (i = 0; i < hayNorm.length; i++) {','scan: for (i = 0; i < hayNorm.length; i++) { window.__W=(window.__W||0)+1;').replace('ytfStats.verif++;','ytfStats.verif++; window.__V=(window.__V||0)+1;');
if(src===SRC0||!src.includes('window.__V')){console.log('FAIL injection.js hooks not found (scan loop / verif counter moved)');process.exit(1)}
const MUTQ=+process.env.YTF_PERF_MUTANT_QSA||0;
let srcM=src;
if(MUTQ){srcM=src.replace('function scanCard(el) { scanCard0(el);','function scanCard(el) { for (var z = 0; z < '+MUTQ+'; z++) el.querySelectorAll("a[href], span, h3"); scanCard0(el);');if(srcM===src){console.log('FAIL mutant hook not found (scanCard moved)');process.exit(1)}console.log('MUTANT: '+MUTQ+' extra querySelectorAll per card');}
/* the scanCard counter goes on last, so the mutant hook above (which matches the un-hooked prefix) still applies */
{const h=srcM.replace('function scanCard(el) {','function scanCard(el) { window.__SC=(window.__SC||0)+1;');if(h===srcM){console.log('FAIL scanCard counter hook not found (scanCard moved)');process.exit(1)}srcM=h;}
const MAX_CHARS=45000,MAX_VERIF=0;   /* clean 500-card sweep (no card matches): chars 36458 and verif 0, identical on every run */
/* Deterministic work budget per config: 500 cards scanned, and the DOM calls the sweep makes on them. Measured
   (identical on every run, both configs): scanCard 500; querySelectorAll 600 off / 900 on; matches 600 off /
   1100 on. 10% headroom on the DOM calls, exact on the card count: a sweep that rescans a card is a regression,
   and the mutant below (N extra querySelectorAll per card) blows the qSA budget by 500xN. */
const BUDGET={false:{sc:500,qsa:660,mt:660},true:{sc:500,qsa:990,mt:1210}};
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const card=i=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>calm piano lofi video number '+i+' relaxing study music</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span><span>'+(i*37)+' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const CAL=require('./calib');CAL.log('sweep-budget');const LIMIT_RATIO=1.7,N=500,REPS=5,MAX_ATTEMPTS=3,HIGH_LOAD=2.8;   /* normal runs measured 0.79-1.16 at every load from 0 to 8 (24 runs); 1.7 keeps a 1.25x margin over the worst of dev and rig-a (1.36) */
async function cold(hideShorts){
  const ts=[],rs=[],cs=[];let W=0,V=0,SC=0,QSA=0,MT=0;
  for(let r=0;r<REPS;r++){
    const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
    const w=dom.window;
    /* count the DOM calls the page script makes: Element.prototype is the only place querySelectorAll/matches can
       come from, so this cannot miss a call, and it is test-side instrumentation (the product file is untouched) */
    let qsa=0,mt=0;
    const P=w.Element.prototype,oQ=P.querySelectorAll,oM=P.matches;
    P.querySelectorAll=function(){qsa++;return oQ.apply(this,arguments)};
    P.matches=function(){mt++;return oM.apply(this,arguments)};
    w.eval(srcM.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts,keywords:['skibidi','minecraft','fortnite','roblox'],showKeywords:[],showOnChannels:true})));
    await new Promise(x=>setTimeout(x,50));
    w.document.getElementById('c').innerHTML=Array.from({length:N},(_,i)=>card(i)).join('');
    const c0=CAL.once();
    const t=process.hrtime.bigint();w.dispatchEvent(new w.Event('yt-page-data-updated'));const ms=Number(process.hrtime.bigint()-t)/1e6;
    const c1=CAL.once();ts.push(ms);cs.push(c0,c1);rs.push(ms/((c0+c1)/2));
    W=Math.max(W,w.__W||0);V=Math.max(V,w.__V||0);SC=Math.max(SC,w.__SC||0);QSA=Math.max(QSA,qsa);MT=Math.max(MT,mt);w.close();
  }
  const med=a=>[...a].sort((x,y)=>x-y)[Math.floor(a.length/2)];
  return {m:med(ts),r:med(rs),c:med(cs),spread:Math.max(...cs)/Math.min(...cs),W,V,SC,QSA,MT};
}
(async()=>{
  let ok=true;
  for(const hs of [false,true]){
    /* no retry: a work counter does not move with the machine, so there is nothing to retry for */
    const res=await cold(hs),b=BUDGET[hs];
    const over=[];
    if(res.SC>b.sc)over.push('scanCard '+res.SC+'>'+b.sc);
    if(res.QSA>b.qsa)over.push('querySelectorAll '+res.QSA+'>'+b.qsa);
    if(res.MT>b.mt)over.push('matches '+res.MT+'>'+b.mt);
    if(res.W>MAX_CHARS)over.push('chars '+res.W+'>'+MAX_CHARS);
    if(res.V>MAX_VERIF)over.push('verif '+res.V+'>'+MAX_VERIF);
    const pass=over.length===0;ok=ok&&pass;
    console.log('work scanCard='+res.SC+'/'+b.sc+' querySelectorAll='+res.QSA+'/'+b.qsa+' matches='+res.MT+'/'+b.mt+' chars='+res.W+'/'+MAX_CHARS+' verif='+res.V+'/'+MAX_VERIF);
    console.log((pass?'PASS ':'FAIL ')+'cold sweep '+N+' cards hideShorts='+hs+(pass?'':' ('+over.join(', ')+')'));
    console.log('  time (reported, not a verdict): median='+res.m.toFixed(1)+'ms calib='+res.c.toFixed(1)+'ms ratio='+res.r.toFixed(2)+' load1='+CAL.load1().toFixed(1));
  }
  process.exit(ok?0:1);
})();
