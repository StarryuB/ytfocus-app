/* Static test: in-page (SPA) search from a keyword-blocked query to a clean one, the search results container is REUSED by YouTube.
   Blocked query hides the container (class ytf-keyword-hidden) and shows #ytf-blocked-notice; after the in-page search to a clean query the container must be shown again, the notice gone, no hint.
   A blocked -> blocked query keeps it hidden. Synthetic DOM (NOT a real capture; whether YT mobile reuses the container on search->search is unconfirmed). Real injection.js, jsdom, real timers (~2 s).
   Usage: NODE_PATH=<jsdom> node tools/search-blocked-to-clean-test.js   (INJ=<injection.js>) */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const card=t=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>';
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)fails++};
(async()=>{
  const dom=new JSDOM('<!doctype html><html lang="en"><body><ytm-app><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>'+card('meo 1')+card('meo 2')+'</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search></ytm-app></body></html>',{url:'https://m.youtube.com/results?search_query='+encodeURIComponent('zzqx piano'),runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,d=w.document;
  Object.defineProperty(w,'innerHeight',{value:500});
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx'],hideChannels:[],showKeywords:[],showChannels:[]})));
  const C=()=>d.querySelector('ytm-section-list-renderer'),nav=q=>{w.history.pushState({},'','/results?search_query='+encodeURIComponent(q));w.dispatchEvent(new w.Event('yt-navigate-finish'))};
  await sleep(500);
  ok(C().classList.contains('ytf-keyword-hidden'),'blocked query: results container hidden');
  ok(!d.getElementById('ytf-blocked-notice'),'blocked query: no notice is inserted, the class does the hiding');
  nav('zzqx guitar');await sleep(500);
  ok(C().classList.contains('ytf-keyword-hidden')&&!d.getElementById('ytf-blocked-notice'),'blocked -> blocked: still hidden, still no notice');
  nav('jazz');await sleep(800);
  ok(!C().classList.contains('ytf-keyword-hidden'),'blocked -> clean: results container shown again');
  ok(!d.getElementById('ytf-blocked-notice'),'blocked -> clean: notice gone');
  ok(!d.getElementById('ytf-filtering'),'blocked -> clean: no Filtering hint');
  ok(d.querySelectorAll('.ytf-keyword-hidden').length===0,'blocked -> clean: nothing left hidden');
  nav('zzqx again');await sleep(500);
  ok(C().classList.contains('ytf-keyword-hidden'),'clean -> blocked: hidden again');
  w.close();console.log(fails?'FAIL search-blocked-to-clean':'PASS search-blocked-to-clean');process.exit(fails?1:0);
})();
