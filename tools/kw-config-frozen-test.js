// Pins the KNOWN_LIMITS entry "Changing keywords: an open page keeps the old ones until reload" (d3fb9e32): the page script takes its config once (CFG spliced into the HTML),
// nothing reads it again. One jsdom document, CFG keyword A ("zzqx"). Run: NODE_PATH=<node_modules with jsdom> node tools/kw-config-frozen-test.js [injection.js]
//  1. source pin: no listener or channel that could deliver a new config (message, storage, BroadcastChannel, postMessage, localStorage, chrome.runtime)
//  2. behaviour (cards are added then one tick is yielded so the MutationObserver sees them): a card matching A is hidden and stays hidden (known orphan: no way to un-hide it); a card that only matches a "new" keyword B stays visible even after we try every plausible
//     route to hand the page B (message, storage, custom events, window globals, SPA navigation events); a later A card is still hidden by A.
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
// 1. source pin (comments stripped)
const bare=src.replace(/\/\*[\s\S]*?\*\//g,'').replace(/(^|[^:])\/\/.*$/gm,'$1');
const evs=[...bare.matchAll(/addEventListener\(\s*['"]([^'"]+)['"]/g)].map(m=>m[1]);
console.log('   listeners (literal names): '+[...new Set(evs)].join(', '));
for(const bad of ['message','storage','ytf-config','visibilitychange'])ok(!evs.includes(bad),'source: no addEventListener(\''+bad+'\')');
for(const bad of ['BroadcastChannel','postMessage','localStorage','chrome.runtime','indexedDB','SharedWorker','EventSource','WebSocket'])ok(bare.indexOf(bad)<0,'source: no '+bad);
ok((bare.match(/__YTF_CONFIG__/g)||[]).length===1,'source: __YTF_CONFIG__ placeholder used exactly once (config read once)');
(async()=>{
 const dom=new JSDOM('<!doctype html><html lang="en-US"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
 const w=dom.window;let now=0,seq=0;const q=[];
 w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
 w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),16);
 w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
 Object.defineProperty(w,'innerHeight',{value:500});
 const flush=async(ms)=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}await new Promise(r=>setImmediate(r))}now=end;await new Promise(r=>setTimeout(r,5))};
 const add=t=>{const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+t+'</h3>';w.document.getElementById('c').appendChild(e);return e};
 const hid=e=>e.classList.contains('ytf-keyword-hidden');
 const a1=add('zzqx first'),keep=add('plain visible');
 w.eval(code);await flush(2000);
 ok(hid(a1)&&!hid(keep),'before: A card hidden, other card visible');
 // try every plausible route to deliver a new config: keyword B = "plain"
 const B={keywords:['plain']};
 const fire=ev=>{try{w.dispatchEvent(ev)}catch(e){}try{w.document.dispatchEvent(ev)}catch(e){}};
 fire(new w.MessageEvent('message',{data:B}));fire(new w.MessageEvent('message',{data:JSON.stringify(B)}));
 fire(new w.StorageEvent('storage',{key:'ytf-config',newValue:JSON.stringify(B)}));
 for(const n of['ytf-config','ytf-config-changed','ytf:config','config'])fire(new w.CustomEvent(n,{detail:B}));
 w.CFG=B;w.__YTF_CONFIG__=B;w.YTF_CONFIG=B;w.ytfConfig=B;
 for(const n of['visibilitychange','focus','pageshow','online'])fire(new w.Event(n));
 // SPA navigation events the script does listen to
 for(const n of['yt-navigate-finish','ytf-locchange','popstate','yt-page-data-updated'])fire(new w.Event(n));
 try{w.history.pushState({}, '', '/results?search_query=y');}catch(e){}fire(new w.Event('popstate'));
 await flush(3000);
 const a2=add('zzqx second');await w.document.dispatchEvent(new w.Event('x'));await new Promise(r=>setImmediate(r));const b1=add('plain second');
 await flush(3000);
 ok(hid(a1),'after: first A card is still hidden (known orphan: nothing can change it)');
 ok(!hid(keep)&&!hid(b1),'after: cards matching only the "new" keyword B are NOT hidden (B never reached the page)');
 ok(hid(a2),'after: a new card matching A is still hidden by A');
 console.log(fail?'FAILED '+fail:'PASS kw-config-frozen');process.exit(fail?1:0)})();
