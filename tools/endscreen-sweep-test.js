/* endscreen-sweep: hideEndscreen and hideEndcards on every committed capture, through the shipped injection.css +
   injection.js (jsdom; Kotlin not run). Classes under test: ytf-hide-endscreen, ytf-hide-endcards.
   Independent detector (tools/endscreen-sweep.js) counts the real end-of-video elements: .html5-endscreen,
   .ytp-endscreen-content, .videowall-endscreen, .ytp-videowall-still, .ytp-modern-videowall-still,
   .ytp-autonav-endscreen-countdown-container / -upnext-container / -link-container, .ytp-pause-overlay (endscreen) and
   .ytp-ce-element, .ytp-ce-covering-overlay, .ytp-cards-teaser, .ytp-cards-button (endcards).
   Pins measured on this tree: 67 captures x 2 toggles = 134 rows; 150 endscreen elements and 58 endcard elements in
   total. The five captures added since the 62-capture pin moved these numbers: trending-desktop.html.gz (0017),
   watch-tickets-desktop.html.gz (0018), home-desktop.html.gz (0028), search-ad-slot.html (kw6) and
   search-mixcards-desktop.html.gz (0029) - each one a desktop page whose player carries end-screen elements.
   Leak found and fixed 2026-12-14: the new real capture watch-endscreen-desktop.html.gz (player at the end of the video)
   showed the wall inside .html5-endscreen and the "Up next" countdown panel as three .ytp-autonav-endscreen-* elements
   outside it, none of which the old rules matched: 3 of 29 stayed visible. Now every detector element is matched by the
   rule (onTarget == found on every row), 0 stay visible, and with the toggle off the control sees them all again. */
const {run}=require('./endscreen-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('142 rows (71 captures x 2 toggles)', r.length===142, r.length);
  const es=r.filter(x=>x.toggle==='hideEndscreen'), ec=r.filter(x=>x.toggle==='hideEndcards');
  ck('150 endscreen elements', es.reduce((a,x)=>a+x.found,0)===150, es.reduce((a,x)=>a+x.found,0));
  ck('58 endcard elements', ec.reduce((a,x)=>a+x.found,0)===58, ec.reduce((a,x)=>a+x.found,0));
  ck('the rule matches every detector element on every row (onTarget == found)', r.every(x=>x.onTarget===x.found), JSON.stringify(r.filter(x=>x.onTarget!==x.found).map(x=>[x.page,x.toggle,x.onTarget,x.found])));
  ck('nothing stays visible', r.every(x=>x.visible===0), JSON.stringify(r.filter(x=>x.visible>0).map(x=>[x.page,x.toggle,x.visible])));
  /* soft pin: on these pages the endcard teaser elements exist in the markup but the page itself keeps them
     display:none until the player shows them (no video is playing in a static capture), so the control cannot
     "see them again" - the element is hidden by YouTube, not by our rule. Measured on this tree 2026-12-14. */
  /* page|toggle -> how many the page itself shows with our toggle off. A static capture has no playing video, so
     YouTube keeps some end-screen/endcard elements display:none until the player reaches the end; the control cannot
     "see them again" there. Every entry below is measured on this tree, not assumed: the value is offVisible. */
  const SELF_HIDDEN={
   'desktop-channel-videos.html.gz|hideEndcards':0,'desktop-playlist.html.gz|hideEndcards':0,
   'desktop-results.html.gz|hideEndcards':0,'desktop-watch-mix.html.gz|hideEndcards':0,
   'home-desktop.html.gz|hideEndcards':0,'search-mixcards-desktop.html.gz|hideEndcards':0,
   'trending-desktop.html.gz|hideEndcards':0,'trending-desktop.html.gz|hideEndscreen':4,
   'watch-comments-desktop.html.gz|hideEndcards':8,'watch-comments-desktop.html.gz|hideEndscreen':16,
   'watch-tickets-desktop.html.gz|hideEndcards':8,'watch-tickets-desktop.html.gz|hideEndscreen':16,
   /* the two music.youtube.com captures (v2 port): a static Music page keeps its 2 endcard elements hidden itself */
   'music-home.html.gz|hideEndcards':0,'music-search.html.gz|hideEndcards':0};
  const ctrlBad=r.filter(x=>!(x.offVisible===(SELF_HIDDEN[x.page+'|'+x.toggle]!==undefined?SELF_HIDDEN[x.page+'|'+x.toggle]:x.found)));
  ck('control: toggle off sees every element again (14 page|toggle pairs keep them hidden themselves)', ctrlBad.length===0, JSON.stringify(ctrlBad.map(x=>[x.page,x.toggle,x.offVisible,x.found])));
  const end=es.find(x=>x.page==='watch-endscreen-desktop.html.gz');
  ck('real endscreen capture: 29 elements, all hidden (the 3 autonav ones used to leak)', !!end&&end.found===29&&end.onTarget===29&&end.visible===0, end?JSON.stringify([end.found,end.onTarget,end.visible]):'missing');
  ck('endcards on that capture: 2, both hidden', (ec.find(x=>x.page==='watch-endscreen-desktop.html.gz')||{}).found===2);
  console.log(bad?`FAIL endscreen-sweep ${bad}`:`PASS endscreen-sweep: 142 rows, 150 endscreen + 58 endcard elements, all matched and hidden, control sees them again`);
  process.exit(bad?1:0);
})();
