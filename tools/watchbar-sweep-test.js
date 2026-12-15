/* watchbar-sweep: hideActionBar and hideChannelBar on every committed watch capture, through the shipped
   injection.css + injection.js (jsdom; Kotlin not run). Classes under test: ytf-hide-actionbar, ytf-hide-channelbar.
   Independent detector (tools/watchbar-sweep.js):
     hideActionBar  mobile = ytm-slim-video-action-bar-renderer, yt-compactify-video-action-bar-view-model ; desktop = ytd-watch-metadata #actions
     hideChannelBar mobile = ytm-slim-owner-renderer, yt-compact-channel-bar-view-model, yt-subscribe-button-view-model ; desktop = ytd-watch-metadata #owner
   Pins measured on this tree: 21 watch captures x 2 toggles = 42 rows, 19 action-bar elements and 21 channel-bar
   elements. The nine captures added since the 12-capture pin are the kw6-* set, watch-comments-desktop,
   watch-tickets-desktop, watch-mobile-comments, search-mixcards-desktop, watch-mix-real-desktop and the two wire
   dumps (desk-watch, mob-watch, which carry no bar).
   Leak found and fixed 2026-12-14: on watch-kotlin-live.html the action bar sits under
   ytm-slim-video-metadata-section-renderer with no ytm-watch above it, so the rule that required ytm-watch left it visible;
   the capture now hides it too. With either toggle on, 0 elements stay visible; with it off (control) all are visible again. */
const {run}=require('./watchbar-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('42 rows (21 captures x 2 toggles)', r.length===42, r.length);
  const ab=r.filter(x=>x.toggle==='hideActionBar'), cb=r.filter(x=>x.toggle==='hideChannelBar');
  ck('19 action-bar elements', ab.reduce((a,x)=>a+x.found,0)===19, ab.reduce((a,x)=>a+x.found,0));
  ck('21 channel-bar elements', cb.reduce((a,x)=>a+x.found,0)===21, cb.reduce((a,x)=>a+x.found,0));
  ck('hideActionBar has 4 selectors, hideChannelBar 4', ab.every(x=>x.sels===4)&&cb.every(x=>x.sels===4), JSON.stringify([ab[0]&&ab[0].sels,cb[0]&&cb[0].sels]));
  ck('nothing stays visible with either toggle on', r.every(x=>x.visible===0), JSON.stringify(r.filter(x=>x.visible>0).map(x=>[x.page,x.toggle,x.visible])));
  ck('control: toggle off shows every element again', r.every(x=>x.offVisible===x.found), JSON.stringify(r.filter(x=>x.offVisible!==x.found).map(x=>[x.page,x.toggle,x.offVisible,x.found])));
  const kotlin=ab.find(x=>x.page==='watch-kotlin-live.html');
  ck('the page whose action bar had no ytm-watch ancestor is hidden now', !!kotlin&&kotlin.found===1&&kotlin.hidden===1&&kotlin.visible===0, kotlin?JSON.stringify([kotlin.found,kotlin.hidden]):'missing');
  console.log(bad?`FAIL watchbar-sweep ${bad}`:`PASS watchbar-sweep: 42 rows, 19 action-bar + 21 channel-bar elements, all hidden, control shows them again`);
  process.exit(bad?1:0);
})();
