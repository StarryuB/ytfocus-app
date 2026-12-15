/* page-surface-sweep: per page type, per Unhook-style toggle, what the shipped filter really does on the COMMITTED
   real captures. Method: the app's real injection.js + filters.json CSS, in jsdom, with every toggle ON. For each
   element the toggle is meant to act on (found by the independent scope selectors below, written from the captures,
   not copied from the rules under test) the sweep says: hidden by that toggle's rule, hidden by YouTube itself,
   or leaked (still visible with the toggle on). Keyword coverage is a separate run with every hide toggle off and
   one keyword set, scored against an independent title/channel oracle.
   Exports run() for tools/page-surface-test.js.
   Usage: node tools/page-surface-sweep.js [--json] [--md] [--quiet] */
const fs=require('fs'),zlib=require('zlib'),path=require('path');
const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const raw=f=>{let b=fs.readFileSync(path.join(root,f));if(f.endsWith('.gz'))b=zlib.gunzipSync(b);return b.toString();};

const OFF={hideHome:false,hideSidebar:false,hideRecommended:false,hideChat:false,hidePlaylist:false,hideFundraiser:false,
  hideEndscreen:false,hideEndcards:false,hideShorts:false,hideComments:false,hideMixes:false,hideMerch:false,
  hideVideoInfo:false,hideHeader:false,hideNotifications:false,hideInapt:false,hideExplore:false,hideMoreFromYouTube:false,
  hideSubscriptions:false,hideActionBar:false,hideChannelBar:false,hideDescription:false,hideCommentAvatars:false,
  hideInaptShelves:false,disableAutoplay:false,disableAnnotations:false,filterComments:false,
  keywords:[],showKeywords:[],showOnChannels:true};
const ALL=Object.assign({},OFF);for(const k of Object.keys(ALL))if(typeof ALL[k]==='boolean')ALL[k]=true;

/* class on <html> that gates each toggle, read from the page script itself */
const FLAGS=Object.fromEntries([...src.match(/var FLAGS = \{([\s\S]*?)\};/)[1].matchAll(/(\w+):\s*'([\w-]+)'/g)].map(m=>[m[1],m[2]]));

/* scope of each toggle: what the element IS on a real page. Hand-written from the captures, independent of the rules. */
const SCOPE={
  hideHome:['ytm-rich-grid-renderer','ytd-rich-grid-renderer','ytm-feed-nudge-renderer','ytm-feed-filter-chip-bar-renderer','ytm-rich-section-renderer','ytd-rich-section-renderer'],
  hideSidebar:['ytm-single-column-watch-next-results-renderer','ytd-watch-next-secondary-results-renderer','#secondary','#related'],
  hideRecommended:['[section-identifier="related-items"]','ytd-watch-next-secondary-results-renderer #items'],
  hideChat:['ytd-live-chat-frame','ytm-live-chat-renderer','#chat','#chat-container'],
  hidePlaylist:['ytd-playlist-panel-renderer','ytm-playlist-panel-renderer','panel-container'],
  hideFundraiser:['ytd-fundraiser-renderer','ytm-fundraiser-renderer','#donation-shelf'],
  hideEndscreen:['.html5-endscreen','.ytp-endscreen-content','.ytp-autonav-endscreen','.ytp-autonav-endscreen-countdown-container','.ytp-autonav-endscreen-upnext-container','.ytp-autonav-endscreen-link-container'],
  hideEndcards:['.ytp-ce-element','.ytp-ce-covering-overlay','.ytp-cards-teaser','.ytp-cards-button'],
  hideShorts:['ytm-shorts-lockup-view-model','ytm-shorts-lockup-view-model-v2','ytm-reel-item-renderer','ytm-reel-shelf-renderer','ytd-reel-item-renderer','ytd-reel-shelf-renderer','ytd-rich-shelf-renderer[is-shorts]','yt-tab-shape[tab-title="Shorts"]'],
  hideComments:['ytd-comments','#comments','ytm-comment-section-header-renderer','ytm-comments-entry-point-header-renderer','yt-comment-teaser-carousel-item-view-model','ytm-comment-thread-renderer','comments-entry-point-teaser-view-model'],
  hideMixes:['ytd-radio-renderer','ytd-compact-radio-renderer','ytm-radio-renderer','ytm-compact-radio-renderer'],
  hideMerch:['ytd-merch-shelf-renderer','ytd-ticket-shelf-renderer','ytd-ticket-event-renderer','#offer-module','ytd-offer-module-renderer','ytm-merch-shelf-renderer'],
  hideVideoInfo:['ytd-watch-metadata','ytm-slim-video-metadata-section-renderer','ytd-video-primary-info-renderer','#info-contents','ytd-structured-description-content-renderer'],
  hideHeader:['ytd-masthead','ytm-home-logo','.mobile-topbar-title','.mobile-topbar-header-sign-in-button'],
  hideNotifications:['ytd-notification-topbar-button-renderer','ytm-notification-topbar-button-renderer'],
  hideInapt:['ytd-ad-slot-renderer','ytd-in-feed-ad-layout-renderer','ytm-ad-slot-renderer','ytm-in-feed-ad-layout-renderer','ytm-promoted-sparkles-web-renderer','ad-slot-renderer','ytm-search-pyv-renderer','ytd-search-pyv-renderer','ytm-companion-slot','ytd-ads-engagement-panel-content-renderer'],
  hideExplore:['ytd-guide-entry-renderer:has(a[title="Explore"])','ytd-guide-entry-renderer:has(a[title="Trending"])','ytd-mini-guide-entry-renderer:has(a[title="Explore"])','ytd-browse[page-subtype="explore"]','ytd-browse[page-subtype="trending"]'],
  hideMoreFromYouTube:['ytd-guide-section-renderer:has(#guide-section-title)'],
  hideSubscriptions:['ytd-guide-entry-renderer:has(a[title="Subscriptions"])','ytm-pivot-bar-item-renderer:has(.pivot-subscriptions)','ytd-browse[page-subtype="subscriptions"]','ytm-browse[page-subtype="subscriptions"]'],
  hideActionBar:['yt-compactify-video-action-bar-view-model','ytm-slim-video-action-bar-renderer','ytd-watch-metadata #actions'],
  hideChannelBar:['yt-compact-channel-bar-view-model','ytm-slim-owner-renderer','ytd-watch-metadata #owner','#owner'],
  hideDescription:['ytd-watch-metadata #description','ytd-watch-metadata ytd-text-inline-expander','ytm-crawler-description','ytm-expandable-video-description-body-renderer','ytd-playlist-sidebar-primary-info-renderer #description'],
  hideCommentAvatars:['ytd-comment-view-model #author-thumbnail','ytd-comment-thread-renderer #author-thumbnail','comments-entry-point-teaser-view-model avatar-view-model','ytm-comment-thread-renderer ytm-profile-icon'],
};
/* which page types each toggle can act on (the same markup means different things on different pages) */
const PAGE_TOGGLES={hideHome:['home'],hideExplore:['explore','trending','home','search','channel','playlist','subscriptions','watch'],
  hideSubscriptions:['subscriptions','home','search','channel','playlist','trending','watch'],
  hideMoreFromYouTube:['home','watch','search','channel','playlist','trending','subscriptions'],
  hideHeader:['home','watch','search','channel','playlist','trending','subscriptions','shorts'],
  hideNotifications:['home','watch','search','channel','playlist','trending','subscriptions'],
  hideSidebar:['watch'],hideRecommended:['watch'],hideChat:['watch'],hideVideoInfo:['watch'],hideActionBar:['watch'],
  hideChannelBar:['watch'],hideDescription:['watch','playlist'],hideComments:['watch'],hideCommentAvatars:['watch'],
  hideEndscreen:['watch'],hideEndcards:['watch'],hidePlaylist:['watch'],hideMixes:['watch','search','playlist'],
  hideFundraiser:['watch','channel'],hideMerch:['watch','search','channel'],
  hideShorts:['home','watch','channel','search','shorts','trending','playlist','subscriptions'],
  hideInapt:['home','watch','search','channel','playlist','trending','subscriptions']};

const PAGES=[
  {page:'watch',kind:'mobile',fixture:'tests/dom-regression/fixtures/watch.html.gz',url:'https://m.youtube.com/watch?v=aqz-KE-bpKQ',kw:'blender'},
  {page:'watch',kind:'mobile',fixture:'tests/dom-regression/fixtures/kw6-watch-vi-toan.html.gz',url:'https://m.youtube.com/watch?v=1',kw:'toan'},
  {page:'watch',kind:'mobile',fixture:'tests/dom-regression/fixtures/watch-mobile-comments.html.gz',url:'https://m.youtube.com/watch?v=1',kw:'hay'},
  {page:'watch',kind:'mobile',fixture:'tests/dom-regression/fixtures/watch-playlist-hydrated.html.gz',url:'https://m.youtube.com/watch?v=1&list=PL1',kw:'the'},
  {page:'watch',kind:'desktop',fixture:'tests/dom-regression/fixtures/watch-comments-desktop.html.gz',url:'https://www.youtube.com/watch?v=aqz-KE-bpKQ',kw:'rick'},
  {page:'watch',kind:'desktop',fixture:'tests/dom-regression/fixtures/watch-endscreen-desktop.html.gz',url:'https://www.youtube.com/watch?v=aqz-KE-bpKQ',kw:'bunny'},
  {page:'watch',kind:'desktop',fixture:'tests/dom-regression/fixtures/watch-fundraiser-desktop.html.gz',url:'https://www.youtube.com/watch?v=yzls1ntNrR4',kw:'beast'},
  {page:'watch',kind:'desktop',fixture:'tests/dom-regression/fixtures/watch-tickets-desktop.html.gz',url:'https://www.youtube.com/watch?v=dQw4w9WgXcQ',kw:'rick'},
  {page:'watch',kind:'desktop',fixture:'tests/dom-regression/fixtures/watch-mix-real-desktop.html.gz',url:'https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk',kw:'lofi'},
  {page:'playlist',kind:'mobile',fixture:'tests/dom-regression/fixtures/playlist-m-PLFgquLn.html.gz',url:'https://m.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI',kw:'peso'},
  {page:'playlist',kind:'mobile',fixture:'tests/dom-regression/fixtures/playlist-m-cont-s1.html.gz',url:'https://m.youtube.com/playlist?list=PLFgquLnL59alCl_2TQvOiD5Vgm1hCaGSI',kw:'video'},
  {page:'playlist',kind:'desktop',fixture:'tools/fixtures/desktop-playlist.html.gz',url:'https://www.youtube.com/playlist?list=PLx',kw:'forever'},
  {page:'channel',kind:'mobile',fixture:'tests/dom-regression/fixtures/channel.html.gz',url:'https://m.youtube.com/@BlenderOfficial',kw:'blender'},
  {page:'channel',kind:'mobile',fixture:'tests/dom-regression/fixtures/channel-videos.html.gz',url:'https://m.youtube.com/@BlenderOfficial/videos',kw:'open movie'},
  {page:'channel',kind:'mobile',fixture:'tests/dom-regression/fixtures/channel-shorts.html.gz',url:'https://m.youtube.com/@BlenderOfficial/shorts',kw:'blender'},
  {page:'feed',kind:'mobile',fixture:'tests/dom-regression/fixtures/home.html.gz',url:'https://m.youtube.com/',kw:'the'},
  {page:'feed',kind:'desktop',fixture:'tests/dom-regression/fixtures/home-desktop.html.gz',url:'https://www.youtube.com/',kw:'the'},
  {page:'feed',kind:'mobile',fixture:'tests/dom-regression/fixtures/subscriptions.html.gz',url:'https://m.youtube.com/feed/subscriptions',kw:'the'},
  {page:'feed',kind:'desktop',fixture:'tests/dom-regression/fixtures/trending-desktop.html.gz',url:'https://www.youtube.com/feed/trending',kw:'claude'},
  /* mobile home WITH cards: lands with the corpus lane (head 289f940, base 582b2ba). Until the file is in the tree the
     sweep skips it and lists it as pending, so the rest of the matrix is still measured; the moment it is committed the
     same line measures it (no other change) and tools/page-surface-test.js asks for a regenerated pin. */
  {page:'feed',kind:'mobile',fixture:'tests/dom-corpus/pages/home/home-root-m20-c65881a6.html.gz',url:'https://m.youtube.com/',kw:''},
];

function load(html,url,cfg){
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true});
  const d=dom.window.document;
  const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(fl.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  return dom.window;
}
function rulesByToggle(){
  const css=fl.css.replace(/\/\*[\s\S]*?\*\//g,'');
  const out={};
  for(const t of Object.keys(FLAGS)){
    const cls=FLAGS[t],sels=[];
    for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const part of m[1].split(',')){
      const q=part.trim();
      if(q.startsWith('html.'+cls)){const rest=q.slice(('html.'+cls).length).trim();if(rest)sels.push(rest);}
    }
    out[t]=sels;
  }
  return out;
}
const RULES=rulesByToggle();
/* toggles whose rule is the page script setting display:none directly, with no class on <html> */
const JS_TOGGLES=new Set(['hideMoreFromYouTube','hideInaptShelves']);
const q=(d,s)=>{try{return [...d.querySelectorAll(s)];}catch(e){return [];}};
function matchedSet(d,sels){const set=new Set();for(const s of sels)for(const el of q(d,s))set.add(el);return set;}
function statusOf(w,el,m){
  for(let n=el;n&&n.nodeType===1;n=n.parentElement)if(m.has(n))return 'rule';
  if(el.classList&&(el.classList.contains('ytf-inapt-hidden')))return 'rule';
  for(let n=el;n&&n.nodeType===1;n=n.parentElement){
    if(n.style&&n.style.display==='none')return 'page';
    try{if(w.getComputedStyle(n).display==='none')return 'page';}catch(e){}
  }
  return 'visible';
}
/* stable path of an element inside its document, so two loads of the same capture can be compared */
function pathOf(el){const parts=[];for(let n=el;n&&n.nodeType===1;n=n.parentElement){
  let i=0,s=n;while((s=s.previousElementSibling))i++;
  parts.unshift(n.tagName.toLowerCase()+'['+i+']');}return parts.join('/');}
const label=el=>el.tagName.toLowerCase()+(el.id?'#'+el.id:'')+(typeof el.className==='string'&&el.className.trim()?'.'+el.className.trim().split(/\s+/)[0]:'');
function pageOf(url){const p=new URL(url).pathname;
  if(/^\/watch/.test(p))return 'watch';
  if(/^\/playlist/.test(p))return 'playlist';
  if(/^\/shorts/.test(p))return 'shorts';
  if(/^\/results/.test(p))return 'search';
  if(/^\/feed\/subscriptions/.test(p))return 'subscriptions';
  if(/^\/feed\/trending/.test(p))return 'trending';
  if(/^\/feed\/explore/.test(p))return 'explore';
  if(/^\/@|^\/channel\/|^\/c\/|^\/user\//.test(p))return 'channel';
  return 'home';
}
/* the title the page itself carries for a card: the title selectors' text, else the aria-label of a title node with the
   Shorts tail ("..., 14 thousand views - play Short") cut. Independent of the filter's own verdict. */
const ARIA_SHORT_TAIL=/,\s*[\d.,]+\s*(?:[KMB]|thousand|million|billion)?\s*views?\s*-\s*play\s+\w+\s*$/i;
function cardTitle(c){
  for(const s of fl.selectors.title){const e=c.querySelector(s);if(e){const t=nrm(e.textContent);if(t)return t;}}
  const h=c.querySelector('h3[aria-label]')||c.querySelector('[aria-label]');
  if(h){const a=nrm(h.getAttribute('aria-label')||'').replace(ARIA_SHORT_TAIL,'');if(a)return a;}
  return '';
}
function cardChannel(c){
  for(const s of fl.selectors.channel){const e=c.querySelector(s);if(e){const t=nrm(e.textContent);if(t)return t;}}
  const row=c.querySelector('yt-content-metadata-view-model span[role="text"]');
  return row?nrm(row.textContent):'';
}
/* a keyword taken from one card's title, not present in the page's own title */
function pickKeyword(d,page){
  const titles=[];
  for(const c of q(d,fl.selectors.containers.join(','))){const t=cardTitle(c);if(t)titles.push(t);}
  const own=nrm(d.title||'');
  const counts=new Map();
  for(const t of titles)for(const w of new Set(t.split(/[^a-z0-9]+/).filter(x=>x.length>=5)))counts.set(w,(counts.get(w)||0)+1);
  let best=null,bestN=0;
  for(const [w,n] of counts){if(own.includes(w))continue;if(n>bestN){best=w;bestN=n;}}
  return best||'zzzznotfound';
}
const nrm=s=>String(s||'').normalize('NFD').replace(/[\u0300-\u036f]/g,'').replace(/đ/g,'d').toLowerCase().replace(/\s+/g,' ').trim();

async function run(){
  const rows=[];
  for(const P of PAGES){
    if(!fs.existsSync(path.join(root,P.fixture))){rows.push({fixture:path.basename(P.fixture),page:pageOf(P.url),kind:P.kind,url:P.url,skipped:true,toggles:{},kw:{}});continue;}
    const html=raw(P.fixture),page=pageOf(P.url);
    const w0=load(html,P.url,OFF);await new Promise(r=>setTimeout(r,200));
    const pageHiddenSet=new Set();{
      const d0=w0.document;
      for(const el of d0.querySelectorAll('*')){
        let h=false;for(let n=el;n&&n.nodeType===1;n=n.parentElement){if(n.style&&n.style.display==='none'){h=true;break;}
          try{if(w0.getComputedStyle(n).display==='none'){h=true;break;}}catch(e){}}
        if(h)pageHiddenSet.add(pathOf(el));
      }
    }
    w0.close();
    const w=load(html,P.url,ALL);await new Promise(r=>setTimeout(r,250));
    const d=w.document;
    const row={fixture:path.basename(P.fixture),page,kind:P.kind,url:P.url,pageAttr:d.documentElement.getAttribute('data-ytf-page'),toggles:{},kw:{}};
    for(const [t,sels] of Object.entries(SCOPE)){
      if(!(PAGE_TOGGLES[t]||[]).includes(page))continue;
      let els=[...new Set(sels.flatMap(s=>q(d,s)))];
      if(t==='hideMoreFromYouTube')els=els.filter(el=>/more from youtube|them tu youtube/i.test(nrm(el.textContent||'').slice(0,200)));
      if(!els.length)continue;
      const m=matchedSet(d,RULES[t]||[]);
      const r={family:els.length,hidden:0,otherRule:0,pageHidden:0,leak:0,leaks:[]};
      for(const el of els){
        let byRule=false;for(let n=el;n&&n.nodeType===1;n=n.parentElement)if(m.has(n)){byRule=true;break;}
        const st=statusOf(w,el,m);
        if(byRule)r.hidden++;
        else if(pageHiddenSet.has(pathOf(el)))r.pageHidden++;
        else if(JS_TOGGLES.has(t)&&st!=='visible')r.hidden++;   /* hideMoreFromYouTube / hideInaptShelves hide by inline style, not by a class */
        else if(st==='page'||st==='rule')r.otherRule++;
        else{r.leak++;if(r.leaks.length<5)r.leaks.push(label(el));}
      }
      row.toggles[t]=r;
    }
    /* keyword run: no hide toggle, one keyword picked from a card title that the page's own video title does not carry
       (a keyword matching the open video would raise the unavailable overlay and stop the sweep, which is a different
       behaviour), scored against an independent title/channel oracle */
    const kwPick=pickKeyword(d,page);
    const w2=load(html,P.url,Object.assign({},OFF,{keywords:[kwPick]}));await new Promise(r=>setTimeout(r,250));
    const d2=w2.document;
    const cards=q(d2,fl.selectors.containers.join(','));
    const kw=nrm(kwPick);let want=0,got=0,miss=0,fp=0;const ex={miss:[],fp:[]};
    for(const c of cards){
      const t=cardTitle(c),ch=cardChannel(c);
      const isW=!!t&&(t.includes(kw)||!!ch&&ch.includes(kw));
      const isG=c.classList.contains('ytf-keyword-hidden');
      if(isW)want++;if(isG)got++;if(isW&&!isG){miss++;if(ex.miss.length<3)ex.miss.push(t.slice(0,60));}
      if(!isW&&isG){fp++;if(ex.fp.length<3)ex.fp.push((t||'(no title read)').slice(0,60));}
    }
    row.kw={keyword:kwPick,cards:cards.length,want,hidden:got,miss,falsePos:fp,ex};
    rows.push(row);w.close();w2.close();
  }
  return rows;
}
module.exports={run,PAGES,SCOPE,RULES,FLAGS,PAGE_TOGGLES};

function table(rows){
  const L=['| page | capture | toggle | in scope | hidden by this toggle | hidden only by another toggle | hidden by YouTube | leaked |','|---|---|---|---|---|---|---|---|'];
  for(const r of rows)for(const [t,v] of Object.entries(r.toggles))
    L.push('| '+r.page+' | '+r.fixture+' | '+t+' | '+v.family+' | '+v.hidden+' | '+v.otherRule+' | '+v.pageHidden+' | '+v.leak+(v.leaks.length?' ('+v.leaks.join(', ')+')':'')+' |');
  L.push('','| page | capture | keyword | cards | should hide | hidden | miss | false hide |','|---|---|---|---|---|---|---|---|');
  for(const r of rows)L.push('| '+r.page+' | '+r.fixture+' | '+r.kw.keyword+' | '+r.kw.cards+' | '+r.kw.want+' | '+r.kw.hidden+' | '+r.kw.miss+' | '+r.kw.falsePos+' |');
  return L.join('\n');
}
if(require.main===module)(async()=>{
  const rows=await run();
  if(process.argv.includes('--json'))console.log(JSON.stringify(rows,null,1));
  else console.log(table(rows));
})();
