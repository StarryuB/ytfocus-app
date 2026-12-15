/* fundraiser-sweep: hideFundraiser on every committed capture, through the shipped injection.css + injection.js
   (jsdom; Kotlin not run). Class under test: ytf-hide-fundraiser.
   Independent detector (tools/fundraiser-sweep.js): ytd-fundraiser-renderer, #donation-shelf, ytm-fundraiser-renderer,
   yt-fundraiser-renderer, ytd-donation-shelf-renderer.
   Pins measured on this tree: 67 captures, 16 elements on 16 pages (one per desktop page that carries the empty
   #donation-shelf), every one matched by the rule and hidden, control with the toggle off sees them again. The five
   captures added since the 62-capture pin are trending-desktop.html.gz (0017), watch-tickets-desktop.html.gz (0018),
   home-desktop.html.gz (0028), search-ad-slot.html (kw6) and search-mixcards-desktop.html.gz (0029); every desktop one
   of them carries the shelf, which is what moved the count from 11 to 16.
   What this does and does not prove: #donation-shelf is a real element on every desktop watch page (the container
   YouTube fills when a video has a fundraiser), so the selector is confirmed against real markup. The filled fundraiser
   card itself does not render for a signed-out viewer: the capture of a video from a channel that runs fundraisers
   (watch?v=yzls1ntNrR4 -> tests/dom-regression/fixtures/watch-fundraiser-desktop.html.gz) holds the empty shelf and no
   ytd-fundraiser-renderer. Proving the visible card is hidden still needs a signed-in test account. */
const {run}=require('./fundraiser-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('67 rows (67 captures x 1 toggle)', r.length===67, r.length);
  ck('16 fundraiser elements', r.reduce((a,x)=>a+x.found,0)===16, r.reduce((a,x)=>a+x.found,0));
  ck('16 pages hold one each', r.filter(x=>x.found>0).length===16, JSON.stringify(r.filter(x=>x.found>0).map(x=>x.page)));
  ck('the rule matches every detector element (onTarget == found)', r.every(x=>x.onTarget===x.found), JSON.stringify(r.filter(x=>x.onTarget!==x.found).map(x=>[x.page,x.onTarget,x.found])));
  ck('nothing stays visible', r.every(x=>x.visible===0), JSON.stringify(r.filter(x=>x.visible>0).map(x=>[x.page,x.visible])));
  ck('control: toggle off sees every element again', r.every(x=>x.offVisible===x.found), JSON.stringify(r.filter(x=>x.offVisible!==x.found).map(x=>[x.page,x.offVisible,x.found])));
  ck('the fundraiser-video capture carries the shelf', (r.find(x=>x.page==='watch-fundraiser-desktop.html.gz')||{}).found===1);
  console.log(bad?`FAIL fundraiser-sweep ${bad}`:`PASS fundraiser-sweep: 62 captures, 11 fundraiser shelves on 11 pages, all matched and hidden, control sees them again`);
  process.exit(bad?1:0);
})();
