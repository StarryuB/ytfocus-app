/* explore-sweep: hideExplore on the real Trending capture, through the shipped filters.json CSS (jsdom; Kotlin not run).
   Class under test: ytf-hide-explore.
   Pins: the page carries exactly one ytd-browse[page-subtype="trending"] and the toggle hides it (1/1); control with the
   toggle off hides nothing. The guide rules are proven unmeasurable here, not assumed: the capture's 16 guide entries
   include no entry titled "Explore" and none titled "Trending", so the test asserts that absence explicitly (a guard
   against a vacuous pass if the rule silently started matching nothing after a page change). */
const {run}=require('./explore-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
const r=run();
ck('trending page found', r.on.trendingBrowse.n===1, r.on.trendingBrowse.n);
ck('hideExplore hides the trending browse', r.on.trendingBrowse.h===1, r.on.trendingBrowse.h+'/'+r.on.trendingBrowse.n);
ck('control: toggle off -> not hidden', r.off.trendingBrowse.h===0, r.off.trendingBrowse.h);
ck('the guide in this capture has 16 entries', r.on.guideEntries.n===16, r.on.guideEntries.n);
ck('no guide entry titled Explore (so the guide rule is unmeasurable signed out)', r.on.exploreGuide.n===0, r.on.exploreGuide.n);
ck('no guide entry titled Trending', r.on.trendingGuide.n===0, r.on.trendingGuide.n);
ck('the guide does carry the Explore children (Music, Movies & TV, Live), so the capture is the real expanded guide',
   ['Music','Movies & TV','Live'].every(t=>r.on.titles.includes(t)), JSON.stringify(r.on.titles));
ck('hideExplore leaves the guide itself alone (it hides the page, not the nav)', r.on.guideEntries.h===0, r.on.guideEntries.h);
console.log(bad?`FAIL explore-sweep ${bad}`:'PASS explore-sweep: real trending page, browse hidden 1/1, control clean, guide has no Explore entry to measure');
process.exit(bad?1:0);
