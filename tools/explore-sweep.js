/* explore-sweep: hideExplore on the real Trending page (jsdom; Kotlin not run). Class under test: ytf-hide-explore.
   Real capture trending-desktop.html.gz: https://www.youtube.com/feed/trending, signed out, 2026-12-14. The URL lands on
   "/" but the page it serves is the Trending page: one ytd-browse[page-subtype="trending"] (this is what
   hideExplore's browse rule keys on), one ytd-rich-grid-renderer inside it, and the expanded guide's 16 entries.
   What the guide shows signed out: Home, Shorts, Subscriptions, You, History, Music, Movies & TV, Live, Show more/less,
   premium/YT-TV/YT-Music/YT-Kids/Labs, Report history. There is no entry titled "Explore" and none titled "Trending",
   so the two guide rules in filters.json have nothing to match here and cannot be measured without a signed-in guide.
   Exports run() for tools/explore-sweep-test.js. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const FX=path.join(root,'tests/dom-regression/fixtures/trending-desktop.html.gz');
function measure(on){
  const html=zlib.gunzipSync(fs.readFileSync(FX)).toString();
  const dom=new JSDOM(html,{url:'https://www.youtube.com/feed/trending',runScripts:'outside-only',pretendToBeVisual:true});
  const d=dom.window.document;
  const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  if(on)d.documentElement.classList.add('ytf-hide-explore');
  const q=s=>{const e=[...d.querySelectorAll(s)];return {n:e.length,h:e.filter(x=>dom.window.getComputedStyle(x).display==='none').length}};
  return {trendingBrowse:q('ytd-browse[page-subtype="trending"]'),grid:q('ytd-rich-grid-renderer'),
    guideEntries:q('ytd-guide-entry-renderer'),exploreGuide:q('ytd-guide-entry-renderer a[title="Explore"]'),
    trendingGuide:q('ytd-guide-entry-renderer a[title="Trending"]'),
    titles:[...d.querySelectorAll('ytd-guide-entry-renderer a[title]')].map(a=>a.getAttribute('title'))};
}
function run(){return {on:measure(true),off:measure(false)}}
module.exports={run};
if(require.main===module){const r=run();console.log('ON ',JSON.stringify(r.on));console.log('OFF',JSON.stringify(r.off))}
