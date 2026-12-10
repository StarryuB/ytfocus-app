// Rig finding (ccajob18, dark theme): the "Filtering..." hint blinked off once (~0.7 s: off 2.41 s, on 3.12 s, gone 6.74 s)
// when a continuation landed. Cause: YouTube recycles card elements - the framework resets the class string, so one of
// our hidden cards loses .ytf-keyword-hidden a frame before the observer re-hides it; its data-ytf-kw/data-ytf-auto mark
// is still there. filteringHint counted cards-minus-hidden, saw a "visible" card, removed the hint, then re-added it.
// Fix pinned here: a marked card is not visible content. jsdom, virtual clock, rAF stubbed SLOW (500 ms) to stand in for
// main-thread jank during a continuation render; the 400 ms markDirty backstop re-hides the card, as on device.
// Run: node tools/hint-flicker-recycled-test.js [injection.js]
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
async function mk(){
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;let now=0,seq=0;const q=[];
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
  w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),500);   /* a busy frame during the continuation render */
  w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  Object.defineProperty(w,'innerHeight',{value:500});
  let cards=0;const add=(t)=>{const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+t+' '+(++cards)+'</h3>';w.document.getElementById('c').appendChild(e);return e};
  for(let i=0;i<3;i++)add('zzqx video');
  w.eval(code);
  const flush=async(ms)=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}await new Promise(r=>setImmediate(r))}now=end;await new Promise(r=>setTimeout(r,5))};
  return {w,add,flush,hint:()=>w.document.getElementById('ytf-filtering')};
}
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
(async()=>{
 const s=await mk();await s.flush(600);
 ok(!!s.hint(),'setup: hint shown while every card is hidden');
 const cards=s.w.document.querySelectorAll('ytm-video-with-context-renderer');
 ok(cards[0].getAttribute('data-ytf-kw')==='1'&&cards[0].classList.contains('ytf-keyword-hidden'),'setup: card 1 hidden with its data-ytf-kw mark');
 /* the framework resets the class string of two recycled cards (marks kept): one keyword-hidden, one re-stamped auto */
 cards[0].classList.remove('ytf-keyword-hidden');
 cards[1].setAttribute('data-ytf-auto','1');cards[1].removeAttribute('data-ytf-kw');cards[1].classList.remove('ytf-keyword-hidden');
 let blinked=false;
 for(let i=0;i<12;i++){await s.flush(50);if(!s.hint())blinked=true;}   /* the nudge-cycle ensureFill passes while the recycled cards await re-judging */
 ok(!blinked,'no blink: a recycled card that lost its class but keeps its data-ytf mark is not visible content (hint stays through every pass)');
 await s.flush(1500);  /* re-judged: keyword text still matches, both hidden again */
 ok(cards[0].classList.contains('ytf-keyword-hidden')&&cards[1].classList.contains('ytf-keyword-hidden'),'control: both recycled cards re-hidden after re-judging');
 ok(!!s.hint(),'hint still shown after the re-judge (it never went away)');
 s.add('a perfectly fine video');await s.flush(2500);
 ok(!s.hint(),'control: a genuinely visible card (no marks) still removes the hint');
 console.log(fail?'FAILED '+fail:'PASS no blink on recycled cards');process.exit(fail?1:0)})();
