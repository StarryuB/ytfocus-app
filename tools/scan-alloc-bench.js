/* allocation bench for injection.js hot paths (jsdom stand-in, NOT phone/Chrome). Bytes allocated per call = heapUsed delta with the young generation sized so no GC runs during the loop (checked: gc count printed, must be 0).
   Run: NODE_PATH=<jsdom> node --expose-gc --min-semi-space-size=1024 --max-semi-space-size=1024 tools/scan-alloc-bench.js <git-rev> [cards=1000]
   jsdom allocations (NodeList/wrapper objects) are part of the number; the pure-JS paths (norm, matcher) are exact for V8, the DOM ones are an upper bound for Chrome (Chrome's NodeList/Element wrappers are lazily created). */
const path=require('path'),cp=require('child_process'),{PerformanceObserver}=require('perf_hooks');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..'),rev=process.argv[2];if(!rev){console.log('rev required');process.exit(1)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',rev+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
let src=get('app/src/main/assets/injection.js');const sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
if(process.env.PATCH){for(const [f,r] of JSON.parse(process.env.PATCH)){if(src.split(f).length!==2){console.log('FAIL patch anchor');process.exit(1)}src=src.replace(f,r)}}
const a='function flushDirty() {';if(src.split(a).length!==2){console.log('FAIL anchor');process.exit(1)}
src=src.replace(a,'window.__fns={scanNode:scanNode,scanCard:scanCard,norm:norm,textOf:textOf,linkTitle:linkTitle,anyKw:anyKw,scanEmptied:scanEmptied,scanSections:scanSections,flushDirty:flushDirty,markDirty:markDirty,EMPTIABLE:EMPTIABLE,CONT_ALL:CONT_ALL,TITLE_SEL:TITLE_SEL,CHANNEL_SEL:CHANNEL_SEL,cardBlocked:cardBlocked}; '+a);
const N=+(process.argv[3]||1000);let gcs=0;new PerformanceObserver(l=>{gcs+=l.getEntries().length}).observe({entryTypes:['gc']});
let seed=7;const rnd=()=>(seed=(seed*1664525+1013904223)>>>0)/4294967296;
const W=Array.from({length:500},()=>{let s='';const l=3+Math.floor(rnd()*6);for(let k=0;k<l;k++)s+='abcdefghijklmnopqrstuvwxyz'[Math.floor(rnd()*26)];return s});
const title=i=>(i%10==0?'skibidi toilet ':'')+Array.from({length:7},()=>W[Math.floor(rnd()*500)]).join(' ')+' '+i;
const kw=Array.from({length:2000},(_,i)=>i==0?'skibidi':'zq'+W[i%500]+W[(i*7)%500]+i);
(async()=>{
 const w=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true}).window;
 w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kw,showKeywords:[],showOnChannels:true})));await new Promise(r=>setTimeout(r,100));
 const c=w.document.getElementById('c');
 c.innerHTML=Array.from({length:N},(_,i)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+title(i)+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>').join('');
 await new Promise(r=>setTimeout(r,2500));
 const F=w.__fns,cards=Array.from(c.children),titles=cards.map(e=>e.querySelector('h3').textContent);
 const out={tree:sha,cards:N,patch:process.env.PATCH?'yes':'no'};
 const m=(name,per,fn)=>{fn();global.gc();gcs=0;const h0=process.memoryUsage().heapUsed;const t0=process.hrtime.bigint();fn();const ms=Number(process.hrtime.bigint()-t0)/1e6;const h1=process.memoryUsage().heapUsed;out[name]={bytes_per_call:Math.round((h1-h0)/per),calls:per,ms_total:+ms.toFixed(1),gc_during:gcs}};
 m('norm(title)',N,()=>{for(let i=0;i<N;i++)F.norm(titles[i])});
 m('textOf(title)',N,()=>{for(let i=0;i<N;i++)F.textOf(cards[i],F.TITLE_SEL,true)});
 m('textOf(channel)',N,()=>{for(let i=0;i<N;i++)F.textOf(cards[i],F.CHANNEL_SEL,false)});
 m('linkTitle',N,()=>{for(let i=0;i<N;i++)F.linkTitle(cards[i])});
 m('scanCard',N,()=>{for(let i=0;i<N;i++)F.scanCard(cards[i])});
 m('scanNode(feed,1000 cards)',1,()=>F.scanNode(c));
 m('scanNode(one card)',N,()=>{for(let i=0;i<N;i++)F.scanNode(cards[i])});
 m('scanEmptied(one card)',N,()=>{for(let i=0;i<N;i++)F.scanEmptied(cards[i])});
 m('qsa(EMPTIABLE) on one card',N,()=>{for(let i=0;i<N;i++)cards[i].querySelectorAll(F.EMPTIABLE)});
 m('closest(EMPTIABLE) on one card',N,()=>{for(let i=0;i<N;i++)cards[i].closest(F.EMPTIABLE)});
 m('qsa(CONT_ALL) on one card',N,()=>{for(let i=0;i<N;i++)cards[i].querySelectorAll(F.CONT_ALL)});
 m('FLOOR qsa(one tag selector) on one card',N,()=>{for(let i=0;i<N;i++)cards[i].querySelectorAll('ytm-nothing-here')});
 m('FLOOR qsa(5 tag selectors)',N,()=>{for(let i=0;i<N;i++)cards[i].querySelectorAll('ytm-a,ytm-b,ytm-c,ytm-d,ytm-e')});
 m('FLOOR qsa(33 tag selectors)',N,()=>{const L=Array.from({length:33},(_,k)=>'ytm-x'+k).join(',');for(let i=0;i<N;i++)cards[i].querySelectorAll(L)});
 m('FLOOR qsa(33 selectors) then 5 sel',N,()=>{for(let i=0;i<N;i++){cards[i].querySelectorAll(F.CONT_ALL)}});
 m('PROPOSAL queries: qsa(CONT_ALL+EMPTIABLE) + closest(EMPTIABLE) on one card',N,()=>{const Q=F.CONT_ALL+','+F.EMPTIABLE;for(let i=0;i<N;i++){cards[i].querySelectorAll(Q);cards[i].closest(F.EMPTIABLE)}});
 m('CURRENT queries: qsa(CONT_ALL)+qsa(EMPTIABLE)+closest(EMPTIABLE)',N,()=>{for(let i=0;i<N;i++){cards[i].querySelectorAll(F.CONT_ALL);cards[i].querySelectorAll(F.EMPTIABLE);cards[i].closest(F.EMPTIABLE)}});
 m('scanEmptied(feed)',1,()=>F.scanEmptied(c));
 m('scanSections(feed)',1,()=>{try{F.scanSections(c)}catch(e){}});
 m('flushDirty(1 dirty card)',N,()=>{for(let i=0;i<N;i++){F.markDirty(cards[i]);F.flushDirty()}});
 console.log(JSON.stringify(out));process.exit(0)})();
