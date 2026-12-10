/* memory-growth bench (jsdom stand-in, NOT phone/Chrome). Endless scroll: append CH cards per step (unique titles, 1 in 10 matches), KWN (default 2000) keyword lines, heap after gc every 1000 cards up to TOTAL.
   MODE=recycle (default): YouTube drops the oldest cards so ~KEEP stay live. MODE=grow: nothing removed. NOINJ=1: same page, no injection (jsdom control).
   Usage: NODE_PATH=<jsdom> node --expose-gc tools/memory-growth-bench.js <git-rev> [total=10000] */
const path=require('path'),cp=require('child_process');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..'),rev=process.argv[2];if(!rev){console.log('rev required');process.exit(1)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',rev+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
let src=get('app/src/main/assets/injection.js');const sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
if(process.env.PATCH){for(const [f,r] of JSON.parse(process.env.PATCH)){if(src.split(f).length!==2){console.log('FAIL anchor '+f);process.exit(1)}src=src.replace(f,r)}}
const SELT=[].concat(JSON.parse(sel).title).join(','),SELC=[].concat(JSON.parse(sel).containers).join(',');
const TOTAL=+(process.argv[3]||10000),CH=50,KEEP=300,MODE=process.env.MODE||'recycle';
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const mb=()=>{global.gc();global.gc();return +(process.memoryUsage().heapUsed/1048576).toFixed(1)};
const kw=Array.from({length:+(process.env.KWN||2000)},(_,i)=>i==0?'skibidi':i%3==0?'kw'+i+'x'+(i*7919%1000)+' term':i%3==1?'=kw'+i+'x'+(i*7919%1000):'hoạt hình '+i+' !excl'+i);
const card=(i,t)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+t+' '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
(async()=>{
 const w=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true}).window;
 if(!process.env.NOINJ)w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kw,showKeywords:[],showOnChannels:true})));
if(process.env.OBS)new w.MutationObserver(()=>{}).observe(w.document,{subtree:true,childList:true,characterData:true,attributes:true});
 await sleep(200);const c=w.document.getElementById('c');
 const series=[];let n=0;const h0=mb();series.push([0,h0]);
 while(n<TOTAL){
  const h=[];for(let k=0;k<CH;k++,n++)h.push(card(n,n%10==0?'skibidi toilet':'calm piano '+(n*31%977)));
  c.insertAdjacentHTML('beforeend',h.join(''));
  if(process.env.ATTR){for(const e of Array.from(c.children).slice(-CH)){e.setAttribute('data-ytf-kw','1');e.classList.add('ytf-keyword-hidden')}}
  if(process.env.QSA){const L=JSON.parse(sel).containers;for(const e of Array.from(c.children).slice(-CH)){for(const s of L)e.querySelectorAll(s)}}
  if(process.env.QS){for(const e of Array.from(c.children).slice(-CH)){e.querySelector(SELT);e.closest(SELC);e.getAttribute('data-ytf-kw');e.classList.contains('x')}}
  if(MODE=='recycle'){while(c.children.length>KEEP)c.removeChild(c.firstChild)}
  await sleep(30);
  if(n%1000==0){await sleep(400);series.push([n,mb()])}
 }
 const ys=series.slice(Math.floor(series.length/2));const xs=ys.map(s=>s[0]);
 const mx=xs.reduce((a,b)=>a+b)/xs.length,my=ys.reduce((a,b)=>a+b[1],0)/ys.length;
 let num=0,den=0;ys.forEach(s=>{num+=(s[0]-mx)*(s[1]-my);den+=(s[0]-mx)**2});
 let hid=0;if(!process.env.NOINJ)hid=c.querySelectorAll('.ytf-keyword-hidden').length;
 console.log(JSON.stringify({tree:sha,mode:MODE,noinj:!!process.env.NOINJ,obs_only:!!process.env.OBS,patch:process.env.PATCH||'',attr:!!process.env.ATTR,qsa:!!process.env.QSA,total:TOTAL,live_cards:c.children.length,hidden_live:hid,heap_mb_per_1000:series,slope_mb_per_1000_cards_second_half:+(num/den*1000).toFixed(2),growth_total_mb:+(series[series.length-1][1]-series[0][1]).toFixed(1)}));
 process.exit(0)})();
