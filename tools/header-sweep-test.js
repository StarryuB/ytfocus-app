/* header-sweep: hideHeader over every committed capture, through the shipped filters.json CSS (jsdom; Kotlin not run).
   Class under test: ytf-hide-header.
   Pins measured on this tree: 29 pages carry a header piece, 38 pieces total (mobile logo, page title, Open App button; desktop masthead),
   26/26 hidden with the toggle on, and on all 19 pages the search input stays visible (the mobile bar must survive,
   otherwise the user loses search). Control: with the toggle off nothing is hidden by us on 14 pages; on 5 pages
   YouTube itself already hides a piece (channel-videos x2, playlist-m-PLFgquLn, watch-playlist-hydrated), which is why
   the control is "offHidden <= found" plus ">= 14 pages fully restored". */
const {run}=require('./header-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
const r=run();
const found=r.reduce((a,x)=>a+x.goneFound,0), hidden=r.reduce((a,x)=>a+x.goneHidden,0);
ck('34 pages carry a header piece', r.length===34, r.length);  /* +5 captures on 2026-12-14: trending-desktop, watch-tickets-desktop, home-desktop, search-ad-slot, search-mixcards-desktop */
ck('43 header pieces found', found===43, found);
ck('every header piece hidden with the toggle on', hidden===found, hidden+'/'+found);
ck('every page keeps its search input visible', r.every(x=>x.searchFound>0 && x.searchHidden===0), JSON.stringify(r.filter(x=>x.searchHidden>0).map(x=>x.page)));
ck('mobile: the top bar itself is never hidden', r.every(x=>!x.per['ytm-mobile-topbar-renderer']), 'n/a');
ck('desktop: the masthead is hidden on all 9 desktop captures that have one', r.filter(x=>x.per['ytd-masthead']).length===9 && r.filter(x=>x.per['ytd-masthead']).every(x=>x.per['ytd-masthead'].hidden===1), r.filter(x=>x.per['ytd-masthead']).length);
ck('control: nothing hidden by us with the toggle off, on at least 14 pages', r.filter(x=>x.offHidden===0).length>=14 && r.every(x=>x.offHidden<=x.goneFound), r.filter(x=>x.offHidden===0).length);
console.log(bad?`FAIL header-sweep ${bad}`:`PASS header-sweep: 34 pages, 43 header pieces, all hidden, search stays visible, control clean`);
process.exit(bad?1:0);
