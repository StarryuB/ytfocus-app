/* pagegate-sweep: hideHome and hideSubscriptions on the real captures, through the shipped injection.js + filters.json
   (jsdom; Kotlin not run). Classes under test: ytf-hide-home, ytf-hide-subscriptions.
   Pins: injection.js sets data-ytf-page from the path; home capture = 4 real elements (rich grid 1, rich section 2,
   feed nudge 1), 4/4 hidden; subscriptions capture = 1 ytm-browse, hidden. Controls: toggle off -> 0 hidden by us;
   the same markup at a path that is not that page -> 0 hidden. */
const {run}=require('./pagegate-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  const home=r.find(x=>x.page==='home.html.gz'), subs=r.find(x=>x.page==='subscriptions.html.gz');
  const desk=r.find(x=>x.page==='home-desktop.html.gz');
  ck('three pages measured', r.length===3, r.length);
  ck('desktop home: injection.js sets data-ytf-page=home', desk.pageAttr==='home', desk.pageAttr);
  ck('desktop home: 3 real elements found (grid + 2 rich sections)', desk.found===3, desk.found);
  ck('desktop home: all 3 hidden (the 2 Shorts sections used to leak)', desk.hidden===3, desk.hidden);
  ck('desktop home: control, toggle off -> nothing hidden', desk.offHidden===0, desk.offHidden);
  ck('desktop home: documented, the page-subtype rule also hides the same markup at /results', desk.otherHidden===desk.otherExpect, desk.otherHidden);
  ck('home: injection.js sets data-ytf-page=home', home.pageAttr==='home', home.pageAttr);
  ck('home: toggle class on <html>', home.classOn);
  ck('home: 4 real elements found', home.found===4, home.found);
  ck('home: all 4 hidden', home.hidden===4, home.hidden);
  ck('home: rich grid + rich section + feed nudge each hidden', home.perTag['ytm-rich-grid-renderer'][0]===1 && home.perTag['ytm-rich-section-renderer'][0]===2 && home.perTag['ytm-feed-nudge-renderer'][0]===1, JSON.stringify(home.perTag));
  ck('home: control, toggle off -> nothing hidden', home.offHidden===0, home.offHidden);
  ck('home: control, same markup at /results -> nothing hidden', home.otherHidden===0, home.otherHidden);
  ck('subscriptions: injection.js sets data-ytf-page=subscriptions', subs.pageAttr==='subscriptions', subs.pageAttr);
  ck('subscriptions: the page browse is found and hidden', subs.found===1 && subs.hidden===1, subs.hidden+'/'+subs.found);
  ck('subscriptions: control, toggle off -> nothing hidden', subs.offHidden===0, subs.offHidden);
  ck('subscriptions: control, same markup at / -> nothing hidden', subs.otherHidden===0, subs.otherHidden);
  console.log(bad?`FAIL pagegate-sweep ${bad}`:'PASS pagegate-sweep: hideHome 4/4 on the home capture, hideSubscriptions 1/1 on the subscriptions capture, both controls clean');
  process.exit(bad?1:0);
})();
