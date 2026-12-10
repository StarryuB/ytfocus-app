/* RED/GREEN test (jsdom stand-in): scanNode(one card) must not allocate one NodeList per container selector. Allocation = heapUsed delta with a 1 GB young generation (no GC inside the loop; the test fails if one ran).
   Ceiling 30000 bytes/call = under half of the base (6e355214: 63 KB; one querySelectorAll(CONT_ALL): 24 KB, the rest is scanEmptied). jsdom wrappers are in the number: this is a stand-in, not Chrome.
   Run: NODE_PATH=<jsdom> node tools/scan-node-alloc-test.js   (re-runs itself with the V8 flags) */
const fs=require('fs'),path=require('path'),cp=require('child_process');
if(process.argv[2]!=='child'){const r=cp.spawnSync(process.execPath,['--expose-gc','--min-semi-space-size=1024','--max-semi-space-size=1024',__filename,'child'],{stdio:'inherit',env:process.env});process.exit(r.status===null?2:r.status)}
const {PerformanceObserver}=require('perf_hooks'),{JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');let src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const a='function flushDirty() {';if(src.split(a).length!==2){console.log('FAIL anchor');process.exit(2)}
src=src.replace(a,'window.__scanNode=scanNode; '+a);
let gcs=0;new PerformanceObserver(l=>{gcs+=l.getEntries().length}).observe({entryTypes:['gc']});
(async()=>{
 const w=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true}).window;
 w.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify({keywords:['skibidi'],showKeywords:[],showOnChannels:true})));await new Promise(r=>setTimeout(r,100));
 const c=w.document.getElementById('c');const N=300;
 c.innerHTML=Array.from({length:N},(_,i)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+(i%10==0?'skibidi toilet':'calm piano')+' '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>').join('');
 await new Promise(r=>setTimeout(r,1500));const cards=Array.from(c.children);
 for(let i=0;i<N;i++)w.__scanNode(cards[i]);   /* warm */
 global.gc();gcs=0;const h0=process.memoryUsage().heapUsed;for(let k=0;k<2;k++)for(let i=0;i<N;i++)w.__scanNode(cards[i]);const per=(process.memoryUsage().heapUsed-h0)/(2*N);
 const hidden=cards.filter((e,i)=>e.classList.contains('ytf-keyword-hidden')).length;
 const ok=per<=30000&&gcs===0&&hidden===N/10;
 console.log((ok?'PASS':'FAIL')+' scanNode(one card) '+Math.round(per)+' bytes/call (ceiling 30000), gc during loop '+gcs+', hidden '+hidden+'/'+N/10);
 process.exit(ok?0:1)})();
