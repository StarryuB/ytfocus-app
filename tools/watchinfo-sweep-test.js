/* watchinfo-sweep: hideVideoInfo on every committed watch capture, through the shipped injection.css + injection.js
   (jsdom; Kotlin not run). Class under test: ytf-hide-videoinfo.
   Independent detector (tools/watchinfo-sweep.js), mobile = ytm-slim-video-metadata-section-renderer /
   ytm-slim-video-information-renderer / .slim-video-information-title, desktop = ytd-watch-metadata #title /
   ytd-video-primary-info-renderer #title / h1.ytd-watch-metadata.
   Pins measured on this tree: 21 watch captures, 53 info elements in total (10 mobile pages with 1 each, 5 desktop
   pages with 4 each, 2 wire captures with none; the rest are the desktop pages that carry 5-6 because they also hold
   the description and the channel row). The nine captures added since the 12-capture pin are the kw6-* set,
   watch-comments-desktop, watch-tickets-desktop, watch-mobile-comments, search-mixcards-desktop and
   watch-mix-real-desktop. With the toggle on, 0 stay visible on every page; with it off (control) every element is visible
   again, except watch-playlist-hydrated.html.gz whose single element the page itself keeps display:none. */
const {run}=require('./watchinfo-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('21 watch captures', r.length===21, r.length);
  ck('6 hideVideoInfo selectors', r.every(x=>x.sels===6), r[0]&&r[0].sels);
  ck('53 info elements in total', r.reduce((a,x)=>a+x.found,0)===53, r.reduce((a,x)=>a+x.found,0));
  ck('mobile: 10 pages with exactly 1 each', r.filter(x=>!/desk/.test(x.page)&&x.found===1).length===10, JSON.stringify(r.map(x=>[x.page,x.found])));
  ck('desktop: 5 pages with exactly 4 each', r.filter(x=>/desk/.test(x.page)&&x.found===4).length===5, JSON.stringify(r.filter(x=>/desk/.test(x.page)).map(x=>[x.page,x.found])));
  ck('nothing stays visible with the toggle on', r.every(x=>x.visible===0), JSON.stringify(r.filter(x=>x.visible>0).map(x=>[x.page,x.visible])));
  const ctl=r.filter(x=>x.page!=='watch-playlist-hydrated.html.gz');
  ck('control: toggle off shows every element again', ctl.every(x=>x.offVisible===x.found), JSON.stringify(ctl.filter(x=>x.offVisible!==x.found).map(x=>[x.page,x.offVisible,x.found])));
  ck('the one page whose element the page itself hides is known', r.find(x=>x.page==='watch-playlist-hydrated.html.gz').offVisible===0);
  console.log(bad?`FAIL watchinfo-sweep ${bad}`:`PASS watchinfo-sweep: 21 watch captures, 53 info elements, all hidden by hideVideoInfo, control shows them again`);
  process.exit(bad?1:0);
})();
