// Overlap contract for the "Filtering..." hint (#ytf-filtering) and the two notices, as fixed in 7198af2e and the earlier blocked-notice fix:
//  - "Results hidden" notice (#ytf-blocked-notice, search page, results container present) never coexists with the hint
//  - one-line empty-state notice (#ytf-empty-notice, Home/Subs/Watch-related, after >= 3 s of emptiness) never coexists with the hint; a live hint is dropped the moment it goes up
//  - controls: hint alone while every card is hidden and no notice is possible; one of two hidden: neither notice nor hint
// There is no positional logic in the fix (it removes the hint, it does not move it), so the assertions are about presence at every step, not offsets.
// Rig note: z22b (ebb7f984 line) predates the fix and showed both together (shot hint_sanity_light_t02_H.png). Run: NODE_PATH=<node_modules with jsdom> node tools/hint-overlap-test.js
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
async function mk(url,html,cardTag,parentSel,titles){
  const dom=new JSDOM('<!doctype html><html lang="en-US"><body>'+html+'</body></html>',{url,runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;let now=0,seq=0;const q=[];const t0=Date.now();
  w.Date.now=()=>t0+now;
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
  w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),16);
  w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  Object.defineProperty(w,'innerHeight',{value:500});
  const els=[];const add=t=>{const e=w.document.createElement(cardTag);e.innerHTML='<h3>'+t+'</h3>';w.document.querySelector(parentSel).appendChild(e);els.push(e);return e};
  titles.forEach(add);
  w.eval(code);
  const st={hintSteps:0,bothSteps:0,hintAt:[],noticeAt:[]};
  const g=id=>w.document.getElementById(id);
  const flush=async(ms)=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}
      const h=!!g('ytf-filtering'),nt=!!(g('ytf-blocked-notice')||g('ytf-empty-notice'));
      if(h)st.hintSteps++;if(h&&nt)st.bothSteps++;if(h)st.hintAt.push(now);if(nt&&!st.noticeAt.length)st.noticeAt.push(now);
      await new Promise(r=>setImmediate(r))}now=end;await new Promise(r=>setTimeout(r,5))};
  return {w,add,els,flush,st,g,hid:e=>e.classList.contains('ytf-keyword-hidden')};
}
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const SEARCH='https://m.youtube.com/results?search_query=x',HOME='https://m.youtube.com/';
const R='<ytm-search><ytm-section-list-renderer id="r"></ytm-section-list-renderer></ytm-search>';
(async()=>{
 // S1: search page, results container present, every card hidden: notice, never the hint
 let s=await mk(SEARCH,R,'ytm-video-with-context-renderer','#r',['zzqx one','zzqx two','zzqx three']);await s.flush(4000);
 ok(!!s.g('ytf-blocked-notice'),'S1: "Results hidden" notice is up');
 ok(!s.g('ytf-filtering'),'S1: no hint while the notice is up');
 ok(s.st.bothSteps===0,'S1: hint and notice never present together ('+s.st.bothSteps+' steps)');
 ok(s.st.hintAt.every(t=>t<=s.st.noticeAt[0]),'S1: any hint step is before the notice went up (hint steps at '+s.st.hintAt.join(',')+' ms, notice at '+s.st.noticeAt[0]+' ms)');
 // S2 control: no results container => no notice possible, every card hidden: hint alone
 s=await mk(SEARCH,'<div id="c"></div>','ytm-video-with-context-renderer','#c',['zzqx one','zzqx two']);await s.flush(1000);
 ok(!!s.g('ytf-filtering')&&!s.g('ytf-blocked-notice'),'S2 control: hint shown alone when no notice can be shown');
 // S3: search page, one of two hidden: neither notice nor hint
 s=await mk(SEARCH,R,'ytm-video-with-context-renderer','#r',['zzqx hidden','plain visible']);await s.flush(4000);
 ok(s.hid(s.els[0])&&!s.hid(s.els[1]),'S3: one hidden, one visible');
 ok(!s.g('ytf-blocked-notice')&&!s.g('ytf-empty-notice')&&s.st.hintSteps===0,'S3: no notice, no hint');
 // S4: notice goes up while a hint is live: empty-state notice on Home after >= 3 s
 s=await mk(HOME,'<ytm-browse><ytm-rich-grid-renderer id="g"></ytm-rich-grid-renderer></ytm-browse>','ytm-rich-item-renderer','#g',['zzqx a','zzqx b']);
 await s.flush(1500);
 const hintBefore=!!s.g('ytf-filtering');
 await s.flush(4000);
 console.log('   S4 info: hint live before 3 s = '+hintBefore+', hint steps '+s.st.hintSteps+', empty notice at '+s.st.noticeAt[0]+' ms');
 ok(!!s.g('ytf-empty-notice'),'S4: empty-state notice is up after >= 3 s of emptiness');
 ok(!s.g('ytf-filtering'),'S4: hint gone once the empty-state notice is up');
 ok(s.st.bothSteps===0,'S4: hint and empty-state notice never present together ('+s.st.bothSteps+' steps)');
 // S4b: continuations keep arriving (each hidden batch resets the nudge budget), so the hint is still live when the 3 s empty-state notice is due
 s=await mk(HOME,'<ytm-browse><ytm-rich-grid-renderer id="g"></ytm-rich-grid-renderer></ytm-browse>','ytm-rich-item-renderer','#g',['zzqx a']);
 for(let i=0;i<14;i++){await s.flush(300);s.add('zzqx more '+i);await s.w.document.dispatchEvent(new s.w.Event('x'));await new Promise(r=>setImmediate(r))}
 await s.flush(1500);
 console.log('   S4b info: hint steps '+s.st.hintSteps+', last hint at '+s.st.hintAt[s.st.hintAt.length-1]+' ms, empty notice at '+s.st.noticeAt[0]+' ms');
 ok(s.st.hintAt.some(t=>t>2500),'S4b: hint is still live at 2.5 s (setup check: continuations keep it alive until the notice is due)');
 ok(!!s.g('ytf-empty-notice')&&!s.g('ytf-filtering'),'S4b: empty-state notice up, hint gone');
 ok(s.st.bothSteps===0,'S4b: hint and empty-state notice never present together ('+s.st.bothSteps+' steps)');
 // S5: Home, one of two hidden: no empty notice, no hint
 s=await mk(HOME,'<ytm-browse><ytm-rich-grid-renderer id="g"></ytm-rich-grid-renderer></ytm-browse>','ytm-rich-item-renderer','#g',['zzqx a','plain b']);await s.flush(6000);
 ok(!s.g('ytf-empty-notice')&&!s.g('ytf-filtering'),'S5: Home with one visible card: no notice, no hint');
 console.log(fail?'FAILED '+fail:'PASS hint-overlap');process.exit(fail?1:0)})();
