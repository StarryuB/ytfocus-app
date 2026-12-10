/* Mutation storm baseline for injection.js (jsdom, NOT a phone). N cards are on the page and idle; then ONE synchronous block rewrites the title text of every card
   so that it matches a keyword (N characterData records in one MutationObserver callback). Counts scanCard calls, flushDirty runs, observer callbacks and records,
   the time until the page is quiet, and how many of the N cards ended up hidden (expected: all N).
   Usage: NODE_PATH=<jsdom> node tools/mutation-storm-bench.js [sizes=200,300,301,600,2000] [git-rev (default: working tree)] */
const fs=require('fs'),path=require('path'),cp=require('child_process');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const rev=process.argv[3];
const get=p=>rev?cp.execFileSync('git',['show',rev+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28}):fs.readFileSync(path.join(root,p),'utf8');
let src=get('app/src/main/assets/injection.js');
const sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const a1='function scanCard(el) {',a2='function flushDirty() {';
if(src.split(a1).length!==2||src.split(a2).length!==2){console.log('FAIL instrumentation anchors not unique');process.exit(1);}
src=src.replace(a1,a1+' window.__sc=(window.__sc||0)+1;').replace(a2,a2+' window.__fd=(window.__fd||0)+1;');
const sizes=(process.argv[2]||'200,300,301,600,2000').split(',').map(Number);
const card=(i,t)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+t+' '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span><span>'+(i*37)+' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
(async()=>{
  console.log('tree '+(rev||'working tree')+' injection.js '+src.length+' bytes');
  for(const N of sizes){
    const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
    const w=dom.window,cnt={mo:0,rec:0};
    const OM=w.MutationObserver;w.MutationObserver=function(cb){return new OM(function(a,b){cnt.mo++;cnt.rec+=a.length;return cb(a,b)})};w.MutationObserver.prototype=OM.prototype;
    w.__sc=0;w.__fd=0;
    w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi'],showKeywords:[],showOnChannels:true})));
    await sleep(100);
    const c=w.document.getElementById('c');
    c.innerHTML=Array.from({length:N},(_,i)=>card(i,'calm piano lofi relaxing')).join('');
    await sleep(1500);   /* the first sweep of the N new cards settles */
    const pre={sc:w.__sc,fd:w.__fd,mo:cnt.mo,rec:cnt.rec};
    const hid0=c.querySelectorAll('.ytf-keyword-hidden').length;
    const cpu0=process.cpuUsage(),t0=process.hrtime.bigint();
    const hs=c.querySelectorAll('h3');
    for(let i=0;i<hs.length;i++) hs[i].firstChild.data='skibidi toilet remix '+i;
    let quiet=0,last=-1,waited=0;
    while(waited<8000){await sleep(50);waited+=50;const k=w.__sc+'/'+w.__fd+'/'+cnt.mo;if(k===last){quiet+=50;if(quiet>=600)break;}else{quiet=0;last=k;}}
    const cpu=process.cpuUsage(cpu0),ms=Number(process.hrtime.bigint()-t0)/1e6-quiet;
    const hid=c.querySelectorAll('.ytf-keyword-hidden').length;
    await sleep(+(process.env.STORM_EXTRA_MS||5000));   /* any later pass (timers, a periodic sweep) gets its chance to hide the rest */
    const hidLate=c.querySelectorAll('.ytf-keyword-hidden').length;
    const d={sc:w.__sc-pre.sc,fd:w.__fd-pre.fd,mo:cnt.mo-pre.mo,rec:cnt.rec-pre.rec};
    console.log(JSON.stringify({N,hidden_before:hid0,hidden_after:hid,not_hidden:N-hid,hidden_5s_later:hidLate,not_hidden_5s_later:N-hidLate,scanCard_calls:d.sc,scanCard_per_record:+(d.sc/Math.max(1,d.rec)).toFixed(2),flushDirty_runs:d.fd,mo_callbacks:d.mo,mo_records:d.rec,cpu_ms:Math.round((cpu.user+cpu.system)/1000),to_quiet_ms:Math.round(ms),first_sweep_scanCard:pre.sc}));
    w.close();
  }
  process.exit(0);
})();
