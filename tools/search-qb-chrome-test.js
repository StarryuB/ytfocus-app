/* A blocked search query must never hide the page chrome: on some m.youtube.com variants the only match for the
   searchResults list is a wrapper around the whole page (topbar, pivot bar), and hiding it blanked the page
   (rig 2026-12-12: query "asmr" -> white page, no topbar, no bottom nav; a clean query on the same build kept both).
   Synthetic DOM, real injection.js, jsdom. Usage: NODE_PATH=<jsdom> node tools/search-qb-chrome-test.js */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const card=t=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>';
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)fails++};
function mk(html,url){
  const dom=new JSDOM('<!doctype html><html lang="en"><body>'+html+'</body></html>',{url:url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window;Object.defineProperty(w,'innerHeight',{value:500});
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx'],hideChannels:[],showKeywords:[],showChannels:[]})));
  return w;
}
(async()=>{
  /* 1. page-wide wrapper variant: the only searchResults match holds the topbar */
  const w1=mk('<ytm-app><ytm-single-column-browse-results-renderer><ytm-mobile-topbar-renderer><ytm-home-logo></ytm-home-logo></ytm-mobile-topbar-renderer>'+card('zzqx one')+'</ytm-single-column-browse-results-renderer><ytm-pivot-bar-renderer></ytm-pivot-bar-renderer></ytm-app>','https://m.youtube.com/results?search_query=zzqx');
  const d1=w1.document;await sleep(500);
  const wrap=d1.querySelector('ytm-single-column-browse-results-renderer'),top=d1.querySelector('ytm-mobile-topbar-renderer'),c1=d1.querySelector('ytm-video-with-context-renderer');
  ok(!wrap.classList.contains('ytf-keyword-hidden'),'page-wide wrapper is not hidden (the chrome would go with it)');
  ok(!top.classList.contains('ytf-keyword-hidden'),'topbar stays visible');
  ok(c1.classList.contains('ytf-keyword-hidden'),'the card itself is hidden instead');
  w1.close();
  /* 2. normal variant: the section list is the container and the topbar lives outside it */
  const w2=mk('<ytm-app><ytm-mobile-topbar-renderer></ytm-mobile-topbar-renderer><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>'+card('zzqx two')+'</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search><ytm-pivot-bar-renderer></ytm-pivot-bar-renderer></ytm-app>','https://m.youtube.com/results?search_query=zzqx');
  const d2=w2.document;await sleep(500);
  const list=d2.querySelector('ytm-section-list-renderer'),top2=d2.querySelector('ytm-mobile-topbar-renderer');
  ok(list.classList.contains('ytf-keyword-hidden'),'normal variant: the section list is hidden');
  ok(!top2.classList.contains('ytf-keyword-hidden'),'normal variant: topbar untouched');
  w2.close();
  /* 3. clean query hides nothing */
  const w3=mk('<ytm-app><ytm-search><ytm-section-list-renderer>'+card('guitar')+'</ytm-section-list-renderer></ytm-search></ytm-app>','https://m.youtube.com/results?search_query=guitar');
  const d3=w3.document;await sleep(500);
  ok(!d3.querySelector('ytm-section-list-renderer').classList.contains('ytf-keyword-hidden'),'clean query: nothing hidden');
  w3.close();
  console.log(fails?'FAIL search-qb-chrome':'PASS search-qb-chrome');process.exit(fails?1:0);
})();
