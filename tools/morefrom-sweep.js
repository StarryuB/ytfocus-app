/* morefrom-sweep: hideMoreFromYouTube at the JS level, with the real injection.js on a real capture (jsdom).
   Config flag: hideMoreFromYouTube. There is no CSS rule for this toggle: injection.js finds the guide section whose
   title is "More from YouTube" (or "Them tu YouTube") and sets display:none on that section.
   Real capture trending-desktop.html.gz carries the expanded desktop guide with two titled sections, "Explore" and
   "More from YouTube", so the rule has a real target here.
   Exports run() for tools/morefrom-sweep-test.js. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const SRC=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const FL=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const FX=path.join(root,'tests/dom-regression/fixtures/trending-desktop.html.gz');
async function load(on){
  const html=zlib.gunzipSync(fs.readFileSync(FX)).toString();
  const dom=new JSDOM(html,{url:'https://www.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const cfg={hideMoreFromYouTube:on,hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:true};
  dom.window.eval(SRC.replace('__YTF_SELECTORS__',JSON.stringify(FL.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  await new Promise(r=>setTimeout(r,500));
  const d=dom.window.document;
  const secs=[...d.querySelectorAll('ytd-guide-section-renderer')].map(s=>{
    const t=(s.querySelector('#guide-section-title')||{textContent:''}).textContent.trim();
    return {title:t,hidden:dom.window.getComputedStyle(s).display==='none'};
  });
  return secs;
}
async function run(){return {on:await load(true),off:await load(false)}}
module.exports={run};
if(require.main===module)run().then(r=>console.log(JSON.stringify(r)));
