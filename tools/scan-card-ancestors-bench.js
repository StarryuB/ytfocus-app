/* scanCard ancestors bench (jsdom stand-in, NOT phone/Chrome). N cards nested 1/2/3 containers deep, 50 title mutations/s for SECS; per-call scanCard ms and per-flush ms p50/p95, calls/flush.
   Usage: NODE_PATH=<jsdom> node --expose-gc tools/scan-card-ancestors-bench.js <git-rev> [N=500,2000] [secs=15] */
const fs=require('fs'),path=require('path'),cp=require('child_process');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..'),rev=process.argv[2];if(!rev){console.log('rev required');process.exit(1)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',rev+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
let src=get('app/src/main/assets/injection.js');const sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const a1='function scanCard(el) {',a2='function flushDirty() {';
if(src.split(a1).length!==2||src.split(a2).length!==2){console.log('FAIL anchors');process.exit(1)}
src=src.replace(a1,'function scanCard(el) { var __s=performance.now(); try { return __scanCard(el) } finally { window.__sct.push(performance.now()-__s) } } function __scanCard(el) {')
 .replace(a2,'function flushDirty() { var __t=performance.now(),__c=window.__sct.length; try { return __flushDirty() } finally { window.__fdt.push(performance.now()-__t); window.__fdc.push(window.__sct.length-__c) } } function __flushDirty() {');
const sizes=(process.argv[3]||'500,2000').split(',').map(Number),secs=+(process.argv[4]||15);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const pct=(a,p)=>{if(!a.length)return 0;const s=[...a].sort((x,y)=>x-y);return +s[Math.min(s.length-1,Math.floor(p*s.length))].toFixed(4)};
const card=(d,i,t)=>{const h='<a href="/watch?v=v'+i+'"><h3>'+t+' '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer>';
 if(d==1)return '<ytm-video-with-context-renderer>'+h+'</ytm-video-with-context-renderer>';
 if(d==2)return '<ytm-rich-item-renderer><ytm-compact-video-renderer>'+h+'</ytm-compact-video-renderer></ytm-rich-item-renderer>';
 return '<ytm-rich-item-renderer><ytm-lockup-view-model><ytm-compact-video-renderer>'+h+'</ytm-compact-video-renderer></ytm-lockup-view-model></ytm-rich-item-renderer>'};
(async()=>{console.log('tree '+sha+' injection.js '+src.length+' bytes');
 for(const d of [1,2,3])for(const N of sizes){
  const w=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true}).window;
  w.__sct=[];w.__fdt=[];w.__fdc=[];
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi'],showKeywords:[],showOnChannels:true})));
  await sleep(100);const c=w.document.getElementById('c');
  c.innerHTML=Array.from({length:N},(_,i)=>card(d,i,i%10==0?'skibidi toilet':'calm piano')).join('');
  await sleep(2500);if(global.gc)global.gc();
  const hs=c.querySelectorAll('h3');w.__sct.length=0;w.__fdt.length=0;w.__fdc.length=0;
  const ts=Date.now();let done=0;
  while((Date.now()-ts)/1000<secs){const want=Math.floor((Date.now()-ts)/20);while(done<want){const i=Math.floor(Math.random()*N);hs[i].firstChild.data=(Math.random()<.5?'skibidi toilet ':'calm piano ')+i;done++}await sleep(10)}
  await sleep(1500);
  console.log(JSON.stringify({tree:sha,depth:d,N,mutations:done,flushes:w.__fdt.length,scanCard_calls:w.__sct.length,calls_per_flush_p95:pct(w.__fdc,.95),scanCard_ms_p50:pct(w.__sct,.5),scanCard_ms_p95:pct(w.__sct,.95),scanCard_ms_max:pct(w.__sct,1),flush_ms_p50:pct(w.__fdt,.5),flush_ms_p95:pct(w.__fdt,.95)}));
  w.close()}
 process.exit(0)})();
