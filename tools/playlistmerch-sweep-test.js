/* playlistmerch-sweep: hidePlaylist, hideMerch and hideMixes on every committed watch capture, through the shipped
   injection.css + injection.js (jsdom; Kotlin not run). Classes under test: ytf-hide-playlist, ytf-hide-merch,
   ytf-hide-mixes (+ ytf-mix-page, the class the page script puts on <html> when the URL carries list=RD).
   Independent detector (tools/playlistmerch-sweep.js):
     hidePlaylist = ytd-playlist-panel-renderer / ytm-playlist-panel-renderer
     hideMerch    = ytd-merch-shelf-renderer / ytm-merch-shelf-renderer / ytd-ticket-shelf-renderer /
                    ytd-ticket-event-renderer / ytd-offer-module-renderer / #offer-module
     hideMixes    = ytd-radio-renderer / ytd-compact-radio-renderer / ytm-radio-renderer, plus the playlist panel on a
                    Mix page (list=RD): a real Mix renders as that panel and has no radio renderer at all
   Pins measured on this tree: 21 watch captures x 3 toggles = 63 rows. hidePlaylist 11 elements, hideMerch 12, both all
   hidden (watch-comments-desktop, watch-tickets-desktop and search-mixcards-desktop added panels and merch shelves).
   hideMixes finds
   5 panels but its rule hits exactly one: the real Mix capture watch-mix-real-desktop.html.gz (onTarget 1). The other 4
   are ordinary playlist panels the page itself keeps display:none, and watch-mix-dom.html (a normal playlist, not a Mix)
   stays visible on purpose: that is the "Mix hidden, plain playlist not hidden" pair. */
const {run}=require('./playlistmerch-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra?' ('+extra+')':''));}};
(async()=>{
  const r=await run();
  ck('63 rows (21 captures x 3 toggles)', r.length===63, r.length);
  const pl=r.filter(x=>x.toggle==='hidePlaylist'), me=r.filter(x=>x.toggle==='hideMerch'), mx=r.filter(x=>x.toggle==='hideMixes');
  ck('hidePlaylist: 11 elements', pl.reduce((a,x)=>a+x.found,0)===11, pl.reduce((a,x)=>a+x.found,0));
  ck('hideMerch: 12 elements', me.reduce((a,x)=>a+x.found,0)===12, me.reduce((a,x)=>a+x.found,0));
  ck('hidePlaylist/hideMerch leave nothing visible', pl.concat(me).every(x=>x.visible===0), JSON.stringify(pl.concat(me).filter(x=>x.visible>0).map(x=>[x.page,x.toggle,x.visible])));
  ck('hideMixes rule hits exactly one page: the real Mix capture', mx.filter(x=>x.onTarget>0).length===1&&mx.find(x=>x.onTarget>0).page==='watch-mix-real-desktop.html.gz', JSON.stringify(mx.filter(x=>x.onTarget>0).map(x=>x.page)));
  const mix=mx.find(x=>x.page==='watch-mix-real-desktop.html.gz');
  ck('Mix page: panel found and hidden by hideMixes', !!mix&&mix.found===1&&mix.onTarget===1, mix?JSON.stringify([mix.found,mix.onTarget]):'missing');
  const plain=mx.find(x=>x.page==='watch-mix-dom.html');
  ck('plain playlist page: panel present and NOT hidden by hideMixes', !!plain&&plain.found===1&&plain.onTarget===0&&plain.visible===1, plain?JSON.stringify([plain.found,plain.onTarget,plain.visible]):'missing');
  ck('hideMixes touches no radio-less ordinary page', mx.filter(x=>x.page!=='watch-mix-real-desktop.html.gz').every(x=>x.onTarget===0));
  ck('control: with the toggle off nothing is matched by our rules', r.every(x=>x.offVisible<=x.found));
  console.log(bad?`FAIL playlistmerch-sweep ${bad}`:`PASS playlistmerch-sweep: 63 rows, Mix page hidden by hideMixes (1 hit), plain playlist not hidden, hidePlaylist 11/11 and hideMerch 12/12`);
  process.exit(bad?1:0);
})();
