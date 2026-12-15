// the owner 2026-12-12: the nudge loop has no budget to refill. It keeps pulling continuations while every card is hidden and
// stops as soon as one unblocked card is visible.
// counts synthetic scroll nudges while every continuation adds only hidden cards
const fs=require('fs');const {JSDOM}=require('jsdom');
const path=require('path');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
const dom=new JSDOM('<!doctype html><html><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
const w=dom.window;
// virtual timers
let now=0,seq=0;const q=[];
w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
Object.defineProperty(w,'innerHeight',{value:500});
let nudges=0,cards=0;
function addCard(){const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>zzqx video '+(++cards)+'</h3>';w.document.getElementById('c').appendChild(e)}
for(let i=0;i<5;i++)addCard();
{const s=w.document.createElement('ytm-continuation-item-renderer');w.document.getElementById('c').appendChild(s);}
// YouTube simulation: each synthetic scroll event => one continuation adding 2 hidden cards (after 300ms)
w.addEventListener('scroll',ev=>{if(ev.isTrusted)return;nudges++;w.setTimeout(()=>{addCard();addCard()},300)});
w.eval(code);
const flush=async(ms)=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}await new Promise(r=>setImmediate(r))}now=end;await new Promise(r=>setTimeout(r,5))};
(async()=>{
 await flush(60000);
 if(nudges<=20){console.log('FAIL the loop stopped at '+nudges+' nudges with every card hidden');process.exit(1)}
 /* a card the filter does not hide: this is the "an unblocked video appeared" case */
 const ok=w.document.createElement('ytm-video-with-context-renderer'); ok.innerHTML='<h3>allowed video</h3>';
 w.document.getElementById('c').appendChild(ok);
 w.dispatchEvent(new w.Event('wheel'));
 await new Promise(r=>setImmediate(r));
 await flush(20000);
 const at=nudges;
 await flush(20000);
 if(nudges!==at){console.log('FAIL nudges continued after an unblocked card was visible: '+at+' -> '+nudges);process.exit(1)}
 console.log('PASS the loop stops once an unblocked card is visible (nudges='+at+')');
 process.exit(0)})();
