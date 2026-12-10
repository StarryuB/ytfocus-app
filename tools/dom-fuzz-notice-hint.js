/* Seeded fuzz of the notice/hint INVARIANT: #ytf-filtering (the "Filtering..." hint) and a notice (#ytf-blocked-notice on /results, #ytf-empty-notice on home) must NEVER exist at the same tick.
   Extends search-notice-hint-overlap-test.mjs (static, 2 scenes) to random sequences on REAL injection.js in jsdom with a VIRTUAL clock (setTimeout, rAF, Date.now), so 3 s notice delays cost no real time.
   Pages (synthetic DOM, same shapes as the static test; NOT real captured pages): search = ytm-search > ytm-section-list-renderer > ytm-item-section-renderer > ytm-video-with-context-renderer;
   home = ytm-browse > ytm-rich-grid-renderer > ytm-rich-item-renderer > ytm-media-item. NOT covered: watch related list (needs more app state), desktop, real YouTube timing/network, hideRecommended/hideHome states.
   Op alphabet: hide all, hide some, late continuation (hidden or visible), remove visible cards, clear, replace, SPA search navigation (blocked query / clean query) + yt-navigate-finish, idle time 50 ms - 6 s.
   A "tick" = after every timer callback the script fires, after every op, and after a macrotask drain (MutationObserver callbacks included). Coverage counters prove both sides appear (hint-ticks, blocked-ticks, empty-ticks, never-both).
   Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-notice-hint.js [seeds=60] [firstSeed=1]   (INJ=<injection.js>; MUT=1 deletes the notice guard in filteringHint, the harness must then FAIL = it can see the bug)  */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');let src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
if(process.env.MUT){const g="if (document.getElementById('ytf-blocked-notice') || document.getElementById(EMPTY_ID)) { if (h) f.removeChild(h); return; }";if(src.split(g).length!==2){console.log('MUT: guard text not found exactly once');process.exit(2)}src=src.replace(g,'/*mutant: guard removed*/')}
const SEEDS=+(process.argv[2]||60),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const tick=()=>new Promise(r=>setImmediate(r));
const KW='zzqx';
const sCard=(t)=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>';
const hCard=(t,i)=>'<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=v'+i+'"><h3 class="media-item-headline">'+t+'</h3></a></ytm-media-item></ytm-rich-item-renderer>';
let totalTicks=0,viol=[],cov={seeds:0,ticks:0,hintTicks:0,blockedTicks:0,emptyTicks:0,hintAndNoticeNever:0,runsWithHint:0,runsWithBlocked:0,runsWithEmpty:0,throws:0};
async function one(seed){
  const r=rng(seed*2654435761),pick=a=>a[Math.floor(r()*a.length)],ri=(a,b)=>a+Math.floor(r()*(b-a+1));
  const page=r()<0.5?'search':'home';
  const url=page==='search'?'https://m.youtube.com/results?search_query=piano':'https://m.youtube.com/';
  const cardF=page==='search'?sCard:hCard;
  const box=page==='search'?'ytm-item-section-renderer':'ytm-rich-grid-renderer';
  const html='<!doctype html><html lang="'+(r()<0.3?'vi':'en')+'"><head></head><body><ytm-app>'+(page==='search'?'<ytm-search><ytm-section-list-renderer><ytm-item-section-renderer></ytm-item-section-renderer></ytm-section-list-renderer></ytm-search>':'<ytm-browse><ytm-rich-grid-renderer></ytm-rich-grid-renderer></ytm-browse>')+'</ytm-app></body></html>';
  const vc=new VirtualConsole();
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});const w=dom.window,d=w.document;
  let now=0,seq=0;const q=[];const t0=Date.now();
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
  w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),16);
  w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  w.Date.now=()=>1e12+now;
  Object.defineProperty(w,'innerHeight',{value:500});
  let ticks=0,sawH=false,sawB=false,sawE=false;
  const hint=()=>d.getElementById('ytf-filtering'),bn=()=>d.getElementById('ytf-blocked-notice'),en=()=>d.getElementById('ytf-empty-notice');
  const log=[];
  function check(where){ticks++;const h=!!hint(),b=!!bn(),e=!!en();if(h)cov.hintTicks++,sawH=true;if(b)cov.blockedTicks++,sawB=true;if(e)cov.emptyTicks++,sawE=true;
    if(h&&(b||e)){cov.violTicks=(cov.violTicks||0)+1;if(viol.length<12)viol.push('seed '+seed+' '+page+' t='+now+'ms after '+where+': hint='+h+' blocked='+b+' empty='+e+' ops='+log.join(' > '));return false}return true}
  const flush=async ms=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){cov.throws++}await tick();check('timer@'+now)}now=end;await tick();check('idle')};
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:[KW],hideChannels:[],showKeywords:[],showChannels:[]})));
  await flush(50);
  const B=()=>d.querySelector(box);let n=0;
  const hid=()=>cardF(KW+' x'+(n++),n),vis=()=>cardF('meo '+(n++),n);
  const html2=(k,a)=>Array.from({length:k},a).join('');
  const OPS={
    hide_all:()=>{B().innerHTML=html2(ri(1,4),hid)},
    hide_some:()=>{B().innerHTML=html2(ri(1,3),hid)+html2(ri(1,2),vis)},
    late_hidden:()=>B().insertAdjacentHTML('beforeend',html2(ri(1,3),hid)),
    late_visible:()=>B().insertAdjacentHTML('beforeend',html2(ri(1,2),vis)),
    remove_visible:()=>{[...B().children].filter(c=>!/zzqx/.test(c.textContent)).forEach(c=>c.remove())},
    clear:()=>{B().innerHTML=''},
    nav:()=>{const qy=page==='search'?pick(['piano','zzqx guitar','jazz',KW]):'';const u=page==='search'?'/results?search_query='+encodeURIComponent(qy):'/';w.history.pushState({},'',u);w.dispatchEvent(new w.Event('yt-navigate-finish'))}
  };
  const names=Object.keys(OPS);const steps=ri(6,14);
  for(let s=0;s<steps;s++){
    const op=r()<0.45?'idle':pick(names);log.push(op);
    if(op==='idle'){await flush(pick([50,120,400,1000,3100,6000]))}
    else{try{OPS[op]()}catch(e){log.push('(op threw '+e.message.slice(0,40)+')')}await tick();check('op:'+op);await flush(pick([0,60,200,700]))}
  }
  await flush(8000);
  cov.seeds++;cov.ticks+=ticks;if(sawH)cov.runsWithHint++;if(sawB)cov.runsWithBlocked++;if(sawE)cov.runsWithEmpty++;
  w.close();
}
(async()=>{const t=Date.now();for(let s=FIRST;s<FIRST+SEEDS;s++)await one(s);
 cov.hintAndNoticeNever=cov.ticks-(cov.violTicks||0);
 console.log('seeds',SEEDS,'ticks',cov.ticks,'coverage',JSON.stringify(cov),(Date.now()-t)+' ms');
 viol.forEach(v=>console.log('VIOLATION',v));
 console.log((cov.violTicks||0)?'FAIL dom-fuzz-notice-hint: '+cov.violTicks+' violating tick(s), first '+viol.length+' shown':'PASS dom-fuzz-notice-hint');process.exit(cov.violTicks?1:0)})();
