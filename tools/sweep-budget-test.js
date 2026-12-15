/* Time gate is a PAIRED RATIO: every timed sweep is bracketed by two runs of the calibration workload (tools/calib.js), ratio = sweep ms / mean of the two calibration ms, median of 5 ratios must stay under 1.7 (measured, normal runs: build box 4 cores, 24 runs at load 0 to 8, ratio 0.79-1.16; rig-a, AMD EPYC 4 cores, node v22.23.3, 10 paired runs at load1 1.4-1.9 with 3 fuzz processes running, ratio 0.63-1.24 with hideShorts off and 0.99-1.36 on; 1.7 is 1.25x over the worst of both, one limit for both machines; idle ratio 0.8 (hideShorts off) and 1.0 (on)). Load moves the sweep and the bracketing calibration together, so the ratio stays put (the old gate scaled one calibration taken before the run, which moved by 2x under load). A failing attempt is repeated (up to 3) only when it looks noisy: load1 above 2.8 or the calibration runs of the attempt spread by more than 1.3x; a regression is slow on every attempt and stays red. The result line prints calib, ratio, attempts and load1.
   Test-only slowdown for proving the gate: YTF_PERF_MUTANT_QSA=N adds N extra querySelectorAll calls per scanned card (DOM work, which the work counters cannot see).
   Budget fence for the page script (jsdom, so numbers rank and compare; Chrome is faster).
   1) cold sweep of 500 new cards, 4 keywords: median of 5 runs must stay under 60 ms (was 30: idle-machine medians are 27-31 ms, so 30 flaked) (hideShorts off and on).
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
const MAX_CHARS=45000,MAX_VERIF=0;   /* clean 500-card sweep (no card matches): chars 36458 and verif 0, identical on every run */
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const card=i=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>calm piano lofi video number '+i+' relaxing study music</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span><span>'+(i*37)+' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const CAL=require('./calib');CAL.log('sweep-budget');const LIMIT_RATIO=1.7,N=500,REPS=5,MAX_ATTEMPTS=3,HIGH_LOAD=2.8;   /* normal runs measured 0.79-1.16 at every load from 0 to 8 (24 runs); 1.7 keeps a 1.25x margin over the worst of dev and rig-a (1.36) */
async function cold(hideShorts){
  const ts=[],rs=[],cs=[];let W=0,V=0;
  for(let r=0;r<REPS;r++){
    const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
    const w=dom.window;
    w.eval(srcM.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts,keywords:['skibidi','minecraft','fortnite','roblox'],showKeywords:[],showOnChannels:true})));
    await new Promise(x=>setTimeout(x,50));
    w.document.getElementById('c').innerHTML=Array.from({length:N},(_,i)=>card(i)).join('');
    const c0=CAL.once();
    const t=process.hrtime.bigint();w.dispatchEvent(new w.Event('yt-page-data-updated'));const ms=Number(process.hrtime.bigint()-t)/1e6;
    const c1=CAL.once();ts.push(ms);cs.push(c0,c1);rs.push(ms/((c0+c1)/2));
    W=Math.max(W,w.__W||0);V=Math.max(V,w.__V||0);w.close();
  }
  const med=a=>[...a].sort((x,y)=>x-y)[Math.floor(a.length/2)];
  return {m:med(ts),r:med(rs),c:med(cs),spread:Math.max(...cs)/Math.min(...cs),W,V};
}
(async()=>{
  let ok=true;
  for(const hs of [false,true]){
    let res,att=0;
    while(true){
      att++;res=await cold(hs);const l1=CAL.load1();
      const timeOk=res.r<LIMIT_RATIO,countersOk=res.W<=MAX_CHARS&&res.V<=MAX_VERIF,noisy=l1>HIGH_LOAD||res.spread>1.3;
      if(timeOk||!countersOk||!noisy||att>=MAX_ATTEMPTS)break;
      console.log('  noisy attempt '+att+' (load1 '+l1.toFixed(1)+', calib spread x'+res.spread.toFixed(2)+', ratio '+res.r.toFixed(2)+'), retrying');
    }
    const pass=res.r<LIMIT_RATIO&&res.W<=MAX_CHARS&&res.V<=MAX_VERIF;
    console.log('work chars='+res.W+' (max '+MAX_CHARS+') verif='+res.V+' (max '+MAX_VERIF+')');ok=ok&&pass;
    console.log((pass?'PASS ':'FAIL ')+'cold sweep '+N+' cards hideShorts='+hs+' median='+res.m.toFixed(1)+'ms calib='+res.c.toFixed(1)+'ms ratio='+res.r.toFixed(2)+' (limit '+LIMIT_RATIO.toFixed(2)+') attempts='+att+' load1='+CAL.load1().toFixed(1));
  }
  process.exit(ok?0:1);
})();
