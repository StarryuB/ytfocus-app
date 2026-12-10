// Refill: after the 20-nudge budget is spent, a real user gesture (wheel/touch/key) refills it.
// Fill budget: at most 20 synthetic scroll nudges (= continuation requests) per page while every continuation adds only hidden cards.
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
// YouTube simulation: each synthetic scroll event => one continuation adding 2 hidden cards (after 300ms)
w.addEventListener('scroll',ev=>{if(ev.isTrusted)return;nudges++;w.setTimeout(()=>{addCard();addCard()},300)});
w.eval(code);
const flush=async(ms)=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}await new Promise(r=>setImmediate(r))}now=end;await new Promise(r=>setTimeout(r,5))};
(async()=>{
 await flush(60000);
 const spent=nudges;
 if(spent!==20){console.log('FAIL budget not spent first: '+spent);process.exit(1)}
 await flush(10000);
 if(nudges!==spent){console.log('FAIL nudges continued without gesture: '+nudges);process.exit(1)}
 for(const ev of ['wheel','touchstart','keydown']){
   const before=nudges;
   w.dispatchEvent(new w.Event(ev));   // real user gesture
   addCard();                          // YouTube answers the user's scroll with a continuation
   await new Promise(r=>setImmediate(r)); // let the MutationObserver callback run and queue its timers
   await flush(60000);
   const d=nudges-before;
   if(d<1||d>20){console.log('FAIL '+ev+' refill gave '+d+' nudges (want 1..20)');process.exit(1)}
   console.log(ev+' refill nudges='+d);
 }
 console.log('PASS refill by user gesture, capped again at 20');
 process.exit(0)})();
