/* Unhook gap lane (sources: Unhook v1.6.9 store listing, Edge listing, redeemingproductivity.com review).
   RED first. Evidence level per check:
   REAL  = real captured m.youtube.com watch page (tests/dom-regression/fixtures/watch.html.gz)
   SYNTH = hand-built desktop DOM from Unhook's documented strings/element names, real DOM not captured. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
const watch=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/watch.html.gz'))).toString('utf8');
function shown(html,cls,query){
  const d=new JSDOM(html.replace(/<html[^>]*>/i,'<html class="'+cls+'">').replace('</head>','<style>'+css+'</style></head>'));
  const el=d.window.document.querySelector(query);
  return el?d.window.getComputedStyle(el).display!=='none':null;
}
/* REAL: video buttons bar (like/dislike/share row) */
t('REAL fixture has the action bar element',shown(watch,'','yt-compactify-video-action-bar-view-model')!==null);
t('REAL hideActionBar hides the buttons bar',shown(watch,'ytf-hide-actionbar','yt-compactify-video-action-bar-view-model')===false);
t('REAL action bar stays when the toggle is off',shown(watch,'','yt-compactify-video-action-bar-view-model')===true);
t('REAL hideActionBar leaves the comments teaser and title row alone',shown(watch,'ytf-hide-actionbar','yt-video-metadata-view-model')!==false);
/* REAL: channel row (avatar + Subscribe) */
t('REAL hideChannel hides the channel bar',shown(watch,'ytf-hide-channelbar','yt-compact-channel-bar-view-model')===false&&shown(watch,'ytf-hide-channelbar','yt-subscribe-button-view-model')===false);
t('REAL channel bar stays when the toggle is off',shown(watch,'','yt-compact-channel-bar-view-model')===true);
/* SYNTH desktop */
const desk='<html><head></head><body><ytd-watch-metadata><div id="owner">o</div><div id="actions">a</div><div id="description">d</div></ytd-watch-metadata>'+
 '<ytd-comments><ytd-comment-view-model><div id="author-thumbnail">p</div><div id="body">text</div></ytd-comment-view-model></ytd-comments></body></html>';
t('SYNTH hideDescription hides only the description',shown(desk,'ytf-hide-description','ytd-watch-metadata #description')===false&&shown(desk,'ytf-hide-description','ytd-watch-metadata #actions')!==false);
t('SYNTH hideActionBar hides desktop #actions',shown(desk,'ytf-hide-actionbar','ytd-watch-metadata #actions')===false&&shown(desk,'ytf-hide-actionbar','ytd-watch-metadata #owner')!==false);
t('SYNTH hideChannel hides desktop #owner',shown(desk,'ytf-hide-channelbar','ytd-watch-metadata #owner')===false);
t('SYNTH hideCommentAvatars hides the photo, keeps the text',shown(desk,'ytf-hide-comment-avatars','#author-thumbnail')===false&&shown(desk,'ytf-hide-comment-avatars','#body')!==false);
/* The new flags must be wired into injection.js FLAGS and Kotlin FilterConfig names. */
for(const f of ['hideInaptShelves','hideActionBar','hideChannelBar','hideDescription','hideCommentAvatars','redirectHomeToSubs']) t('injection.js knows '+f,src.indexOf(f)>=0);
/* Redirect Home -> Subscriptions (Unhook "Redirect to Subscriptions"). jsdom cannot navigate: it reports "Not implemented: navigation". */
function nav(url,cfg){
  let n=0;const vc=new VirtualConsole();vc.on('jsdomError',e=>{if(/navigation/i.test(String(e.message)))n++});
  const d=new JSDOM('<head><title>YouTube</title></head><body></body>',{url,runScripts:'outside-only',virtualConsole:vc});
  d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({keywords:[],showKeywords:[],showOnChannels:true},cfg))));
  return n;
}
t('redirect on: home navigates to subscriptions once',nav('https://m.youtube.com/',{redirectHomeToSubs:true})===1);
t('redirect on: watch page is not redirected',nav('https://m.youtube.com/watch?v=aqz-KE-bpKQ',{redirectHomeToSubs:true})===0);
t('redirect on: subscriptions page is not redirected (no loop)',nav('https://m.youtube.com/feed/subscriptions',{redirectHomeToSubs:true})===0);
t('redirect off: home is left alone',nav('https://m.youtube.com/',{redirectHomeToSubs:false})===0);
/* Inapt search shelves (Unhook: "Related to your search", "Latest from", "Searches related to", "People also search for"). */
const shelf=h=>'<ytd-shelf-renderer class="shelf"><div id="title-container"><span id="title">'+h+'</span></div><div class="items">x</div></ytd-shelf-renderer>';
const res='<ytd-search><ytd-video-renderer id="vid">real result</ytd-video-renderer>'+['People also search for','Searches related to lofi','Latest from Blender','Related to your search'].map(shelf).join('')+'</ytd-search>';
function shelves(on){
  const d=new JSDOM('<html><head><style>'+css+'</style></head><body>'+res+'</body></html>',{url:'https://www.youtube.com/results?search_query=lofi',runScripts:'outside-only'});
  d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideInaptShelves:on,keywords:[],showKeywords:[],showOnChannels:true})));
  return new Promise(r=>setTimeout(()=>{const w=d.window,doc=w.document;
    r({vis:[...doc.querySelectorAll('.shelf')].filter(e=>w.getComputedStyle(e).display!=='none').length,vid:w.getComputedStyle(doc.getElementById('vid')).display!=='none'});},400));
}
(async()=>{
  let r=await shelves(true);t('hideInaptShelves hides all 4 Unhook search shelves (SYNTH)',r.vis===0);t('hideInaptShelves keeps the real video result',r.vid===true);
  r=await shelves(false);t('hideInaptShelves off: shelves stay',r.vis===4);
  /* Redirect + Hide Subscriptions: hideSubscriptions is on by default, so with the redirect on it must not blank the page the user is sent to. */
  function flagsOn(url,cfg){const d=new JSDOM('<head><title>YouTube</title></head><body><ytm-browse page-subtype="subscriptions" id="b">x</ytm-browse></body>',{url,runScripts:'outside-only',virtualConsole:new VirtualConsole()});
    d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({keywords:[],showKeywords:[],showOnChannels:true},cfg))));
    return d.window.document.documentElement.classList.contains('ytf-hide-subscriptions');}
  t('hideSubscriptions on, redirect off: class applied on /feed/subscriptions',flagsOn('https://m.youtube.com/feed/subscriptions',{hideSubscriptions:true,redirectHomeToSubs:false})===true);
  t('hideSubscriptions on + redirect on: class NOT applied (page must stay visible)',flagsOn('https://m.youtube.com/feed/subscriptions',{hideSubscriptions:true,redirectHomeToSubs:true})===false);
  t('hideSubscriptions on + redirect on: class NOT applied on home either',flagsOn('https://m.youtube.com/',{hideSubscriptions:true,redirectHomeToSubs:true})===false);
  /* SPA: every return to Home redirects, not only the first page load. */
  {let n=0;const vc=new VirtualConsole();vc.on('jsdomError',e=>{if(/navigation/i.test(String(e.message)))n++});
   const d=new JSDOM('<head><title>YouTube</title></head><body></body>',{url:'https://m.youtube.com/feed/subscriptions',runScripts:'outside-only',virtualConsole:vc});
   let now=1e12;d.window.Date.now=()=>now;
   d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:[],showKeywords:[],showOnChannels:true,redirectHomeToSubs:true})));
   const go=p=>{d.window.history.pushState({},'',p);d.window.dispatchEvent(new d.window.Event('yt-navigate-finish'));};
   t('SPA: starting on subscriptions, no redirect',n===0);
   go('/');t('SPA: first return to Home redirects',n===1);
   now+=11000;go('/feed/subscriptions');go('/');t('SPA: return to Home 11 s later redirects again',n===2);
   go('/');t('SPA: repeated sweeps on the same Home visit do not pile up',n===2);
   /* loop guard: YouTube bounces /feed/subscriptions back to "/" (signed out): at most 1 redirect per 10 s (sessionStorage) */
   now+=11000;go('/feed/subscriptions');go('/');t('LOOP GUARD: 11 s after the last redirect, Home redirects',n===3);
   now+=1000;go('/feed/subscriptions');go('/');t('LOOP GUARD: bounced back to Home 1 s later, no new redirect',n===3);
   now+=5000;go('/feed/subscriptions');go('/');t('LOOP GUARD: still inside 10 s, no new redirect',n===3);
   now+=5000;go('/feed/subscriptions');go('/');t('LOOP GUARD: 11 s after the last redirect, redirects again',n===4);
   t('LOOP GUARD: the timestamp is kept in sessionStorage',/^\d+$/.test(String(d.window.sessionStorage.getItem('ytf-home-redir')||'')));}
  /* Scope: mobile rules apply only inside ytm-watch (SYNTH DOM). The same element names elsewhere must stay visible. */
  {const mk=(cls,inner)=>new JSDOM('<html class="'+cls+'"><head><style>'+css+'</style></head><body><ytm-watch>'+inner+'</ytm-watch><ytm-browse>'+inner.replace(/id="/g,'id="o')+'</ytm-browse></body></html>');
   const vis=(d,id)=>d.window.getComputedStyle(d.window.document.getElementById(id)).display!=='none';
   let d=mk('ytf-hide-actionbar','<ytm-slim-video-action-bar-renderer id="a">a</ytm-slim-video-action-bar-renderer>');
   t('SYNTH actionbar rule hides inside ytm-watch',!vis(d,'a'));
   /* Deliberate exception, measured on the real capture watch-kotlin-live.html: the slim action bar there sits under
      ytm-slim-video-metadata-section-renderer with NO ytm-watch above it, so the rule for that tag is not scoped to
      ytm-watch (injection.css line 193). The other action-bar tags stay scoped. */
   t('SYNTH actionbar rule hides ytm-slim-video-action-bar-renderer outside ytm-watch too (real capture watch-kotlin-live has no ytm-watch above it)',!vis(d,'oa'));
   d=mk('ytf-hide-channelbar','<ytm-slim-owner-renderer id="a">a</ytm-slim-owner-renderer>');
   t('SYNTH channelbar rule hides inside ytm-watch',!vis(d,'a'));t('SYNTH channelbar rule leaves the same tag outside ytm-watch',vis(d,'oa'));
   d=mk('ytf-hide-description','<ytm-expandable-video-description-body-renderer id="a">a</ytm-expandable-video-description-body-renderer>');
   t('SYNTH description rule hides inside ytm-watch',!vis(d,'a'));t('SYNTH description rule leaves the same tag outside ytm-watch',vis(d,'oa'));}
  /* Shelf titles seen in real search JSON (hl=en and hl=vi, anonymous capture). DOM structure is SYNTH: real DOM not captured. */
  async function shelfHidden(title,sub){
    const h='<ytd-shelf-renderer class="shelf"><div id="title-container"><span id="title">'+title+'</span>'+(sub?'<span id="subtitle">'+sub+'</span>':'')+'</div><div class="items">x</div></ytd-shelf-renderer>';
    const d=new JSDOM('<html><head><style>'+css+'</style></head><body><ytd-search>'+h+'</ytd-search></body></html>',{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only'});
    d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideInaptShelves:true,keywords:[],showKeywords:[],showOnChannels:true})));
    await new Promise(r=>setTimeout(r,200));
    return d.window.getComputedStyle(d.window.document.querySelector('.shelf')).display==='none';
  }
  t('SYNTH structure: topic title + subtitle "People also search for" hidden',await shelfHidden('Taylor Swift song','People also search for')===true);
  t('SYNTH structure: topic title + subtitle "People also search for" hidden (Messi)',await shelfHidden('Messi skill','People also search for')===true);
  for(const s of ['Bài đăng mới nhất của kênh','Video Shorts mới nhất của Blender','Nội dung mới nhất của kênh','Mua sắm qua video Shorts','Latest Shorts from Blender','Shop from Shorts','Latest from Blender','Mới nhất từ Blender'])
    t('shelf hidden: '+s,await shelfHidden(s,null)===true);
  t('shelf hidden: Mọi người cũng tìm (VI GUESSED, not seen in real data)',await shelfHidden('Mọi người cũng tìm',null)===true);
  t('SYNTH structure: VI subtitle "Mọi người cũng tìm" hidden (VI GUESSED)',await shelfHidden('Taylor Swift bài hát','Mọi người cũng tìm')===true);
  for(const s of ['Top news','Albums','Đĩa nhạc'])
    t('shelf kept: '+s,await shelfHidden(s,null)===false);
  /* Header vs item text, SYNTH DOM of the three shelf tags. A video title that starts with "Latest from" must never hide a shelf. */
  async function shelfTag(tag,inner){
    const d=new JSDOM('<html><head><style>'+css+'</style></head><body><ytd-search><'+tag+' class="shelf">'+inner+'</'+tag+'></ytd-search></body></html>',{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only'});
    d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideInaptShelves:true,keywords:[],showKeywords:[],showOnChannels:true})));
    await new Promise(r=>setTimeout(r,200));
    return d.window.getComputedStyle(d.window.document.querySelector('.shelf')).display==='none';
  }
  const hdr=h=>'<div id="title-container"><h2 id="title">'+h+'</h2></div>';
  const item=(h,cls)=>'<div id="items"><ytd-video-renderer><h3 class="'+(cls||'')+'">'+h+'</h3></ytd-video-renderer></div>';
  for(const tag of ['ytd-shelf-renderer','ytd-horizontal-card-list-renderer','ytd-reel-shelf-renderer']){
    t(tag+': header "Latest from Blender" hides',await shelfTag(tag,hdr('Latest from Blender')+item('clip'))===true);
    t(tag+': header "Videos" + item titled "Latest from my trip" is kept',await shelfTag(tag,hdr('Videos')+item('Latest from my trip'))===false);
    t(tag+': no header, item titled "Latest from my trip" is kept',await shelfTag(tag,item('Latest from my trip'))===false);
    t(tag+': no header, item titled "People also search for karaoke" is kept',await shelfTag(tag,item('People also search for karaoke'))===false);
    t(tag+': item with a subtitle-like class "Latest from X" is kept',await shelfTag(tag,hdr('Videos')+'<div id="items"><ytd-video-renderer><span class="subtitle">Latest from X</span></ytd-video-renderer></div>')===false);
    t(tag+': header text that only contains the phrase later is kept',await shelfTag(tag,hdr('The latest from nowhere')+item('clip'))===false);
  }
  /* Shelf nested under #contents / .items ancestors (real result lists are): the ancestor must not count as "inside an item". */
  async function nested(tag,header,inner){
    const d=new JSDOM('<html><head><style>'+css+'</style></head><body><ytd-search><div id="contents"><ytd-item-section-renderer><div id="contents" class="items"><'+tag+' class="shelf">'+header+inner+'</'+tag+'></div></ytd-item-section-renderer></div></ytd-search></body></html>',{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only'});
    d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideInaptShelves:true,keywords:[],showKeywords:[],showOnChannels:true})));
    await new Promise(r=>setTimeout(r,200));
    return d.window.getComputedStyle(d.window.document.querySelector('.shelf')).display==='none';
  }
  for(const tag of ['ytd-shelf-renderer','ytd-horizontal-card-list-renderer','ytd-reel-shelf-renderer']){
    t(tag+' nested in #contents/.items: header "Latest from Blender" hides',await nested(tag,hdr('Latest from Blender'),item('clip'))===true);
    t(tag+' nested in #contents/.items: header "Videos" + item "Latest from my trip" kept',await nested(tag,hdr('Videos'),item('Latest from my trip'))===false);
    t(tag+' nested in #contents/.items: no header + item "Latest from my trip" kept',await nested(tag,'',item('Latest from my trip'))===false);
  }
  /* Critique 7 #7. (a) outer #contents ancestor: shelf still hides. (b) header text inside an item renderer: kept. (c) header inside a #items wrapper that is NOT an item renderer: it is the shelf header, so it hides. */
  async function raw(tag,inner,outer){
    const d=new JSDOM('<html><head><style>'+css+'</style></head><body><ytd-search>'+(outer?'<div id="contents">':'')+'<'+tag+' class="shelf">'+inner+'</'+tag+'>'+(outer?'</div>':'')+'</ytd-search></body></html>',{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only'});
    d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideInaptShelves:true,keywords:[],showKeywords:[],showOnChannels:true})));
    await new Promise(r=>setTimeout(r,200));
    return d.window.getComputedStyle(d.window.document.querySelector('.shelf')).display==='none';
  }
  for(const tag of ['ytd-shelf-renderer','ytd-horizontal-card-list-renderer','ytd-reel-shelf-renderer']){
    t(tag+' (a) outer #contents ancestor, header "Latest from Blender": hidden',await raw(tag,hdr('Latest from Blender'),true)===true);
    t(tag+' (b) "Latest from X" only inside ytd-video-renderer in the shelf: kept',await raw(tag,hdr('Videos')+'<ytd-video-renderer><h3>Latest from X</h3></ytd-video-renderer>',true)===false);
    t(tag+' (c) header inside a #items wrapper (no item renderer around it): hidden',await raw(tag,'<div id="items">'+hdr('Latest from Blender')+'</div>',false)===true);
    t(tag+' (c2) header inside #contents wrapper: hidden',await raw(tag,'<div id="contents">'+hdr('People also search for')+'</div>',false)===true);
    t(tag+' (c3) wrapper #items with an item renderer holding "Latest from X": kept',await raw(tag,'<div id="items"><ytd-video-renderer><div class="hd"><h3>Latest from X</h3></div></ytd-video-renderer></div>',false)===false);
  }
  /* Item tags seen in the REAL fixtures that wrap a title (census of h3/h4 owners): they must count as items. */
  for(const itemTag of ['ytm-channel-featured-video-renderer','ytm-search-refinement-card-renderer','ytm-simple-card'])
    t('REAL item tag <'+itemTag+'> holding "Latest from X" does not hide a shelf',await raw('ytm-shelf-renderer',hdr('Videos')+'<'+itemTag+'><h3>Latest from X</h3></'+itemTag+'>',false)===false);
  /* REAL m.youtube search fixture (tests/dom-regression/fixtures/search.html.gz). It has one card shelf, "Albums", and no Unhook shelf text. */
  const zlib=require('zlib'),fs=require('fs');
  const realHtml=zlib.gunzipSync(fs.readFileSync(__dirname+'/../tests/dom-regression/fixtures/search.html.gz')).toString();
  async function realShelf(patch){
    const d=new JSDOM(realHtml.replace('</head>','<style>'+css+'</style></head>'),{url:'https://m.youtube.com/results?search_query=lofi+beats',runScripts:'outside-only'});
    const hd=d.window.document.querySelector('ytm-horizontal-card-list-renderer .horizontal-card-list-header');
    const found=!!hd; if(hd&&patch) { const tn=[...hd.querySelectorAll('*')].filter(e=>e.children.length===0&&/Albums/.test(e.textContent)); tn.forEach(e=>e.textContent=patch); }
    d.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideInaptShelves:true,keywords:[],showKeywords:[],showOnChannels:true})));
    await new Promise(r=>setTimeout(r,400));
    const el=d.window.document.querySelector('ytm-horizontal-card-list-renderer');
    return {found,hidden:!!el&&d.window.getComputedStyle(el).display==='none'};
  }
  r=await realShelf(null);t('REAL search fixture: card shelf header found by the selector',r.found);t('REAL search fixture: "Albums" shelf is not hidden',r.found&&!r.hidden);
  r=await realShelf('People also search for');t('REAL DOM structure, header text patched to an Unhook string: shelf hidden',r.found&&r.hidden);
  console.log(bad?'FAIL unhook-gap '+bad:'PASS unhook-gap');process.exit(bad?1:0);
})();
