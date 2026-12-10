// "Filtering..." hint: shown while the filter has hidden every card and more are being fetched; gone once a card is visible
// or the nudge budget is spent; vi/en by page language. Virtual clock, each scroll nudge => one continuation of hidden cards.
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
async function mk(lang){
  const dom=new JSDOM('<!doctype html><html lang="'+lang+'"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;let now=0,seq=0;const q=[];
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
  w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),16);
  w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  Object.defineProperty(w,'innerHeight',{value:500});
  let cards=0;const add=(t)=>{const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+t+' '+(++cards)+'</h3>';w.document.getElementById('c').appendChild(e)};
  for(let i=0;i<3;i++)add('zzqx video');
  w.eval(code);
  const flush=async(ms)=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}await new Promise(r=>setImmediate(r))}now=end;await new Promise(r=>setTimeout(r,5))};
  return {w,add,flush,hint:()=>w.document.getElementById('ytf-filtering')};
}
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
(async()=>{
 let s=await mk('vi');await s.flush(1000);
 ok(s.hint()&&s.hint().textContent==='Đang lọc…','vi: hint shown while every card is hidden');
 ok(s.hint()&&s.w.document.getElementById('ytf-fill').contains(s.hint()),'hint lives inside the spacer');
 s.add('visible title');await s.w.document.dispatchEvent(new s.w.Event('x'));await new Promise(r=>setImmediate(r));await s.flush(2000);
 ok(!s.hint(),'hint removed once a card is visible');
 s=await mk('en-US');await s.flush(1000);
 ok(s.hint()&&s.hint().textContent==='Filtering…','en: hint text');
 // budget spent (no continuation answers): hint goes away after 20 nudges
 await s.flush(30000);
 ok(!s.hint(),'hint removed when the nudge budget is spent');
 console.log(fail?'FAILED '+fail:'PASS hint');process.exit(fail?1:0)})();
