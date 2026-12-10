/* Long-list bench for injection.js (jsdom, NOT a phone; numbers rank and compare). A page with N cards (every 10th title matches a keyword), then 50 title mutations/s for D seconds.
   Per flushDirty: duration p50/p95/max and the dirty-list length it received (the code handles at most 300 per flush). Also: cold settle, warm sweep, heap growth, cards not processed.
   Usage: NODE_PATH=<jsdom> node --expose-gc tools/dom-perf-long-lists-bench.js [sizes=5000,10000] [pages=home,search,watch] [seconds=60] [git-rev (default: working tree)]
   NOOPMO=1 (with NOINJ=1) attaches an empty observer on the same targets instead (control for observer cost).
   NOINJ=1 runs the same page without injection.js (control for jsdom heap growth). One config per process gives a clean heap number (closed windows are not freed at once).
   Borrowed limits (tools/worst-case-bench.js): flush p95 <= 50 ms, heap growth <= 8 MB. Not in parity. */
const fs=require('fs'),path=require('path'),cp=require('child_process');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const rev=process.argv[5];
const get=p=>rev?cp.execFileSync('git',['show',rev+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28}):fs.readFileSync(path.join(root,p),'utf8');
let src=get('app/src/main/assets/injection.js');
const sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const a1='function scanCard(el) {',a2='function flushDirty() {';
if(src.split(a1).length!==2||src.split(a2).length!==2){console.log('FAIL instrumentation anchors not unique');process.exit(1);}
src=src.replace(a1,a1+' window.__sc=(window.__sc||0)+1;').replace(a2,'function flushDirty() { var __t=performance.now(); window.__dl.push(dirty.length); try { return flushDirty0(); } finally { window.__fdt.push(performance.now()-__t); } }\n  function flushDirty0() {');
const sizes=(process.argv[2]||'5000,10000').split(',').map(Number),pages=(process.argv[3]||'home,search,watch').split(','),secs=+(process.argv[4]||60);
const URL_={home:'https://m.youtube.com/',search:'https://m.youtube.com/results?search_query=x',watch:'https://m.youtube.com/watch?v=abc123'};
const card=(i,t)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+t+' '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span><span>'+(i*37)+' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const pct=(a,p)=>{if(!a.length)return 0;const s=[...a].sort((x,y)=>x-y);return +s[Math.min(s.length-1,Math.floor(p*s.length))].toFixed(1)};
const mb=()=>{if(global.gc)global.gc();return +(process.memoryUsage().heapUsed/1048576).toFixed(1)};
async function quiet(w){let last='',q=0,waited=0;while(waited<30000){await sleep(100);waited+=100;const k=w.__sc+'/'+w.__fdt.length;if(k===last){q+=100;if(q>=800)break}else{q=0;last=k}}return waited-q}
(async()=>{
  console.log('tree '+(rev||'working tree')+' injection.js '+src.length+' bytes, '+secs+' s storm, 50 mutations/s');
  for(const page of pages)for(const N of sizes){
    const heap0=mb();
    const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:URL_[page],runScripts:'outside-only',pretendToBeVisual:true});
    const w=dom.window;w.__sc=0;w.__fdt=[];w.__dl=[];
    if(process.env.NOOPMO){const o=new w.MutationObserver(r=>{w.__sc+=0});o.observe(w.document,{subtree:true,childList:true,characterData:true,attributes:true});}
    if(!process.env.NOINJ) w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi'],showKeywords:[],showOnChannels:true})));
    await sleep(100);
    const c=w.document.getElementById('c');
    const exp=new Array(N).fill(false);for(let i=0;i<N;i+=10)exp[i]=true;
    const t0=process.hrtime.bigint();
    c.innerHTML=Array.from({length:N},(_,i)=>card(i,exp[i]?'skibidi toilet':'calm piano lofi')).join('');
    const insMs=Number(process.hrtime.bigint()-t0)/1e6;
    const coldMs=await quiet(w);
    const hs=c.querySelectorAll('h3');
    const miss=()=>{let m=0;const cs=c.querySelectorAll('ytm-video-with-context-renderer');for(let i=0;i<N;i++)if(exp[i]&&!cs[i].classList.contains('ytf-keyword-hidden'))m++;return m};
    const missCold=miss();
    const t1=process.hrtime.bigint();w.dispatchEvent(new w.Event('yt-page-data-updated'));const warmMs=Number(process.hrtime.bigint()-t1)/1e6;
    await quiet(w);
    const heap1=mb();
    w.__fdt.length=0;w.__dl.length=0;const sc0=w.__sc;
    const cpu0=process.cpuUsage();const ts=Date.now();let done=0,lag=0;
    while((Date.now()-ts)/1000<secs){
      const want=Math.floor((Date.now()-ts)/20);
      while(done<want){const i=Math.floor(Math.random()*N);const m=Math.random()<0.5;exp[i]=m;hs[i].firstChild.data=(m?'skibidi toilet ':'calm piano lofi ')+i;done++}
      await sleep(10);
    }
    await quiet(w);
    const cpu=process.cpuUsage(cpu0),wall=(Date.now()-ts)/1000;
    const heap2=mb();
    const cs=c.querySelectorAll('ytm-video-with-context-renderer');let missEnd=0,overHidden=0;
    for(let i=0;i<N;i++){const h=cs[i].classList.contains('ytf-keyword-hidden');if(exp[i]&&!h)missEnd++;if(!exp[i]&&h)overHidden++}
    console.log(JSON.stringify({page,N,insert_ms:Math.round(insMs),cold_settle_ms:Math.round(coldMs),cold_missed_matching:missCold,warm_sweep_ms:+warmMs.toFixed(1),
      mutations:done,mut_per_s:+(done/wall).toFixed(1),flushes:w.__fdt.length,flush_p50:pct(w.__fdt,.5),flush_p95:pct(w.__fdt,.95),flush_max:pct(w.__fdt,1),
      dirty_len_max:Math.max(0,...w.__dl),flushes_over_300:w.__dl.filter(x=>x>300).length,scanCard_calls:w.__sc-sc0,cpu_pct:+(100*(cpu.user+cpu.system)/1000/(wall*1000)).toFixed(1),
      heap_mb_before_storm:heap1,heap_mb_after_storm:heap2,heap_growth_mb:+(heap2-heap1).toFixed(1),matching_not_hidden_end:missEnd,clean_but_hidden_end:overHidden}));
    w.close();
  }
  process.exit(0);
})();
