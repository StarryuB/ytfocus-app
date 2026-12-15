/* Real page 2026-12-14: on a page whose player has no data, pressing the reel's Next does nothing and the blocked Short
   stayed on screen (237/237 samples). The wait now escalates once per visit: a swipe, then one more Next press, then the
   existing give-up. Measured after the fix: swipe at 3.0 s did not move the reel, the second Next press at 3.85 s did
   (path changed 31 ms later), blocked Short 0/44 samples visible. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
function mk(advanceOn){
  const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page><h1 class="ytShortsVideoTitleViewModelShortsVideoTitle">the axe</h1></shorts-page></body>',
    {url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  const log={clicks:0,touches:0};
  /* jsdom has no elementFromPoint; the real page does (the swipe targets it) */
  d.elementFromPoint=()=>d.body;
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['axe'],showKeywords:[],showOnChannels:true})));
  ['touchstart','touchmove','touchend'].forEach(ty=>d.addEventListener(ty,()=>{log.touches++;},true));
  const b=d.createElement('button');b.setAttribute('aria-label','Next video');
  b.addEventListener('click',()=>{log.clicks++;
    if(advanceOn&&log.clicks===advanceOn){ w.history.pushState({},'','/shorts/NEXT000001'); d.dispatchEvent(new w.Event('yt-navigate-finish')); }});
  d.querySelector('shorts-page').appendChild(b);
  return {w,d,log};
}
(async()=>{let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
 /* A. the first Next press does nothing, the second one moves the reel: the escalation is what saves it */
 {
   const t=mk(2);
   t.w.history.pushState({},'','/shorts/BLOCKED001');
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   await sleep(1400);
   chk(t.log.touches>0,'A: the swipe fallback ran, touches='+t.log.touches);
   await sleep(1300);
   chk(t.log.clicks>=2,'A: the escalation pressed Next again, clicks='+t.log.clicks);
   chk(t.w.location.pathname==='/shorts/NEXT000001','A: the reel moved on the second press, path='+t.w.location.pathname);
   t.w.close();
 }
 /* B. nothing ever moves: no hang - retrying stops, and the still-blocked Short stays hidden (it is never un-hidden while
       its title still matches a keyword) */
 {
   const t=mk(0);
   t.w.history.pushState({},'','/shorts/BLOCKED002');
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   await sleep(2200);
   chk(t.log.clicks<=2,'B: at most two Next presses, clicks='+t.log.clicks);
   await sleep(1400);
   chk(t.d.documentElement.classList.contains('ytf-skipping'),
     'B: still-blocked Short stays hidden, cls='+t.d.documentElement.className);
   t.w.close();
 }
 console.log(bad?('FAILED '+bad):'shorts-escalate: all pass');
 process.exit(bad?1:0);
})();
