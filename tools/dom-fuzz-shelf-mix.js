// Seeded fuzz of MIXED SHELVES (rich section with Shorts / plain video / lockup cards in any ratio, with or without header title and Shorts link) x hideShorts x hide keyword x show-only.
// Phase 1 (node, jsdom, REAL injection.js): cards are REAL rich-item cards from the repo fixtures (shorts from channel-shorts, plain from channel-videos); the <ytm-rich-section-renderer> wrapper and header are CONSTRUCTED (no real home capture holds a populated shelf). The plain 'lockup' leaf reuses a real plain rich-item (no real plain-video lockup DOM exists: only playlist lockups are captured). Output: cases JSON.
// Phase 2 (python, tools/shelf-mix-oracle.py): replica of JsonFilter shouldRemove/walk/isEmptiedSection for the same logical shelves + the rule oracle; compares JSON vs rule vs DOM. The replica is NOT the Kotlin code (gradle is not available).
// Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-shelf-mix.js <out.json> [seeds=60] [firstSeed=1]   (INJ=<other injection.js>)
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const SELO=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;const sel=JSON.stringify(SELO);
const FX=path.join(root,'tests/dom-regression/fixtures');
const OUT=process.argv[2]||'/tmp/shelf-cases.json',SEEDS=+(process.argv[3]||60),FIRST=+(process.argv[4]||1);
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
const wait=ms=>new Promise(r=>setTimeout(r,ms));
const fold=s=>String(s||'').normalize('NFKD').replace(/\p{M}+/gu,'').normalize('NFC').toLowerCase().replace(/\s+/g,' ').trim();
const LN=/[\p{L}\p{N}\p{M}]/u;
const wordIn=(t,h)=>{let f=0,a;while((a=h.indexOf(t,f))!==-1){const b=a>0?h[a-1]:'',e=h[a+t.length]||'';if(!(b&&LN.test(b))&&!(e&&LN.test(e)))return true;f=a+1}return false};
const CONT=SELO.containers.concat(['yt-lockup-view-model']).join(',');
const TSEL=SELO.title.join(','),CSEL=SELO.channel.join(',');
/* ---- pool of real units and real cards ---- */
const UNIT='ytm-shelf-renderer,ytm-item-section-renderer,ytm-rich-section-renderer,ytd-rich-section-renderer,ytd-item-section-renderer,ytd-shelf-renderer';
function cardTruth(el,f){
  const t=el.querySelector(TSEL),c=el.querySelector(CSEL);const title=t?fold(t.textContent):'',chan=c?fold(c.textContent):'';
  if(!title)return null;
  const a=el.querySelector('a[href]'),href=a?a.getAttribute('href')||'':'';
  const host=el.querySelector('[class*="content-id-"]'),cls=host?host.getAttribute('class')||'':'';
  if(/(^|\s)content-id-RD/.test(cls)||/^(https?:\/\/[^\/]*)?\/playlist\?list=RD/.test(href)||/RADIO/.test(el.tagName))return null;
  const kind=/^(\/shorts\/)/.test(href)||/SHORTS|REEL/.test(el.tagName)?'short':(/(^|\s)content-id-PL[\w-]{10,}(\s|$)/.test(cls)||/^(https?:\/\/[^\/]*)?\/playlist\?list=(?!RD)/.test(href)||/PLAYLIST/.test(el.tagName))?'playlist':'other';
  return {fx:f,tag:el.tagName,html:el.outerHTML,title,chan,kind};
}
const topCards=(root)=>[...root.querySelectorAll(CONT)].filter(el=>{let p=el.parentElement;while(p&&p!==root){if(p.matches(CONT))return false;p=p.parentElement}return !(root.matches&&root.matches(CONT)&&false)});
function loadPool(){
  const units=[],cards=[];
  for(const f of fs.readdirSync(FX).sort()){
    if(!/\.html(\.gz)?$/.test(f))continue;
    let h=fs.readFileSync(path.join(FX,f));if(f.endsWith('.gz'))h=zlib.gunzipSync(h);
    const d=new JSDOM(h.toString('utf8')).window.document;let nu=0,nc=0;
    for(const u of d.querySelectorAll(UNIT)){
      if(u.parentElement&&u.parentElement.closest(UNIT))continue;
      const tc=topCards(u).map(e=>({e,t:cardTruth(e,f)}));
      if(!tc.length||tc.length>30||tc.some(x=>!x.t))continue;   /* only units whose every card the oracle can judge */
      units.push({fx:f,html:u.outerHTML,truths:tc.map(x=>x.t),tag:u.tagName});nu++;if(nu>=12)break;
    }
    const seenP=new Set();
    for(const ri of d.querySelectorAll('ytm-rich-item-renderer,ytd-rich-item-renderer')){const P=ri.parentElement;if(!P||seenP.has(P))continue;seenP.add(P);
      const kids=[...P.children].filter(k=>/^YT[MD]-RICH-ITEM-RENDERER$/.test(k.tagName));if(kids.length<3)continue;
      for(let o=0;o+3<=kids.length&&o<24;o+=8){const grp=kids.slice(o,o+8);const tc=grp.map(e=>({e,t:cardTruth(e,f)}));if(tc.some(x=>!x.t))continue;
        /* real rich-item cards in a constructed <div> grid parent (the fixtures hold no standalone rich-grid unit) */
        units.push({fx:f,html:'<div data-grid="1">'+grp.map(e=>e.outerHTML).join('')+'</div>',truths:tc.map(x=>x.t),tag:'GRID(rich-item)'});}}
    for(const el of d.querySelectorAll(CONT)){
      if(el.parentElement&&el.parentElement.closest(CONT))continue;
      const t=cardTruth(el,f);if(t){cards.push(t);if(++nc>=40)break}
    }
  }
  return {units,cards};
}

function loadPool(){const sh=[],pl=[];
  for(const f of ['channel-shorts.html.gz','channel-videos-real.html.gz','channel-videos.html.gz']){
    const d=new JSDOM(zlib.gunzipSync(fs.readFileSync(path.join(FX,f))).toString('utf8')).window.document;
    for(const el of d.querySelectorAll('ytm-rich-item-renderer')){let t=cardTruth(el,f);
      if(!t&&el.querySelector('ytm-shorts-lockup-view-model')){/* real Shorts card: the title text node is EMPTY, the title lives in the h3 aria-label ("<title>, 14 thousand views - play Short") */
        const h3=el.querySelector('h3[aria-label]');const al=h3?h3.getAttribute('aria-label'):'';const ti=fold(al.replace(/,\s*[\d.,]+\s*\w*\s*views?.*$/i,''));if(!ti)continue;t={fx:f,tag:el.tagName,html:el.outerHTML,title:ti,chan:'',kind:'short'}}
      if(!t)continue;(t.kind==='short'?sh:pl).push(t)}}
  return {shorts:sh,plain:pl}}
const words=s=>(s.match(/[a-z]{4,}/g)||[]);
async function one(P,seed){
  const R=rng(seed*9973+17);const pick=a=>a[Math.floor(R()*a.length)];
  const cfg={keywords:[],hideChannels:[],showKeywords:[],showChannels:[],showOnChannels:true,hideShorts:R()<0.6,hidePlaylist:false};
  const nS=1+Math.floor(R()*3);const shelves=[];
  for(let i=0;i<nS;i++){const n=Math.floor(R()*9);const wR=R(),wG=R(),wL=R()*0.6;const tot=wR+wG+wL;const cards=[];
    for(let j=0;j<n;j++){const x=R()*tot;const kind=x<wR?'reel':x<wR+wG?'grid':'lockup';const t=kind==='reel'?pick(P.shorts):pick(P.plain);cards.push({kind,fx:t.fx,title:t.title,html:t.html})}
    shelves.push({title:R()<0.6?'Shelf '+i:'',hdrShorts:R()<0.4,cards})}
  const allw=[].concat(...shelves.map(s=>[].concat(...s.cards.map(c=>words(c.title)))));
  if(allw.length){if(R()<0.4)cfg.keywords=[pick(allw)];if(R()<0.3)cfg.showKeywords=[pick(allw)]}
  const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]));
  const dom=new JSDOM('<!doctype html><body><div id="feed"></div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
  const w=dom.window,d=w.document,feed=d.getElementById('feed');const secEls=[],cardEls=[];
  for(const s of shelves){const sec=d.createElement('ytm-rich-section-renderer');sec.className='rich-section-single-column';const inner=d.createElement('div');inner.className='rich-section-content';
    let h='<div class="ytf-fuzz-hdr">'+(s.title?'<h2>'+s.title+'</h2>':'')+(s.hdrShorts?'<a href="/shorts/hdrlink0001">Shorts</a>':'')+'</div>';inner.innerHTML=h+'<div class="ytf-fuzz-items">'+s.cards.map(c=>c.html).join('')+'</div>';sec.appendChild(inner);feed.appendChild(sec);secEls.push(sec);cardEls.push([...inner.querySelectorAll('.ytf-fuzz-items>ytm-rich-item-renderer')])}
  try{w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)))}catch(e){errs.push('eval '+e.message)}
  await wait(500);
  const H=el=>el.classList.contains('ytf-keyword-hidden')||!!el.querySelector(':scope .ytf-keyword-hidden')&&false;
  const dres=shelves.map((s,i)=>({hidden:secEls[i].classList.contains('ytf-keyword-hidden'),cards:cardEls[i].map(e=>e.classList.contains('ytf-keyword-hidden')||[...e.querySelectorAll('.ytf-keyword-hidden')].length>0&&[...e.querySelectorAll(CONT)].every(x=>x.classList.contains('ytf-keyword-hidden')))}));
  w.close();
  return {seed,cfg:{hideShorts:cfg.hideShorts,keywords:cfg.keywords,showKeywords:cfg.showKeywords},shelves:shelves.map(s=>({title:s.title,hdrShorts:s.hdrShorts,cards:s.cards.map(c=>({kind:c.kind,title:c.title,fx:c.fx}))})),dom:dres,err:errs[0]||null}}
(async()=>{const P=loadPool();const out=[];const t0=Date.now();
 for(let s=FIRST;s<FIRST+SEEDS;s++)out.push(await one(P,s));
 fs.writeFileSync(OUT,JSON.stringify(out));
 console.log('pool shorts',P.shorts.length,'plain',P.plain.length,'; cases',out.length,'written',OUT,(Date.now()-t0)+' ms; throw',out.filter(x=>x.err).length)})();
