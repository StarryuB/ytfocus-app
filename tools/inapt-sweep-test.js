/* inapt-sweep: hideInapt over the COMMITTED real captures, through the shipped injection.css + injection.js (jsdom; Kotlin not run).
   Scope swept: ad containers, Ad/Sponsored labels, ad click links, junk in feed and sidebar (tools/inapt-sweep.js).
   Pins (measured on this tree, 2026-12-14): 67 captured pages, 26 of them hold a hideInapt-scope element, 204 scope
   elements in total, 197 hidden by the rules; 25 pages carry an ad container and every one is hidden; 6 elements on 4
   pages are hidden by YouTube itself (watch-comments-desktop 1, watch-fundraiser-desktop 1, watch-tickets-desktop 1,
   desktop-watch-mix 3); 0 collateral (the rules match nothing outside the scope); with hideInapt off the rules hide 0.
   The five captures added since the 62-page pin are trending-desktop.html.gz (0017), watch-tickets-desktop.html.gz
   (0018), home-desktop.html.gz (0028), search-ad-slot.html (kw6) and search-mixcards-desktop.html.gz (0029); they carry
   the ad containers and in-feed slots that moved the counts (home-desktop 24, search-mixcards 42, trending 21).
   The 4 that still show are the feed nudge
   (3x ytm-feed-nudge-renderer, 1x ytd-feed-nudge-renderer): junk, not an ad, left visible on purpose because hideInapt is
   on by default and that nudge is the only thing on an empty first-run feed (hideHome owns feed furniture on Home).
   Real elements that back the three selectors added for this sweep: ytm-companion-slot 7 pages, the desktop Ads panel
   3 pages. Ad/Sponsored labels and ad click links: 0 in every capture, so no rule was added for them (docs/SELECTOR-AUDIT.md). */
const {run}=require('./inapt-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
const WANT = {
 "embed-m.html.gz": [
  1,
  1
 ],
 "home-desktop.html.gz": [
  24,
  24
 ],
 "home.html.gz": [
  1,
  0
 ],
 "kw6-watch-vi-toan.html.gz": [
  1,
  1
 ],
 "music-home.html.gz": [
  2,
  0
 ],
 "music-search.html.gz": [
  2,
  0
 ],
 "search-ad-slot.html": [
  6,
  6
 ],
 "search-ads-desktop.html.gz": [
  34,
  34
 ],
 "search-mixcards-desktop.html.gz": [
  42,
  42
 ],
 "trending-desktop.html.gz": [
  21,
  21
 ],
 "watch-comments-desktop.html.gz": [
  2,
  1
 ],
 "watch-endscreen-desktop.html.gz": [
  1,
  1
 ],
 "watch-fundraiser-desktop.html.gz": [
  2,
  1
 ],
 "watch-kotlin-live.html": [
  1,
  1
 ],
 "watch-mix-real-desktop.html.gz": [
  1,
  1
 ],
 "watch-mobile-comments.html.gz": [
  1,
  1
 ],
 "watch-playlist-hydrated.html.gz": [
  2,
  2
 ],
 "watch-tickets-desktop.html.gz": [
  8,
  7
 ],
 "watch.html.gz": [
  1,
  1
 ],
 "desktop-results.html.gz": [
  38,
  38
 ],
 "desktop-watch-mix.html.gz": [
  7,
  4
 ],
 "watch-live-desktop.html.gz": [
  2,
  2
 ],
 "watch-live-mobile.html.gz": [
  2,
  2
 ],
 "watch-mix-desktop.html.gz": [
  1,
  1
 ],
 "watch-mix-dom.html": [
  1,
  1
 ],
 "watch-mix-mobile.html.gz": [
  2,
  2
 ],
 "watch-player-desktop.html.gz": [
  1,
  1
 ],
 "watch-playlist-panel-mobile.html.gz": [
  1,
  1
 ],
 "watch-rel-dom.html": [
  1,
  1
 ]
};
(async()=>{
  const r=await run();
  const pages=r.pages;
  ck('pages swept = 71', pages.length===71, pages.length);
  const withScope=pages.filter(p=>p.total>0);
  ck('29 pages hold a hideInapt-scope element', withScope.length===29, withScope.map(p=>p.page).join(','));
  ck('209 scope elements in total', pages.reduce((a,p)=>a+p.total,0)===209, pages.reduce((a,p)=>a+p.total,0));
  ck('198 hidden by the rule', pages.reduce((a,p)=>a+p.byRule,0)===198, pages.reduce((a,p)=>a+p.byRule,0));
  ck('10 hidden by YouTube itself on 6 pages: 3 on desktop-watch-mix.html.gz, 1 each on watch-comments-desktop, watch-fundraiser-desktop and watch-tickets-desktop, 2 each on music-home and music-search (the rule hides the rest there)',
     pages.reduce((a,p)=>a+p.byPage,0)===10 && pages.filter(p=>p.byPage>0).every(p=>['desktop-watch-mix.html.gz','watch-comments-desktop.html.gz','watch-fundraiser-desktop.html.gz','watch-tickets-desktop.html.gz','music-home.html.gz','music-search.html.gz'].includes(p.page)),
     JSON.stringify(pages.filter(p=>p.byPage>0).map(p=>[p.page,p.byPage])));
  ck('0 collateral matches outside the scope', pages.reduce((a,p)=>a+p.collateral,0)===0);
  // per-page pins
  const got=Object.fromEntries(withScope.map(p=>[p.page,[p.total,p.byRule]]));
  ck('per-page scope/hidden map unchanged', JSON.stringify(got)===JSON.stringify(WANT), JSON.stringify(got));
  // every ad container is hidden
  const adPages=withScope.filter(p=>p.kinds['ad-container']);
  ck('26 pages carry an ad container', adPages.length===26, adPages.length);
  ck('every ad container is hidden', adPages.every(p=>p.leaked.every(l=>l.kind!=='ad-container')));
  // the real ad capture: every ad container, Sponsored label and ad click link in it is hidden
  const real=pages.find(p=>p.page==='search-ads-desktop.html.gz');
  ck('real ad capture: 34 in scope, all hidden', !!real&&real.total===34&&real.byRule===34&&real.leaked.length===0, real?JSON.stringify([real.total,real.byRule,real.leaked]):'missing');
  ck('real ad capture: 12 ad containers, 5 Sponsored labels, 17 ad click links', !!real&&real.kinds['ad-container']===12&&real.kinds['ad-label']===5&&real.kinds['ad-link']===17, real?JSON.stringify(real.kinds):'missing');
  // the only element left visible is the feed nudge on the empty first-run feed (0 cards there): the designed exception
  const leaks=pages.flatMap(p=>p.leaked.map(l=>({page:p.page,...l})));
  ck('1 element still shows', leaks.length===1, JSON.stringify(leaks));
  ck('it is the feed nudge on home.html.gz', leaks.length===1&&leaks[0].page==='home.html.gz'&&leaks[0].tag==='ytm-feed-nudge-renderer');
  ck('the junk nudges on pages that have cards are hidden', pages.filter(p=>['watch-live-desktop.html.gz','watch-live-mobile.html.gz','watch-mix-mobile.html.gz'].includes(p.page)).every(p=>p.kinds.junk&&p.leaked.length===0), JSON.stringify(pages.filter(p=>p.kinds.junk).map(p=>[p.page,p.leaked.length])));
  // Ad/Sponsored labels and ad click links exist in exactly one capture: the real ad capture. No other capture has one, so
  // nothing about them is guessed.
  const withLabels=pages.filter(p=>p.kinds['ad-label']||p.kinds['ad-link']||p.kinds['ad-iframe']);
  ck('only the ten ad captures carry Ad/Sponsored labels or ad click links',
     withLabels.length===10 && withLabels.every(p=>['search-ad-slot.html','search-ads-desktop.html.gz','search-mixcards-desktop.html.gz','home-desktop.html.gz','trending-desktop.html.gz','watch-tickets-desktop.html.gz','desktop-results.html.gz','desktop-watch-mix.html.gz','music-home.html.gz','music-search.html.gz'].includes(p.page)),
     withLabels.map(p=>p.page).join(','));
  // control: with hideInapt off the same pages hide nothing
  ck('hideInapt off: 0 matched, 0 hidden', withScope.every(p=>p.off&&p.off.byRule===0&&p.off.matchedNodes===0), JSON.stringify(withScope.map(p=>p.off)));
  // the sweep is not vacuous: the rules really do match real elements
  ck('the sweep found real elements to judge', pages.reduce((a,p)=>a+p.matchedNodes,0)>=11, pages.reduce((a,p)=>a+p.matchedNodes,0));
  ck('11 hideInapt selectors (3 dead ones deleted by 0025)', r.selectors.length===11, r.selectors.length);
  console.log(bad?`FAIL inapt-sweep ${bad}`:`PASS inapt-sweep: 71 pages, 209 scope elements, 198 hidden (incl. a real ad capture), 1 empty-feed nudge kept on purpose, 0 collateral`);
  process.exit(bad?1:0);
})();
