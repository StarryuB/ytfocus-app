/* Seeded fuzz of the CLEAN-UP invariants of the "Filtering..." hint (#ytf-filtering), the spacer (#ytf-fill) and the notices (#ytf-blocked-notice, #ytf-empty-notice) when the blocking state changes. REAL injection.js in jsdom, VIRTUAL clock.
   Pages are SYNTHETIC DOM (same shapes as dom-fuzz-hint-cleanup.js / search-notice-hint-overlap-test.mjs; NOT real captures). NOT covered: watch related list, desktop, real YouTube timing/network, hideRecommended/hideHome, docRemoved (Kotlin-cut) state, a keyword change while the page is open (by design the page keeps its old CFG).
   Transitions (ops): all cards match -> exactly one visible -> none match; late continuation hidden / visible (a word that only matches after a continuation); remove visible; clear; replace; SPA nav (blocked / clean query) + yt-navigate-finish; idle 50 ms - 6 s.
   20 % of seeds start with an EMPTY keyword list: nothing may ever be hidden, no hint, no spacer, no notice.
   SETTLED tick = a tick >= 600 virtual ms after the last DOM op (timer ticks and the end of every idle included). Invariants at a settled tick:
     H1 hint => at least one card, none visible (visible = card without .ytf-keyword-hidden), at least one hidden (pin 3fa6c293: hint only while every card is hidden)
     H2 hint, spacer: at most one node each; notices: at most one of each; hint never together with a notice (every tick, not only settled)
     H3 empty notice => at least one card and none visible (it is only for "everything hidden", never for an empty box)
     H4 blocked notice => the search query holds a keyword (and keywords exist) OR cards exist and none is visible
     H5 spacer => at least one .ytf-keyword-hidden
     H6 judge: with keywords a card is hidden iff its text holds the keyword; with an empty list nothing is hidden
   Coverage counters (a PASS is vacuous without them): settled ticks, hint / empty / blocked / spacer settled ticks, transitions all->one->none seen, empty-keyword runs.
   Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-hint-cleanup.js [seeds=100] [firstSeed=1]   (INJ=<injection.js>; MUT=1..4 breaks one clean-up path in a copy of injection.js, the harness must then FAIL:
     1 notice guard in filteringHint, 2 hint not removed when a card is visible, 3 empty notice not removed when no longer empty, 4 spacer not removed when nothing is hidden)  */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');let src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
if(process.env.MUT){const M={
1:["if (document.getElementById('ytf-blocked-notice') || document.getElementById(EMPTY_ID)) { if (h) f.removeChild(h); return; }","if (document.getElementById('ytf-blocked-notice') || document.getElementById(EMPTY_ID)) { return; }"],
2:["if (visible > 0 || fillTotal >= FILL_MAX_TOTAL || fillTries >= 6) { if (h) f.removeChild(h); return; }","if (visible > 0) return; if (fillTotal >= FILL_MAX_TOTAL || fillTries >= 6) { if (h) f.removeChild(h); return; }"],
3:["emptySince = 0;\n      if (old && old.parentNode) old.parentNode.removeChild(old);\n      return;","emptySince = 0;\n      return;"],
4:["if (!document.querySelector('.ytf-keyword-hidden')) { removeFill(); fillTries = 0; return; }","if (!document.querySelector('.ytf-keyword-hidden')) { fillTries = 0; return; }"]}[process.env.MUT];
 if(!M||src.split(M[0]).length!==2){console.log('MUT: text not found exactly once');process.exit(2)}src=src.replace(M[0],M[1]);console.log('MUT='+process.env.MUT+' applied')}
const SEEDS=+(process.argv[2]||100),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const tick=()=>new Promise(r=>setImmediate(r));
const KW='zzqx';
const sCard=(t)=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>';
const hCard=(t,i)=>'<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=v'+i+'"><h3 class="media-item-headline">'+t+'</h3></a></ytm-media-item></ytm-rich-item-renderer>';
let totalTicks=0,viol=[],cov={settled:0,sHint:0,sEmpty:0,sBlocked:0,sSpacer:0,sHidden:0,sAllHiddenCards:0,sOneVisible:0,emptyKwRuns:0,seeds:0,ticks:0,hintTicks:0,blockedTicks:0,emptyTicks:0,hintAndNoticeNever:0,runsWithHint:0,runsWithBlocked:0,runsWithEmpty:0,throws:0};
async function one(seed){
  const r=rng(seed*2654435761),pick=a=>a[Math.floor(r()*a.length)],ri=(a,b)=>a+Math.floor(r()*(b-a+1));
  const page=r()<0.5?'search':'home';const EKW=r()<0.2;if(EKW)cov.emptyKwRuns++;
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
  let lastOp=-1e9,stA=0,stO=0;const CARD=page==='search'?'ytm-video-with-context-renderer':'ytm-rich-item-renderer';
  const fail=(where,msg)=>{cov.violTicks=(cov.violTicks||0)+1;if(viol.length<12)viol.push('seed '+seed+' '+page+(EKW?' emptyKW':'')+' t='+now+'ms after '+where+': '+msg+' ops='+log.join(' > '))};
  function check(where,force){ticks++;const hs=d.querySelectorAll('#ytf-filtering').length,bs=d.querySelectorAll('#ytf-blocked-notice').length,es=d.querySelectorAll('#ytf-empty-notice').length,sp=d.querySelectorAll('#ytf-fill').length;
    const h=hs>0,b=bs>0,e=es>0;if(h)cov.hintTicks++,sawH=true;if(b)cov.blockedTicks++,sawB=true;if(e)cov.emptyTicks++,sawE=true;
    let ok=true;
    if(h&&(b||e)){fail(where,'hint together with notice (blocked='+b+' empty='+e+')');ok=false}
    if(hs>1||bs>1||es>1||sp>1){fail(where,'duplicate node hint='+hs+' blocked='+bs+' empty='+es+' spacer='+sp);ok=false}
    if(force||now-lastOp>=600){
      const cards=[...d.querySelectorAll(CARD)],hid=cards.filter(c=>c.classList.contains('ytf-keyword-hidden')),vis=cards.length-hid.length,anyHidden=d.querySelectorAll('.ytf-keyword-hidden').length>0;
      cov.settled++;if(h)cov.sHint++;if(e)cov.sEmpty++;if(b)cov.sBlocked++;if(sp)cov.sSpacer++;if(anyHidden)cov.sHidden++;if(cards.length&&!vis)cov.sAllHiddenCards++;if(vis===1&&hid.length)cov.sOneVisible++;
      if(h&&!(cards.length>0&&vis===0&&anyHidden)){fail(where,'H1 hint with cards='+cards.length+' visible='+vis+' hidden='+hid.length);ok=false}
      if(e&&!(cards.length>0&&vis===0)){fail(where,'H3 empty notice with cards='+cards.length+' visible='+vis);ok=false}
      if(b){const qy=decodeURIComponent((w.location.search.match(/search_query=([^&]*)/)||[])[1]||'').toLowerCase();const qb=!EKW&&qy.indexOf(KW)>=0;if(!(qb||(cards.length>0&&vis===0))){fail(where,'H4 blocked notice, query="'+qy+'" cards='+cards.length+' visible='+vis);ok=false}}
      if(sp&&!anyHidden){fail(where,'H5 spacer with nothing hidden');ok=false}
      for(const c of cards){const m=c.textContent.indexOf(KW)>=0,hh=c.classList.contains('ytf-keyword-hidden');if(hh!==(m&&!EKW)){fail(where,'H6 judge: card "'+c.textContent.trim().slice(0,20)+'" hidden='+hh+' kwText='+m+' emptyKW='+EKW);ok=false;break}}
    }
    return ok}
  const flush=async ms=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){cov.throws++}await tick();check('timer@'+now)}now=end;await tick();check('idle')};
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:EKW?[]:[KW],hideChannels:[],showKeywords:[],showChannels:[]})));
  await flush(50);
  const B=()=>d.querySelector(box);let n=0;
  const hid=()=>cardF(KW+' x'+(n++),n),vis=()=>cardF('meo '+(n++),n);
  const html2=(k,a)=>Array.from({length:k},a).join('');
  const OPS={
    one_visible:()=>{B().innerHTML=html2(ri(1,3),hid)+vis()},
    all_visible:()=>{B().innerHTML=html2(ri(1,3),vis)},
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
    else{lastOp=now;try{OPS[op]()}catch(e){log.push('(op threw '+e.message.slice(0,40)+')')}await tick();check('op:'+op);await flush(pick([0,60,200,700]))}
  }
  await flush(8000);check('final',true);
  cov.seeds++;cov.ticks+=ticks;if(sawH)cov.runsWithHint++;if(sawB)cov.runsWithBlocked++;if(sawE)cov.runsWithEmpty++;
  w.close();
}
(async()=>{const t=Date.now();for(let s=FIRST;s<FIRST+SEEDS;s++)await one(s);
 cov.hintAndNoticeNever=cov.ticks-(cov.violTicks||0);
 console.log('seeds',SEEDS,'ticks',cov.ticks,'coverage',JSON.stringify(cov),(Date.now()-t)+' ms');
 viol.forEach(v=>console.log('VIOLATION',v));
 console.log((cov.violTicks||0)?'FAIL dom-fuzz-hint-cleanup: '+cov.violTicks+' violating tick(s), first '+viol.length+' shown':'PASS dom-fuzz-hint-cleanup');process.exit(cov.violTicks?1:0)})();
