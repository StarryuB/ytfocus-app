/* Blocked Short with a reel "next" button is skipped (button pressed, player hidden), not replaced by the unavailable page. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const ov=fs.readFileSync(path.join(__dirname,'fixtures','shorts-overlay.html'),'utf8');
(async()=>{let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
 for(const withBtn of [true,false]){
  const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page>'+ov+(withBtn?'<button aria-label="Next video" id="nx"></button>':'')+'</shorts-page></body>',{url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
  let clicks=0; const nx=dom.window.document.getElementById('nx'); if(nx) nx.addEventListener('click',()=>{clicks++;dom.window.history.pushState({}, '', '/shorts/NEXTSHORT01');});
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,keywords:['frenchie'],showKeywords:[],showOnChannels:true})));
  await new Promise(r=>setTimeout(r,withBtn?700:1900));
  const d=dom.window.document, unavailable=/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(d.title);
  if(withBtn){ chk(clicks>=1,'next pressed, got '+clicks);   /* the harness keeps the reel's markup after the click, so a repeat press is harness noise */ chk(!unavailable,'no unavailable page when next exists'); chk(d.documentElement.classList.contains('ytf-skipping')||dom.window.location.pathname!=='/shorts/y_MTloyXmKc','player hidden or navigated'); }
  else chk(!unavailable&&d.documentElement.classList.contains('ytf-skipping'),'no next button: no unavailable page, and the still-blocked Short stays hidden');
 }

 /* A. The Next-button wait window must not survive the visit. skipState.waitPath/waitT were only reset inside
    checkShortsPage's in-page branch, which never runs off a Shorts page, so a second visit to the same Short compared
    Date.now() with the first visit's waitT and showed the unavailable page about 250 ms in, before the reel's Next button
    had its ~1 s to appear. */
 const A=await (async()=>{
   const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page>'+ov+'</shorts-page></body>',
     {url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
   const w=dom.window,d=w.document;let clicks=0;
   w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,keywords:['frenchie'],showKeywords:[],showOnChannels:true})));
   await new Promise(r=>setTimeout(r,1900));
   /* no Next button: the skip gives up, with no unavailable page on the Shorts path, and the still-blocked Short stays hidden */
   const first=d.documentElement.classList.contains('ytf-skipping');
   /* leave the feed, then come back to the same Short: YouTube re-renders the page and the reel's Next button shows up ~1 s in */
   w.history.pushState({},'','/'); w.dispatchEvent(new w.Event('yt-navigate-finish'));
   await new Promise(r=>setTimeout(r,200));
   const ov2=d.getElementById('ytf-unavailable'); if(ov2&&ov2.parentNode) ov2.parentNode.removeChild(ov2);
   d.documentElement.classList.remove('ytf-blocked'); d.title='YouTube';
   w.history.pushState({},'','/shorts/y_MTloyXmKc'); w.dispatchEvent(new w.Event('yt-navigate-finish'));
   await new Promise(r=>setTimeout(r,250));
   /* back on the same Short: the wait window restarted, so we are still waiting for the button (hidden by us), not given up */
   const early=d.documentElement.classList.contains('ytf-skipping');
   const b2=d.createElement('button'); b2.setAttribute('aria-label','Next video');
   b2.addEventListener('click',()=>{clicks++;                     /* the next Short arrives: allowed title + navigation-finish */
     w.history.pushState({},'','/shorts/NEXT01');
     const tEl=d.querySelector('yt-shorts-video-title-view-model h1'); if(tEl){tEl.textContent='calm clip';tEl.setAttribute('aria-label','calm clip');}
     d.title='calm clip'; w.dispatchEvent(new w.Event('yt-navigate-finish'));});
   d.querySelector('shorts-page').appendChild(b2);
   await new Promise(r=>setTimeout(r,900));
   const lateOverlay=/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(d.title);
   w.close();
   return {first:first,early:early,clicks:clicks,lateOverlay:lateOverlay};
 })();
 chk(A.first,'first visit, no Next button: the still-blocked Short stays hidden, no unavailable page');
 chk(A.early,'second visit to the same Short: still waiting for the button 250 ms in, not given up');
 /* the fixture keeps the blocked title after the click (jsdom does not re-render the reel), so a second press on the next
    visit is harness noise; what matters is that the button is what gets used, not the unavailable page */
 chk(A.clicks>=1,'second visit: the Next button is used once it appears, got '+A.clicks);
 chk(!A.lateOverlay,'second visit: no unavailable page once the button is there');

 /* B. After pressing Next, a slow next Short (~1.5 s) must arrive before anything is shown, and the user is never thrown
    out of the feed. The old deadline treated 1 s of no movement as "last Short" and called history.back() (or showed the
    page when there was no history to go back to), so a next Short arriving at 1.5 s left a visible flash or dropped the
    user out of the feed. */
 const B=await (async()=>{
   const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page>'+ov+'<button aria-label="Next video" id="nx"></button></shorts-page></body>',
     {url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
   const w=dom.window,d=w.document;let clicks=0,sawOverlay=false;
   d.getElementById('nx').addEventListener('click',()=>{clicks++;
     /* a real slow load says so: navigation started, page data keeps arriving, then the next Short lands at 1.5 s */
     w.dispatchEvent(new w.Event('yt-navigation-start'));
     const iv=setInterval(()=>{ w.dispatchEvent(new w.Event('yt-page-data-updated')); },400);
     setTimeout(()=>{clearInterval(iv);
       w.history.pushState({},'','/shorts/NEXT02');
       const t=d.querySelector('yt-shorts-video-title-view-model h1'); if(t){t.textContent='calm clip';t.setAttribute('aria-label','calm clip');}
       d.title='calm clip'; w.dispatchEvent(new w.Event('yt-navigate-finish'));},1500);});
   w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,keywords:['frenchie'],showKeywords:[],showOnChannels:true})));
   for(let i=0;i<48;i++){ await new Promise(r=>setTimeout(r,50)); if(/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(d.title)){sawOverlay=true;break;} }
   const path=w.location.pathname;
   w.close();
   return {clicks:clicks,sawOverlay:sawOverlay,path:path};
 })();
 chk(B.clicks>=1,'slow next: the reel Next button was pressed, got '+B.clicks);
 chk(!B.sawOverlay,'slow next arriving 1.5 s after the click: no unavailable page in between');
 chk(B.path==='/shorts/NEXT02','slow next: still in the feed, on the next Short (path '+B.path+')');
 console.log(bad?'FAIL shorts-skip '+bad:'PASS shorts-skip');process.exit(bad?1:0);})();
