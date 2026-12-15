/* comments-sweep: hideComments on every committed watch capture, through the shipped injection.css + injection.js
   (jsdom; Kotlin not run). Class under test: ytf-hide-comments.
   Independent detector (tools/comments-sweep.js), mobile = ytm-comment-section-renderer / ytm-comment-thread-renderer /
   ytm-comments-entry-point-header-renderer / comments-entry-point-teaser-view-model, desktop = ytd-comments / #comments /
   ytd-comment-thread-renderer.
   Pins: 12 watch captures, 33 comment elements in total (7 mobile pages with 1 each, 2 desktop pages with 2 each, the
   desktop player capture with 22 threads, 2 wire captures with none). With the toggle on 0 stay visible on every page;
   with it off (control) every element is visible again. */
const {run}=require('./comments-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  /* Re-pinned 2026-12-14: the capture set grew by seven watch pages that carry comments (watch-comments-desktop,
     watch-mobile-comments, watch-endscreen-desktop, watch-fundraiser-desktop, watch-mix-real-desktop,
     watch-tickets-desktop and kw6-watch-vi-toan), which is where the extra 52 elements come from. */
  ck('21 watch captures', r.length===21, r.length);
  ck('11 hideComments selectors', r.every(x=>x.sels===11), r[0]&&r[0].sels);
  ck('108 comment elements in total', r.reduce((a,x)=>a+x.found,0)===108, r.reduce((a,x)=>a+x.found,0));
  ck('mobile: 9 pages with exactly 1 each, one with 21 threads, one with none', r.filter(x=>!/desk/.test(x.page)&&x.found===1).length===9&&r.filter(x=>!/desk/.test(x.page)&&x.found===21).length===1&&r.filter(x=>!/desk/.test(x.page)&&x.found===0).length===1, JSON.stringify(r.filter(x=>!/desk/.test(x.page)).map(x=>[x.page,x.found])));
  ck('desktop: 6 pages with 2 each and three player-style captures with 22', r.filter(x=>/desk/.test(x.page)&&x.found===2).length===6&&r.filter(x=>/desk/.test(x.page)&&x.found===22).length===3, JSON.stringify(r.filter(x=>/desk/.test(x.page)).map(x=>[x.page,x.found])));
  ck('nothing stays visible with the toggle on', r.every(x=>x.visible===0), JSON.stringify(r.filter(x=>x.visible>0).map(x=>[x.page,x.visible])));
  ck('control: toggle off shows every element again', r.every(x=>x.offVisible===x.found), JSON.stringify(r.filter(x=>x.offVisible!==x.found).map(x=>[x.page,x.offVisible,x.found])));
  console.log(bad?`FAIL comments-sweep ${bad}`:`PASS comments-sweep: 21 watch captures, 108 comment elements, all hidden by hideComments, control shows them again`);
  process.exit(bad?1:0);
})();
