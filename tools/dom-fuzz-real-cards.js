// Seeded dynamic fuzz with REAL card markup: cards are cut out of the real HTML fixtures (tests/dom-regression/fixtures, gz or plain), cloned into a blank youtube.com page, then keyword / hidden-channel / show-only / playlist / Shorts rules are checked after dynamic changes (recycle: another real card's content put into the same element, move between containers, / <-> /feed/library, detach + re-attach).
// Oracle (independent of the page script): truth for each card is taken ONCE from the pristine real card: title = text of its first title-selector node, channel = text of its first channel-selector node when that text is a channel name at all (a stat line such as "498 watching" or a kind label such as "playlist" is not: see chanName) (cards with an empty title or an aria-only title are left out), kind from its markup (desktop content-id-PL.. class, mobile /playlist?list=PL.. first link, /shorts/ first link). Hidden iff blocked keyword (substring, accents folded) in title or channel, or hidden channel (whole word) in channel, or show-only topic missing (not on /feed/library), or Shorts+hideShorts, or playlist+hidePlaylist (not on /feed/library).
// A navigation is pushState + a yt-navigate-finish event (what YouTube dispatches after a SPA navigation).
// Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-real-cards.js [seeds=20] [firstSeed=1]   (DBG=1 prints a failing card)
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const SELO=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;const sel=JSON.stringify(SELO);
const FX=path.join(root,'tests/dom-regression/fixtures');
const SEEDS=+(process.argv[2]||20),FIRST=+(process.argv[3]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const wait=ms=>new Promise(r=>setTimeout(r,ms));
const fold=s=>String(s||'').normalize('NFKD').replace(/\p{M}+/gu,'').normalize('NFC').toLowerCase().replace(/\s+/g,' ').trim();
const LN=/[\p{L}\p{N}\p{M}]/u;
const wordIn=(t,h)=>{let f=0,a;while((a=h.indexOf(t,f))!==-1){const b=a>0?h[a-1]:'',e=h[a+t.length]||'';if(!(b&&LN.test(b))&&!(e&&LN.test(e)))return true;f=a+1}return false};
const CONT=SELO.containers.concat(['yt-lockup-view-model']).join(',');
const TSEL=SELO.title.join(',');
/* channel selectors the app adds on top of filters.json (injection.js EXTRA_CHANNEL, e.g. the yt-lockup-view-model metadata row): read from the app source so the oracle cannot drift from it */
const EXTRA_CH=(()=>{const m=/var EXTRA_CHANNEL = (\[[^\]]*\]);/.exec(src);if(!m)throw new Error('EXTRA_CHANNEL not found in injection.js');return (new Function('return '+m[1]))()})();
const CSEL=SELO.channel.concat(EXTRA_CH).join(',');
/* A byline row's text is not always a channel NAME. On a Mix card the first row is the live viewer count
   ("498 watching"); on a playlist lockup it is the kind label ("playlist"). The app drops those before matching
   channels (injection.js STATS_CH), so such a card has no channel and cannot match a keyword or a hidden channel.
   The oracle used to take that text as the channel name and so claimed cards were blocked that are not
   (2026-12-17, seeds 1..6: search-mixcards keyword "watching", dom-lockup-3b1b-playlists hideChannels ["playlist"]). */
const KIND_LABEL = /^(?:playlist|mix|album|podcast|course|shorts?|view full playlist|xem toan bo danh sach phat|danh sach phat)$/;
const COUNT_LINE = /^(?:\d[\d.,]*\s*(?:[kmb]|tr|nghin|trieu)?\s*)?(?:luot xem|views?|watching|viewers?|nguoi xem)$|^\d[\d.,]*\s*[kmb]?$|^\d+\s+(?:giay|phut|gio|ngay|tuan|thang|nam|seconds?|minutes?|hours?|days?|weeks?|months?|years?)\s+(?:truoc|ago)$|^\d+\s+(?:videos?|bai hat|tap|shorts?)$/;
function chanName(s) { const f = fold(s); return (!f || KIND_LABEL.test(f) || COUNT_LINE.test(f)) ? '' : f }
/* ---- pool of real cards ---- */
function loadPool(){
  const pool=[];
  for(const f of fs.readdirSync(FX).sort()){
    if(!/\.html(\.gz)?$/.test(f))continue;
    let h=fs.readFileSync(path.join(FX,f));if(f.endsWith('.gz'))h=zlib.gunzipSync(h);
    const d=new JSDOM(h.toString('utf8')).window.document;
    let n=0;
    for(const el of d.querySelectorAll(CONT)){
      if(el.parentElement&&el.parentElement.closest(CONT))continue;   /* top-level cards only */
      const t=el.querySelector(TSEL),c=el.querySelector(CSEL);const title=t?fold(t.textContent):'';
      /* The channel a card shows: the byline row's plain text when that is a name at all, else the row's link to the
         channel (a Mix card reads <a href="/channel/..">Lofi Girl</a> then "498 watching"), else no channel. pick is the
         plain text only, so the words the generator draws from are the same ones earlier runs used. */
      const pick=c?fold(c.textContent):'';
      let chan=chanName(pick);
      if(!chan&&c){const row=c.closest?c.closest('.ytContentMetadataViewModelMetadataRow'):null;
        const ba=row?row.querySelector('a[href^="/channel/"],a[href^="/@"]'):null;
        if(ba)chan=chanName(ba.textContent)}
      if(!title)continue;   /* aria-only or empty titles: the oracle cannot know the text */
      const a=el.querySelector('a[href]'),href=a?a.getAttribute('href')||'':'';
      const host=el.querySelector('[class*="content-id-"]'),cls=host?host.getAttribute('class')||'':'';
      const kind=/^(\/shorts\/)/.test(href)||/SHORTS/.test(el.tagName)?'short':(/(^|\s)content-id-PL[\w-]{10,}(\s|$)/.test(cls)||/^(https?:\/\/[^\/]*)?\/playlist\?list=(?!RD)/.test(href)||/PLAYLIST/.test(el.tagName))?'playlist':'other';
      if(/(^|\s)content-id-RD/.test(cls)||/^(https?:\/\/[^\/]*)?\/playlist\?list=RD/.test(href)||/RADIO/.test(el.tagName))continue;   /* mixes: design/other lanes */
      pool.push({fx:f,tag:el.tagName,html:el.outerHTML,title,chan,pick,kind});
      if(++n>=40)break;
    }
  }
  return pool;
}
let POOL;
const words=s=>(s.match(/[a-z]{4,}/g)||[]);
function mkEl(d,card){const t=d.createElement('div');t.innerHTML=card.html;const el=t.firstElementChild;return el}
async function one(seed,mode){
  const R=rng(seed*6151+mode*17+3);
  /* pick cards, then keywords from their text so some cards match */
  const nC=4+Math.floor(R()*8),picks=[];for(let i=0;i<nC;i++)picks.push(POOL[Math.floor(R()*POOL.length)]);
  const allw=[].concat(...picks.map(p=>words(p.title).concat(words(p.pick))));   /* raw: a stat line still seeds keywords, the verdict below uses the filtered name */
  const pickw=()=>allw.length?allw[Math.floor(R()*allw.length)]:'zzqq';
  const cfg={keywords:[],hideChannels:[],showKeywords:[],showChannels:[],showOnChannels:true,hideShorts:!!(mode&1),hidePlaylist:!!(mode&2)};
  const kwOn=!!(mode&4),chOn=!!(mode&8),showOn=!!(mode&16);
  if(kwOn)cfg.keywords=[pickw()];if(chOn){const cw=picks.map(p=>words(p.pick)).flat();cfg.hideChannels=[cw.length?cw[Math.floor(R()*cw.length)]:'zzqq']}
  if(showOn)cfg.showKeywords=[pickw()];
  const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]+' @ '+String((e.detail&&e.detail.stack)||e.stack||'').split('\n').slice(1,4).join(' | ')));
  const dom=new JSDOM('<!doctype html><body><div id="hostA"></div><div id="hostB"></div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const w=dom.window,d=w.document;w.addEventListener('error',e=>errs.push(String(e.message)+' @ '+String((e.error&&e.error.stack)||'').split('\n').slice(1,4).join(' | ')));
  const A=d.getElementById('hostA'),B=d.getElementById('hostB');
  const cards=picks.map(p=>{const el=mkEl(d,p);A.appendChild(el);return {el,truth:p}});
  try{w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)))}catch(e){errs.push('eval '+e.message)}
  await wait(80);
  const ops=[],nops=Math.floor(R()*6);
  for(let o=0;o<nops;o++){
    const op=['recycle','recycle','move','detach','library','home'][Math.floor(R()*6)];const c=cards[Math.floor(R()*cards.length)];ops.push(op);
    if(op==='recycle'){const same=POOL.filter(p=>p.tag===c.el.tagName);const p=same[Math.floor(R()*same.length)];if(p){const n=mkEl(d,p);c.el.innerHTML=n.innerHTML;for(const at of [...c.el.attributes])c.el.removeAttribute(at.name);for(const at of [...n.attributes])c.el.setAttribute(at.name,at.value);c.truth=p}}
    else if(op==='move'){(c.el.parentNode===A?B:A).appendChild(c.el)}
    else if(op==='detach'){const p=c.el.parentNode;c.el.remove();await wait(40);if(R()<0.5){const same=POOL.filter(x=>x.tag===c.el.tagName);const x=same[Math.floor(R()*same.length)];if(x){const n=mkEl(d,x);c.el.innerHTML=n.innerHTML;for(const at of [...c.el.attributes])c.el.removeAttribute(at.name);for(const at of [...n.attributes])c.el.setAttribute(at.name,at.value);c.truth=x}}(R()<0.5?A:B).appendChild(c.el)}
    else if(op==='library'){try{w.history.pushState({},'','/feed/library');w.dispatchEvent(new w.Event('yt-navigate-finish'))}catch(e){errs.push(e.message)}}
    else if(op==='home'){try{w.history.pushState({},'','/');w.dispatchEvent(new w.Event('yt-navigate-finish'))}catch(e){errs.push(e.message)}}
    await wait(70);
  }
  /* a card changed after the last navigation is judged at its own mutation; the path is the one at the end */
  await wait(150);
  const lib=/^\/(feed\/(library|history|playlists|you)|playlist)(?:[\/?#]|$)/.test(w.location.pathname);
  const hid=el=>el.classList.contains('ytf-keyword-hidden');const fails=[];
  const K=cfg.keywords.map(fold),H=cfg.hideChannels.map(fold),S=cfg.showKeywords.map(fold);
  for(const c of cards){
    if(!c.el.isConnected)continue;const p=c.truth;
    const blocked=K.some(k=>p.title.includes(k)||p.chan.includes(k))||H.some(h=>wordIn(h,p.chan));
    let want=blocked;
    if(!want&&S.length&&!lib){want=!S.some(s=>p.title.includes(s)||p.chan.includes(s))}
    if(!want&&p.kind==='short'&&cfg.hideShorts)want=true;
    if(!want&&p.kind==='playlist'&&cfg.hidePlaylist&&!lib)want=true;
    const h=hid(c.el);
    if(want!==h)fails.push({k:want?'MISS not hidden':'FALSE-POSITIVE hidden',seed,mode,ops:ops.join(','),fx:p.fx,tag:p.tag,kind:p.kind,lib,cfg:JSON.stringify([K,H,S]),title:p.title.slice(0,50),chan:p.chan.slice(0,30)});
  }
  /* An error thrown inside the page script is a finding of its own: it is counted apart from the verdicts so one
     recycled card cannot cost the whole seed's numbers (2026-12-17: endEmptied() throws on a re-entrant MutationObserver
     pass, on main as well as here). */
  const pageErr=errs.length?errs[0]:null;
  w.close();return {fails,pageErr,hidden:cards.filter(c=>hid(c.el)).length,n:cards.length};
}
/* One card, one hidden channel: did the app hide it? */
async function oneCard(p,hideChannel){
  const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]));
  const dom=new JSDOM('<!doctype html><body><div id="hostA"></div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const w=dom.window,d=w.document,A=d.getElementById('hostA');
  const el=mkEl(d,p);A.appendChild(el);
  const cfg={keywords:[],hideChannels:[hideChannel],showKeywords:[],showChannels:[],showOnChannels:true,hideShorts:false,hidePlaylist:false};
  try{w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)))}catch(e){errs.push('eval '+e.message)}
  await wait(100);
  const h=el.classList.contains('ytf-keyword-hidden');w.close();return {h,err:errs[0]||null};
}
/* Byline channel pass (deterministic, no seed): the cards whose byline row keeps the channel in a link and a stat
   line in the metadata-text span (search-mixcards: <a href="/channel/..">Lofi Girl</a> then "498 watching"). Hiding
   the channel must hide the card; hiding the stat line must not hide it. This is the class the app missed on
   2026-12-17: it read the span, dropped it as a stat line, and left the card with no channel at all. */
async function bylinePass(F,PE){
  const set=POOL.filter(p=>p.chan&&p.chan!==p.pick);
  for(const p of set){
    const r1=await oneCard(p,p.chan);
    if(r1.err){PE.push({seed:'byline',mode:p.chan,msg:r1.err})}
    else if(!r1.h)F.push({k:'MISS not hidden',seed:'byline',mode:0,ops:'',fx:p.fx,tag:p.tag,kind:p.kind,lib:false,cfg:JSON.stringify([[], [p.chan], []]),title:p.title.slice(0,50),chan:p.chan.slice(0,30)});
    const r2=await oneCard(p,p.pick);
    if(r2.err){PE.push({seed:'byline',mode:p.pick,msg:r2.err})}
    else if(r2.h)F.push({k:'FALSE-POSITIVE hidden',seed:'byline',mode:0,ops:'',fx:p.fx,tag:p.tag,kind:p.kind,lib:false,cfg:JSON.stringify([[], [p.pick], []]),title:p.title.slice(0,50),chan:p.pick.slice(0,30)});
  }
  console.log('byline pass: '+set.length+' cards with the channel in the byline link, '+set.length*2+' verdicts');
  return set.length;
}
(async()=>{POOL=loadPool();const F=[],PE=[];const t0=Date.now();let hid=0,tot=0;
 for(let s=FIRST;s<FIRST+SEEDS;s++){let sh=0,sn=0,se=0;for(let m=0;m<32;m++){const r=await one(s,m);F.push(...r.fails);if(r.pageErr){se++;PE.push({seed:s,mode:m,msg:r.pageErr})}hid+=r.hidden;tot+=r.n;sh+=r.hidden;sn+=r.n}
   console.log('seed '+s+': hidden '+sh+'/'+sn+' cards, page errors '+se+'/32 configs');}
 await bylinePass(F,PE);
 const cnt={};F.forEach(x=>{const k=x.k+' ['+(x.fx||'')+' '+(x.kind||'')+(x.lib?' lib':'')+']';cnt[k]=(cnt[k]||0)+1});
 console.log('pool',POOL.length,'real cards from',new Set(POOL.map(p=>p.fx)).size,'fixtures; seeds',SEEDS,'x 32 configs; checked',tot,'cards,',hid,'hidden by the app',(Date.now()-t0)+' ms');
 console.log('FAIL counts',JSON.stringify(cnt,null,1));F.slice(0,6).forEach(x=>console.log('  ',JSON.stringify(x)));
 if(PE.length)console.log('page errors (a finding, not a verdict): '+PE.length+' configs, first: '+PE[0].msg.slice(0,140));
 console.log(F.length||PE.length?'FAIL dom-fuzz-real-cards: '+(F.length?F.length+' verdicts, ':'')+PE.length+' page errors':'PASS dom-fuzz-real-cards');process.exit(F.length||PE.length?1:0)})();
