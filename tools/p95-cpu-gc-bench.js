/* p95 of the cold-start cpu with and without GC, and a chunked-sweep what-if. STAND-IN: jsdom on node, not Chrome, not a phone.
   Per rep: fresh jsdom window, global.gc() before the rep, 500 cards (every 5th matches keyword 1) inserted after the script.
   gc_ms = sum of V8 gc entries (perf_hooks 'gc') that start inside the rep window; cpu_ex_gc = process cpu - gc_ms (an estimate: concurrent GC helper threads also count in process cpu).
   longest_block = the longest single scanNode() call in the rep (the longest time the main thread is held by the sweep).
   Variant chunk50 changes the injection text IN MEMORY ONLY (scanNode's card loop runs 50 cards per rAF); injection.js in the repo is untouched.
   Variant noinj runs the same page without injection.js (cost of building 500 cards in jsdom itself, a control).
   Usage: NODE_PATH=<jsdom> node --expose-gc tools/p95-cpu-gc-bench.js <git-rev> <base|chunk50|noinj> [reps=30] [cards=500] */
const cp=require('child_process'),path=require('path');const {JSDOM}=require('jsdom');const {PerformanceObserver,performance:perf}=require('perf_hooks');
const root=path.join(__dirname,'..');const rev=process.argv[2],variant=process.argv[3];
if(!rev||!/^(base|chunk50|noinj)$/.test(variant||'')||!global.gc){console.log('usage: node --expose-gc tools/p95-cpu-gc-bench.js <git-rev> <base|chunk50|noinj> [reps] [cards]');process.exit(2)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',sha+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
let src=get('app/src/main/assets/injection.js');const sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const REPS=+(process.argv[4]||30),NC=+(process.argv[5]||500);
const a1='function scanNode(scope) {';if(src.split(a1).length!==2){console.log('FAIL anchor');process.exit(1)}
src=src.replace(a1,'function scanNode(scope) { var __t=performance.now(); try { return scanNode0(scope); } finally { window.__sn.push(performance.now()-__t); } }\n  function scanNode0(scope) {');
if(variant==='chunk50'){const f='for (var i = 0; i < nodes.length; i++) scanCard(nodes[i]);';if(src.split(f).length!==2){console.log('FAIL chunk anchor');process.exit(1)}
  src=src.replace(f,'if (nodes.length > 50) { var _n = nodes, _p = 0; (function step() { var _t = performance.now(), e = Math.min(_p + 50, _n.length); for (; _p < e; _p++) scanCard(_n[_p]); window.__sn.push(performance.now() - _t); if (_p < _n.length) requestAnimationFrame(step); })(); } else '+f);}
const URLS={home:'https://m.youtube.com/',search:'https://m.youtube.com/results?search_query=x',watch:'https://m.youtube.com/watch?v=abc123'};
const WORDS=['skibidi','minecraft','fortnite','roblox','mrbeast','asmr','unboxing','prank','shorts','tiktok'];
const kws=n=>Array.from({length:n},(_,i)=>i<WORDS.length?WORDS[i]:'zzword'+i).slice(0,n);
const card=(i,m)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+(m?'skibidi toilet ':'calm piano lofi ')+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const ns=()=>Number(process.hrtime.bigint())/1e6,sleep=ms=>new Promise(r=>setTimeout(r,ms));
const pct=(a,p)=>{if(!a.length)return null;const s=[...a].sort((x,y)=>x-y);return +s[Math.min(s.length-1,Math.floor(p*s.length))].toFixed(1)};
const gcs=[];const obs=new PerformanceObserver(l=>{for(const e of l.getEntries())gcs.push([e.startTime,e.duration])});obs.observe({entryTypes:['gc']});
(async()=>{
  console.log('tree '+sha+' variant '+variant+' reps '+REPS+' cards '+NC);
  for(const page of Object.keys(URLS))for(const nk of [200,2000]){
    const cpu=[],gcm=[],ex=[],lb=[],allh=[],gcn=[];let bad=0;
    for(let r=0;r<REPS;r++){
      global.gc();await sleep(20);
      const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:URLS[page],runScripts:'outside-only',pretendToBeVisual:true});const w=dom.window;w.__sn=[];
      const c=w.document.getElementById('c');const expect=Math.ceil(NC/5);let hid=0,tAll=null;
      const mo=new w.MutationObserver(recs=>{for(const m of recs)if(m.target.classList&&m.target.classList.contains('ytf-keyword-hidden')){hid++;if(hid>=expect&&tAll===null)tAll=ns()}});
      mo.observe(c,{subtree:true,attributes:true,attributeFilter:['class']});
      if(variant!=='noinj') w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kws(nk),showKeywords:[],showOnChannels:true})));
      await sleep(30);   /* script settled; the measured window is the card arrival */
      const g0=gcs.length;const cpu0=process.cpuUsage(),t0=perf.now(),n0=ns();
      c.innerHTML=Array.from({length:NC},(_,i)=>card(i,i%5===0)).join('');
      let waited=0;while(waited<(variant==='noinj'?100:4000)&&tAll===null){await sleep(5);waited+=5}
      const t1=perf.now();const cu=process.cpuUsage(cpu0);await sleep(30);
      let g=0,n=0;for(let k=g0;k<gcs.length;k++){const [s,d]=gcs[k];if(s>=t0&&s<=t1){g+=d;n++}}
      const cm=(cu.user+cu.system)/1000;cpu.push(cm);gcm.push(g);gcn.push(n);ex.push(cm-g);lb.push(w.__sn.length?Math.max(...w.__sn):0);
      if(tAll!==null)allh.push(tAll-n0);else bad++;w.close();
    }
    console.log(JSON.stringify({page,keywords:nk,cards:NC,variant,reps:REPS,cpu_p50:pct(cpu,.5),cpu_p95:pct(cpu,.95),gc_ms_p50:pct(gcm,.5),gc_ms_p95:pct(gcm,.95),gc_events_p50:pct(gcn,.5),
      cpu_ex_gc_p50:pct(ex,.5),cpu_ex_gc_p95:pct(ex,.95),longest_block_p50:pct(lb,.5),longest_block_p95:pct(lb,.95),all_hidden_ms_p50:pct(allh,.5),all_hidden_ms_p95:pct(allh,.95),reps_not_all_hidden:bad}));
  }
  process.exit(0);
})();
