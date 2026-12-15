/* sidebar-sweep: hideSidebar and hideRecommended on every committed watch capture, through the shipped
   injection.css + injection.js (jsdom; Kotlin not run).
   Independent detector (tools/sidebar-sweep.js): a recommended card is a watch link inside the secondary column
   (#secondary, #related, ytd-watch-next-secondary-results-renderer, ytm-single-column-watch-next-results-renderer,
   [section-identifier="related-items"]).
   Classes under test: ytf-hide-sidebar and ytf-hide-recommended.
   Pins: 21 watch captures x 2 toggles = 42 rows (watch-comments-desktop, watch-tickets-desktop and
   search-mixcards-desktop are the captures added since the 19-capture pin). With the toggle on, 0 recommended cards stay visible on every page that has any;
   with both toggles off (control) every card is visible again, so it is the rule that hides them.
   hideSidebar used to match 0 elements on mobile (its 3 selectors were desktop-only): the mobile column
   ytm-single-column-watch-next-results-renderer was only hidden because hideRecommended is on by default. Added
   2026-12-14 from the real captures (8 mobile watch pages, 5 to 24 cards each). */
const {run}=require('./sidebar-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('21 watch captures x 2 toggles = 42 rows', r.length===42, r.length);
  const pages=[...new Set(r.map(x=>x.page))];
  ck('21 distinct pages', pages.length===21, pages.length);
  // the sweep is not vacuous: there are cards to judge
  const withCards=r.filter(x=>x.cardsBefore>0);
  ck('pages with recommended cards exist', withCards.length>=8, withCards.length);
  ck('every row hides every recommended card when the toggle is on', r.every(x=>x.stillVisible===0), JSON.stringify(r.filter(x=>x.stillVisible>0).map(x=>[x.page,x.toggle,x.stillVisible])));
  // control: with the toggle off the same detector sees them all
  ck('control: toggle off shows every card again', r.every(x=>x.offVisible===x.cardsBefore), JSON.stringify(r.filter(x=>x.offVisible!==x.cardsBefore).map(x=>[x.page,x.toggle,x.offVisible,x.cardsBefore])));
  // the mobile column that used to leak
  for(const page of ['watch.html.gz','watch-live-mobile.html.gz','watch-mix-mobile.html.gz','watch-rel-dom.html','watch-kotlin-live.html','watch-playlist-hydrated.html.gz']){
    const row=r.find(x=>x.page===page&&x.toggle==='hideSidebar');
    ck(page+': hideSidebar matches the mobile column and hides it', !!row&&row.matched>=1&&row.stillVisible===0&&row.cardsBefore>0, row?JSON.stringify([row.matched,row.cardsBefore,row.stillVisible]):'missing');
  }
  // desktop side is unchanged
  for(const page of ['watch-player-desktop.html.gz','watch-live-desktop.html.gz','watch-mix-desktop.html.gz']){
    const row=r.find(x=>x.page===page&&x.toggle==='hideSidebar');
    ck(page+': desktop sidebar still hidden', !!row&&row.stillVisible===0, row?String(row.stillVisible):'missing');
  }
  console.log(bad?`FAIL sidebar-sweep ${bad}`:`PASS sidebar-sweep: 21 watch captures, hideSidebar and hideRecommended leave 0 recommended cards visible, control shows them again`);
  process.exit(bad?1:0);
})();
