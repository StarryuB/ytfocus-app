// Partial hide: "Filtering..." hint vs a page where the keyword hides SOME cards. Rule in injection.js filteringHint(): the hint is only for "every card hidden so far";
// as soon as one card is visible there is no hint, the hidden card stays hidden, the visible one stays rendered. Run: NODE_PATH=<node_modules> node tools/hint-partial-test.js
// Rig note: live YouTube results rotate, so this case could not be built on the device (n/v there); this fixture is the check.
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const mkcode=kw=>src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kw}));
async function mk(kw,titles){
  const dom=new JSDOM('<!doctype html><html lang="en-US"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;let now=0,seq=0;const q=[];
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
  w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),16);
  w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  Object.defineProperty(w,'innerHeight',{value:500});
  const els=[];const add=(t)=>{const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+t+'</h3>';w.document.getElementById('c').appendChild(e);els.push(e);return e};
  titles.forEach(add);
  w.eval(mkcode(kw));
  let everHint=false;
  const flush=async(ms)=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}if(w.document.getElementById('ytf-filtering'))everHint=true;await new Promise(r=>setImmediate(r))}now=end;await new Promise(r=>setTimeout(r,5))};
  return {w,add,els,flush,hint:()=>w.document.getElementById('ytf-filtering'),ever:()=>everHint,hid:e=>e.classList.contains('ytf-keyword-hidden')};
}
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
(async()=>{
 // A: two cards at once, one matches
 let s=await mk(['zzqx'],['zzqx hidden one','plain visible two']);await s.flush(3000);
 ok(s.hid(s.els[0]),'A: matching card is hidden');
 ok(!s.hid(s.els[1]),'A: non-matching card stays visible');
 ok(!s.ever(),'A: no "Filtering..." hint at any step while one card is visible');
 // B: only the matching card first (hint), then the non-matching one arrives (hint goes, hidden one stays hidden)
 s=await mk(['zzqx'],['zzqx hidden one']);await s.flush(1000);
 ok(s.hid(s.els[0])&&!!s.hint(),'B: only a hidden card so far: hint shown');
 const v=s.add('plain visible two');await s.w.document.dispatchEvent(new s.w.Event('x'));await new Promise(r=>setImmediate(r));await s.flush(2000);
 ok(!s.hint(),'B: hint removed once the non-matching card is on the page');
 ok(s.hid(s.els[0])&&!s.hid(v),'B: first card still hidden, new card visible');
 // C: no keyword matches: nothing hidden, no hint, no spacer
 s=await mk(['qqqq'],['plain one','plain two']);await s.flush(3000);
 ok(!s.hid(s.els[0])&&!s.hid(s.els[1]),'C: no match: both cards visible');
 ok(!s.ever()&&!s.w.document.getElementById('ytf-fill'),'C: no hint, no spacer when nothing was hidden');
 console.log(fail?'FAILED '+fail:'PASS hint-partial');process.exit(fail?1:0)})();
