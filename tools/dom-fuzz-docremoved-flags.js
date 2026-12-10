/* Seeded fuzz of docRemoved (the Kotlin layer cut items out of THIS document: window.ytInitialData.ytfRemoved > 0, counted only while path+search equals the document's own URL), of the hideHome / hideSubscriptions / hideRecommended
   branches of the empty notice, and of nodes REMOVED FROM THE DOM mid-run by the page (hint, spacer, notice, whole card box). REAL injection.js in jsdom, VIRTUAL clock (setTimeout, rAF, Date.now).
   Pages are SYNTHETIC DOM (NOT real captures): search (ytm-search > section-list > item-section), home and subs (ytm-browse > rich-grid), watch (slim-video-metadata + watch-next related-items > lazy-list > ytm-compact-video-renderer).
   NOT covered: desktop ytd-*, real YouTube timing/network, a keyword change while the page is open (by design the page keeps its old CFG), Kotlin side of ytfRemoved (only its value in the page is simulated).
   Ops: card ops (hide all / some / one visible / all visible / late hidden / late visible / remove visible / clear), data_arrive (ytInitialData.ytfRemoved = N, followed by a DOM nudge: the checks run on mutations), data_clear, SPA nav (same-type URL variants, and away to a non-feed URL),
        kill_hint, kill_fill, kill_notice, kill_box (the page throws the card box away) + rebuild, idle 50 ms - 6 s.   Seeds: 15 % empty keyword list; each of hideHome / hideSubscriptions / hideRecommended on in 25 %; ytfRemoved>0 from the start in 30 %.
   SETTLED tick = >= 600 virtual ms after the last op. Invariants (settled unless said):  effRm = ytfRemoved>0 and the URL path+search is still the document's own.
     H1 hint => cards exist, none visible, something hidden, page is a feed page (home/subs/explore/results)     H2 <=1 node of each id, hint never with a notice (every tick)     H5 spacer => something hidden
     H3 empty notice => its previous sibling is the card box (rich-grid / related-items) AND (cards>0 and none visible, OR cards==0 and (effRm or a watch lazy-list with no children))
     H4 blocked notice => query holds a keyword, OR cards>0 and none visible, OR (effRm and cards==0)     H6 judge: hidden <=> text holds the keyword (empty list: nothing hidden)
     F1 no empty notice on home with hideHome, on subs with hideSubscriptions, on watch with hideRecommended     H8 spacer => path is a feed page
     O1 hint's parent is #ytf-fill; #ytf-fill is the last element child of body     O2 no throw anywhere (timers, mutation callbacks)
     L1 (liveness, >= 4000 ms after the last op) keywords exist, page type matches the URL, not hidden by a flag: empty-ish box (cards>0 none visible / cards==0 with effRm / empty watch lazy-list) => empty notice exists; search: effRm and no cards => blocked notice exists
   Coverage counters are printed (a PASS is vacuous without them).
   Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-docremoved-flags.js [seeds=100] [firstSeed=1]  (INJ=<injection.js>; MUT=5..9 break one path in a copy, the harness must FAIL:
     5 docRemoved ignores the URL, 6 emptyBox ignores hideHome, 7 ensureFill keeps the spacer on a non-feed page, 8 emptyBox ignores hideRecommended, 9 empty notice ignores docRemoved)  */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');let src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
if(process.env.MUT){const M={
5:["if (location.pathname + location.search !== DOC_URL) return 0;",""],
6:["if (root.classList.contains('ytf-hide-home')) return null;",""],
7:["if (!topicActive || !isFeedPage() || blockedShown || !document.body) { removeFill(); fillTries = 0; return; }","if (!topicActive || !isFeedPage() || blockedShown || !document.body) { fillTries = 0; return; }"],
8:["if (root.classList.contains('ytf-hide-recommended') || !document.querySelector","if (!document.querySelector"],
9:["if (!empty && docRemoved()) empty = true;",""]}[process.env.MUT];
 if(!M||src.split(M[0]).length!==2){console.log('MUT: text not found exactly once');process.exit(2)}src=src.replace(M[0],M[1]);console.log('MUT='+process.env.MUT+' applied')}
const SEEDS=+(process.argv[2]||100),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const tick=()=>new Promise(r=>setImmediate(r));
const KW='zzqx';
const CARDS='ytm-video-with-context-renderer,ytm-rich-item-renderer,ytm-compact-video-renderer';
const mk={search:t=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>',
 home:(t,i)=>'<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=v'+i+'"><h3 class="media-item-headline">'+t+'</h3></a></ytm-media-item></ytm-rich-item-renderer>',
 watch:t=>'<ytm-compact-video-renderer><h3>'+t+'</h3></ytm-compact-video-renderer>'};
mk.subs=mk.home;
const URLS={search:'/results?search_query=piano',home:'/',subs:'/feed/subscriptions',watch:'/watch?v=abc'};
const NAVS={search:['/results?search_query=piano','/results?search_query='+encodeURIComponent(KW+' guitar'),'/results?search_query=jazz','/watch?v=n1'],home:['/','/watch?v=n1','/channel/x'],subs:['/feed/subscriptions','/watch?v=n1'],watch:['/watch?v=a','/watch?v=b','/channel/x']};
const SHELL={search:'<ytm-search><ytm-section-list-renderer><ytm-item-section-renderer></ytm-item-section-renderer></ytm-section-list-renderer></ytm-search>',
 home:'<ytm-browse><ytm-rich-grid-renderer></ytm-rich-grid-renderer></ytm-browse>',
 watch:'<ytm-slim-video-metadata-section-renderer></ytm-slim-video-metadata-section-renderer><ytm-single-column-watch-next-results-renderer><div section-identifier="related-items"><lazy-list></lazy-list></div></ytm-single-column-watch-next-results-renderer>'};
SHELL.subs=SHELL.home;
const BOXSEL={search:'ytm-item-section-renderer',home:'ytm-rich-grid-renderer',subs:'ytm-rich-grid-renderer',watch:'lazy-list'};
let viol=[],cov={seeds:0,ticks:0,settled:0,hintS:0,emptyS:0,blockedS:0,spacerS:0,rmEffS:0,rmStaleS:0,flagHiddenS:0,liveChecked:0,liveNoticeSeen:0,kills:0,killBoxSettled:0,emptyKw:0,pages:{search:0,home:0,subs:0,watch:0},throws:0,viol:0};
const typeOf=p=>p==='/'?'home':p.indexOf('/feed/subscriptions')===0?'subs':p.indexOf('/watch')===0?'watch':p.indexOf('/results')===0?'search':'other';
async function one(seed){
  const r=rng(seed*2654435761),pick=a=>a[Math.floor(r()*a.length)],ri=(a,b)=>a+Math.floor(r()*(b-a+1));
  const page=pick(['search','home','subs','watch']);cov.pages[page]++;
  const EKW=r()<0.15;if(EKW)cov.emptyKw++;
  const flags={hideHome:r()<0.25,hideSubscriptions:r()<0.25,hideRecommended:r()<0.25};
  const rm0=r()<0.3?ri(1,5):0;
  const url='https://m.youtube.com'+URLS[page];const own=URLS[page];
  const vc=new VirtualConsole();vc.on('jsdomError',()=>{cov.throws++;thrown.push('jsdomError')});const thrown=[];
  const html='<!doctype html><html lang="en"><head></head><body><ytm-app>'+SHELL[page]+'</ytm-app></body></html>';
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});const w=dom.window,d=w.document;
  if(rm0)w.ytInitialData={ytfRemoved:rm0};
  let now=0,seq=0;const q=[];
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};
  w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),16);
  w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  w.Date.now=()=>1e12+now;Object.defineProperty(w,'innerHeight',{value:500});
  w.addEventListener('error',()=>{cov.throws++;thrown.push('window error')});
  const log=[];let ticks=0,lastOp=0;
  const fail=(where,msg)=>{cov.viol++;if(viol.length<12)viol.push('seed '+seed+' '+page+(EKW?' emptyKW':'')+' flags='+Object.keys(flags).filter(k=>flags[k]).join(',')+' rm0='+rm0+' t='+now+'ms after '+where+': '+msg+' ops='+log.join(' > '))};
  const BOX=()=>d.querySelector(BOXSEL[page]);
  function check(where,force){ticks++;
    const hs=d.querySelectorAll('#ytf-filtering').length,bs=d.querySelectorAll('#ytf-blocked-notice').length,es=d.querySelectorAll('#ytf-empty-notice').length,sp=d.querySelectorAll('#ytf-fill').length;
    if(hs>1||bs>1||es>1||sp>1)fail(where,'H2 duplicate hint='+hs+' blocked='+bs+' empty='+es+' spacer='+sp);
    if(hs&&(bs||es))fail(where,'H2 hint together with notice');
    if(!force&&now-lastOp<600)return;
    cov.settled++;
    const p=w.location.pathname,ty=typeOf(p),own2=w.location.pathname+w.location.search,effRm=!!(w.ytInitialData&&+w.ytInitialData.ytfRemoved>0&&own2===own);
    const stale=!!(w.ytInitialData&&+w.ytInitialData.ytfRemoved>0&&own2!==own);
    if(effRm)cov.rmEffS++;if(stale)cov.rmStaleS++;
    const cards=[...d.querySelectorAll(CARDS)],hid=cards.filter(c=>c.classList.contains('ytf-keyword-hidden')),vis=cards.length-hid.length,anyHidden=d.querySelector('.ytf-keyword-hidden')!==null;
    const feed=['home','subs','search'].includes(ty)||p.indexOf('/feed/explore')===0||p.indexOf('/feed/trending')===0;
    const h=d.getElementById('ytf-filtering'),b=d.getElementById('ytf-blocked-notice'),e=d.getElementById('ytf-empty-notice'),f=d.getElementById('ytf-fill');
    if(h)cov.hintS++;if(e)cov.emptyS++;if(b)cov.blockedS++;if(f)cov.spacerS++;
    if(h&&!(cards.length>0&&vis===0&&anyHidden&&feed))fail(where,'H1 hint cards='+cards.length+' visible='+vis+' anyHidden='+anyHidden+' feed='+feed+' path='+p);
    if(f&&!anyHidden)fail(where,'H5 spacer with nothing hidden');
    if(f&&!feed)fail(where,'H8 spacer on non-feed path '+p);
    if(h&&h.parentNode!==f)fail(where,'O1 hint not inside spacer');
    if(f&&f!==d.body.lastElementChild)fail(where,'O1 spacer is not the last child of body');
    if(e){const bx=e.previousElementSibling,bc=bx?[...bx.querySelectorAll(CARDS)]:[],bv=bc.filter(c=>!c.classList.contains('ytf-keyword-hidden')).length,ll=bx&&bx.querySelector('lazy-list');
      const boxOk=bx&&(bx.matches('ytm-rich-grid-renderer')||bx.matches('[section-identifier="related-items"]'));
      if(!boxOk)fail(where,'H3 empty notice not after a card box');
      else if(!((bc.length>0&&bv===0)||(bc.length===0&&(effRm||(ll&&ll.children.length===0)))))fail(where,'H3 empty notice with cards='+bc.length+' visible='+bv+' effRm='+effRm+' stale='+stale);
      if((ty==='home'&&flags.hideHome)||(ty==='subs'&&flags.hideSubscriptions)||(ty==='watch'&&flags.hideRecommended))fail(where,'F1 empty notice on a page hidden by its flag ('+ty+')');}
    if((ty==='home'&&flags.hideHome)||(ty==='subs'&&flags.hideSubscriptions)||(ty==='watch'&&flags.hideRecommended))cov.flagHiddenS++;
    if(b){const qy=decodeURIComponent((w.location.search.match(/search_query=([^&]*)/)||[])[1]||'').toLowerCase();const qb=!EKW&&qy.indexOf(KW)>=0;
      if(!(qb||(cards.length>0&&vis===0)||(effRm&&cards.length===0)))fail(where,'H4 blocked notice query="'+qy+'" cards='+cards.length+' visible='+vis+' effRm='+effRm+' stale='+stale)}
    for(const c of cards){const m=c.textContent.indexOf(KW)>=0,hh=c.classList.contains('ytf-keyword-hidden');if(hh!==(m&&!EKW)){fail(where,'H6 judge "'+c.textContent.trim().slice(0,20)+'" hidden='+hh+' kwText='+m);break}}
    if(thrown.length){fail(where,'O2 throw: '+thrown[0]);thrown.length=0}
    if(now-lastOp>=4000&&!EKW&&ty===page&&ty!=='other'&&BOX()){
      const flagged=(ty==='home'&&flags.hideHome)||(ty==='subs'&&flags.hideSubscriptions)||(ty==='watch'&&flags.hideRecommended);
      if(ty==='search'){if(effRm&&cards.length===0&&d.querySelector('ytm-section-list-renderer')){cov.liveChecked++;if(b)cov.liveNoticeSeen++;else fail(where,'L1 search effRm, no cards, no blocked notice')}}
      else if(!flagged&&(ty!=='watch'||d.querySelector('ytm-slim-video-metadata-section-renderer'))){const bx=BOX(),box2=ty==='watch'?bx.parentNode:bx,bc=[...box2.querySelectorAll(CARDS)],bv=bc.filter(c=>!c.classList.contains('ytf-keyword-hidden')).length,ll=box2.querySelector('lazy-list');
        const emptyish=(bc.length>0&&bv===0)||(bc.length===0&&(effRm||(ty==='watch'&&ll&&ll.children.length===0)));
        if(emptyish){cov.liveChecked++;if(e)cov.liveNoticeSeen++;else fail(where,'L1 empty-ish box ('+bc.length+' cards, '+bv+' visible, effRm='+effRm+') without empty notice')}}
    }
  }
  const flush=async ms=>{const end=now+ms;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){cov.throws++;thrown.push('timer '+e.message)}await tick();check('timer@'+now)}now=end;await tick();check('idle')};
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({keywords:EKW?[]:[KW],hideChannels:[],showKeywords:[],showChannels:[]},flags))));
  await flush(50);
  let n=0;const card=mk[page];const hidc=()=>card(KW+' x'+(n++),n),visc=()=>card('meo '+(n++),n),many=(k,a)=>Array.from({length:k},a).join('');
  const T=()=>page==='watch'?d.querySelector('lazy-list'):BOX();
  const shellBox=()=>{const tmp=d.createElement('div');tmp.innerHTML=SHELL[page];return tmp};
  const OPS={
    hide_all:()=>{T().innerHTML=many(ri(1,4),hidc)},hide_some:()=>{T().innerHTML=many(ri(1,3),hidc)+many(ri(1,2),visc)},
    one_visible:()=>{T().innerHTML=many(ri(1,3),hidc)+visc()},all_visible:()=>{T().innerHTML=many(ri(1,3),visc)},
    late_hidden:()=>T().insertAdjacentHTML('beforeend',many(ri(1,3),hidc)),late_visible:()=>T().insertAdjacentHTML('beforeend',many(ri(1,2),visc)),
    remove_visible:()=>{[...T().children].filter(c=>!/zzqx/.test(c.textContent)).forEach(c=>c.remove())},clear:()=>{T().innerHTML=''},
    data_arrive:()=>{w.ytInitialData={ytfRemoved:ri(1,5)};T().insertAdjacentHTML('beforeend','<i></i>');T().lastChild.remove()},
    data_clear:()=>{delete w.ytInitialData;T().insertAdjacentHTML('beforeend','<i></i>');T().lastChild.remove()},
    nav:()=>{w.history.pushState({},'',pick(NAVS[page]));w.dispatchEvent(new w.Event('yt-navigate-finish'))},
    kill_hint:()=>{cov.kills++;const x=d.getElementById('ytf-filtering');if(x)x.remove()},
    kill_fill:()=>{cov.kills++;const x=d.getElementById('ytf-fill');if(x)x.remove()},
    kill_notice:()=>{cov.kills++;const x=d.getElementById('ytf-empty-notice')||d.getElementById('ytf-blocked-notice');if(x)x.remove()},
    kill_box:()=>{cov.kills++;const b=page==='watch'?d.querySelector('[section-identifier="related-items"]'):BOX();if(b)b.remove()},
    rebuild:()=>{const tgt=page==='search'?d.querySelector('ytm-section-list-renderer'):page==='watch'?d.querySelector('ytm-single-column-watch-next-results-renderer'):d.querySelector('ytm-rich-grid-renderer')?null:d.querySelector('ytm-browse');
      if(page==='search'&&tgt&&!tgt.querySelector('ytm-item-section-renderer'))tgt.insertAdjacentHTML('beforeend','<ytm-item-section-renderer></ytm-item-section-renderer>');
      else if(page==='watch'&&tgt&&!tgt.querySelector('lazy-list'))tgt.insertAdjacentHTML('beforeend','<div section-identifier="related-items"><lazy-list></lazy-list></div>');
      else if((page==='home'||page==='subs')&&tgt)tgt.insertAdjacentHTML('beforeend','<ytm-rich-grid-renderer></ytm-rich-grid-renderer>');}
  };
  const names=Object.keys(OPS).filter(k=>k!=='rebuild');const steps=ri(7,16);
  for(let s=0;s<steps;s++){
    const op=r()<0.4?'idle':pick(names);
    if(op==='idle'){log.push(op);await flush(pick([50,120,400,1000,3100,4500,6000]));continue}
    let o=op;if(!T()&&o!=='rebuild'){OPS.rebuild();log.push('rebuild');}
    if(!T()){log.push(o+'(skipped: no box)');continue}
    log.push(o);lastOp=now;try{OPS[o]()}catch(e){log.push('(op threw '+e.message.slice(0,40)+')')}
    if(o==='kill_box')cov.killBoxSettled++;
    await tick();check('op:'+o);await flush(pick([0,60,200,700]));
  }
  await flush(9000);check('final',true);
  cov.seeds++;cov.ticks+=ticks;w.close();
}
(async()=>{const t=Date.now();for(let s=FIRST;s<FIRST+SEEDS;s++)await one(s);
 console.log('seeds',SEEDS,'coverage',JSON.stringify(cov),(Date.now()-t)+' ms');
 viol.forEach(v=>console.log('VIOLATION',v));
 console.log(cov.viol?'FAIL dom-fuzz-docremoved-flags: '+cov.viol+' violating tick(s), first '+viol.length+' shown':'PASS dom-fuzz-docremoved-flags');process.exit(cov.viol?1:0)})();
