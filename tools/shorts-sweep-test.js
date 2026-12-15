/* shorts-sweep: hideShorts on every committed capture, through the shipped injection.css + injection.js
   (jsdom; Kotlin not run). Class under test: ytf-hide-shorts.
   Independent detector (tools/shorts-sweep.js): the real Shorts surfaces - ytm-reel-shelf-renderer,
   ytm-shorts-lockup-view-model(-v2), ytm-reel-item-renderer, yt-tab-shape[tab-title="Shorts"], .pivot-shorts on
   mobile; ytd-reel-item-renderer, ytd-reel-shelf-renderer, ytd-rich-shelf-renderer[is-shorts], the guide/mini-guide
   Shorts entries and yt-tab-shape on desktop.
   Pins: 71 captures, 289 Shorts surfaces on 38 pages (the v2 port added embed-m, music-home, music-search and m-search-shorts), none visible with the toggle on (search-mixcards-desktop.html.gz,
   0029, is the capture added since the 66-capture pin: 15 Shorts lockups, 1 more page). Control: with the toggle off the
   (re-pinned 2026-12-14 after four new captures landed: trending-desktop.html.gz (0017), watch-tickets-desktop.html.gz
   (0018), home-desktop.html.gz (0028) and search-ad-slot.html (kw6 channel-page work), which added 8 surfaces on 3 pages.)
   same detector sees them again; on 3 pages YouTube itself already hides some (channel-videos x2: 3 found / 2 visible
   off; watch-mix-mobile: 7 / 1), so the control is offVisible <= found with at least 13 fully restored pages. */
const {run}=require('./shorts-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('71 captures', r.length===71, r.length);
  ck('289 Shorts surfaces', r.reduce((a,x)=>a+x.found,0)===289, r.reduce((a,x)=>a+x.found,0));
  ck('38 pages carry a Shorts surface', r.filter(x=>x.found>0).length===38, r.filter(x=>x.found>0).length);
  ck('nothing stays visible with the toggle on', r.every(x=>x.visible===0), JSON.stringify(r.filter(x=>x.visible>0).map(x=>[x.page,x.visible])));
  ck('every surface the detector finds is hidden', r.every(x=>x.hidden===x.found), JSON.stringify(r.filter(x=>x.hidden!==x.found).map(x=>[x.page,x.hidden,x.found])));
  ck('control: toggle off restores them (offVisible <= found, and every page with nothing page-hidden restores fully)',
     r.every(x=>x.offVisible<=x.found) && r.filter(x=>x.found>0&&x.offVisible===x.found).length>=13,
     JSON.stringify(r.filter(x=>x.found>0).map(x=>[x.page,x.offVisible,x.found])));
  ck('channel-shorts: 39 lockups all hidden', (r.find(x=>x.page==='channel-shorts.html.gz')||{}).hidden===39);
  console.log(bad?`FAIL shorts-sweep ${bad}`:`PASS shorts-sweep: 71 captures, 289 Shorts surfaces on 38 pages, all hidden, control restores them`);
  process.exit(bad?1:0);
})();
