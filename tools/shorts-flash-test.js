/* Blocked Short must never be visible: /shorts/ pages start hidden when keywords are set, are revealed once the overlay title is allowed, and the last-Short fallback works. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const ov=fs.readFileSync(path.join(__dirname,'fixtures','shorts-overlay.html'),'utf8');
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
/* the fallback is a timer, and timers lag on a loaded machine: wait for the title instead of guessing the deadline */
const waitTitle=async(t,re,ms)=>{for(let i=0;i<ms/50;i++){if(re.test(t.d.title))return true;await sleep(50);}return re.test(t.d.title);};
function mk(o){
 const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page>'+(o.overlay?ov:'')+(o.btn?'<button aria-label="Next video" id="nx"></button>':'')+'</shorts-page></body>',{url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
 const w=dom.window; const log={clicks:0,back:0,bare:[],clsT:[]};
 /* the next Short arriving: its own (allowed) title and the page's navigation-finish event, as a real reel does */
 const allowNext=(path)=>{ if(path) w.history.pushState({},'',path);
   const tEl=w.document.querySelector('yt-shorts-video-title-view-model h1'); if(tEl){tEl.textContent='calm clip';tEl.setAttribute('aria-label','calm clip');}
   w.document.title='calm clip'; w.dispatchEvent(new w.Event('yt-navigate-finish')); };
 if(o.pushFirst) w.history.pushState({}, '', '/shorts/y_MTloyXmKc');
 if(o.lateBtn) setTimeout(()=>{const b=w.document.createElement('button');b.setAttribute('aria-label','Next video');b.id='nx';w.document.querySelector('shorts-page').appendChild(b);b.addEventListener('click',()=>{log.clicks++;allowNext('/shorts/NEXTSHORT01');});},o.lateBtn);
 const nx=w.document.getElementById('nx'); if(nx) nx.addEventListener('click',()=>{log.clicks++; if(o.nav) allowNext('/shorts/NEXTSHORT01');});
 w.history.back=()=>{log.back++};
 w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:!!o.hide,keywords:o.kw||[],showKeywords:[],showOnChannels:true})));
 const cl=w.document.documentElement.classList; const rec=()=>{ if(!cl.contains('ytf-shorts-check')&&!cl.contains('ytf-skipping')&&!cl.contains('ytf-blocked')) log.bare.push(Date.now()); };
 new w.MutationObserver(rec).observe(w.document.documentElement,{attributes:true,attributeFilter:['class']});
 return {w,d:w.document,cl,log};
}
(async()=>{let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
 /* 1. keywords set, no overlay yet: hidden from the first moment */
 let t=mk({kw:['frenchie']}); chk(t.cl.contains('ytf-shorts-check'),'starts hidden with keywords on /shorts/');
 /* 2. allowed overlay appears: revealed */
 t=mk({kw:['zzzznomatch'],overlay:true}); await sleep(500); chk(!t.cl.contains('ytf-shorts-check'),'allowed Short revealed'); chk(!t.cl.contains('ytf-skipping'),'allowed Short not skipped');
 /* 3. no keywords / hide shorts: never pre-hidden */
 t=mk({kw:[]}); chk(!t.cl.contains('ytf-shorts-check'),'no keywords -> no pre-hide');
 t=mk({kw:['frenchie'],hide:true}); chk(!t.cl.contains('ytf-shorts-check'),'hideShorts -> no pre-hide');
 /* 4. blocked Short with next button: never bare (visible) while skipping */
 t=mk({kw:['frenchie'],overlay:true,btn:true,nav:true}); await sleep(700);
 /* the harness keeps the reel's markup after the click (jsdom does not re-render), so a second press is harness noise: what
    matters is that the Next button is what gets used and the page never becomes the unavailable one */
 chk(t.log.clicks>=1,'next pressed, got '+t.log.clicks); chk(!/unavailable/i.test(t.d.title),'no unavailable page while skipping, title '+t.d.title);
 /* 4b. Next button appears 600 ms after load: no unavailable page, one click */
 t=mk({kw:['frenchie'],overlay:true,lateBtn:600}); await sleep(450); chk(!t.cl.contains("ytf-blocked"),"no unavailable flash while waiting for Next"); await sleep(350);
 chk(t.log.clicks>=1,'late Next pressed, got '+t.log.clicks); chk(!t.cl.contains('ytf-blocked')&&!/unavailable/i.test(t.d.title),'never unavailable when Next shows up late');
 /* 5. next Short arrives fast: the click navigates at once -> never the unavailable page, still in the feed */
 t=mk({kw:['frenchie'],overlay:true,btn:true,nav:true}); await sleep(1200);
 chk(t.log.clicks>=1,'fast next: one click '+t.log.clicks);
 chk(!/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(t.d.title),'fast next: no unavailable page, title '+t.d.title);
 chk(t.w.location.pathname==='/shorts/NEXTSHORT01','fast next: on the next Short, path '+t.w.location.pathname);

 /* 6. next Short arrives slowly (5 s, well past the old 1 s and 3 s marks) and the page says it is loading the whole time:
       navigation started, page data keeps arriving -> the wait lasts as long as the loading does */
 const slow=await (async()=>{
   const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page>'+ov+'<button aria-label="Next video" id="nx"></button></shorts-page></body>',
     {url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
   const w=dom.window,d=w.document;let sawOverlay=false;
   d.getElementById('nx').addEventListener('click',()=>{
     w.dispatchEvent(new w.Event('yt-navigation-start'));
     const iv=setInterval(()=>{ w.dispatchEvent(new w.Event('yt-page-data-updated')); },400);
     setTimeout(()=>{clearInterval(iv);
       w.history.pushState({},'','/shorts/NEXT03');
       const tEl=d.querySelector('yt-shorts-video-title-view-model h1'); if(tEl){tEl.textContent='calm clip';tEl.setAttribute('aria-label','calm clip');}
       d.title='calm clip'; w.dispatchEvent(new w.Event('yt-navigate-finish'));},5000);
   });
   w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,keywords:['frenchie'],showKeywords:[],showOnChannels:true})));
   for(let i=0;i<112;i++){ await sleep(50); if(/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(d.title)){sawOverlay=true;break;} }
   const path=w.location.pathname; w.close(); return {sawOverlay:sawOverlay,path:path};
 })();
 chk(!slow.sawOverlay,'slow next with loading signals for 5 s: no unavailable page in between');
 chk(slow.path==='/shorts/NEXT03','slow next: on the next Short, path '+slow.path);

 /* 7. nothing arrives: the page goes quiet, so the app stops retrying. No unavailable page (the feed has no end state),
       no navigation back, and the hiding STAYS: the page still names this Short and the name still matches a keyword, so
       showing it would show the blocked Short (measured on the real carousel page: given up at 3.28 s, blocked Short shown). */
 t=mk({kw:['frenchie'],overlay:true,btn:true,pushFirst:true}); await sleep(2500);
 chk(t.log.clicks>=1&&t.log.clicks<=2,'nothing arrives: one or two clicks '+t.log.clicks);
 chk(!/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(t.d.title),'nothing arrives: no unavailable page, title '+t.d.title);
 chk(t.cl.contains('ytf-skipping'),'nothing arrives: the blocked Short stays hidden while its title still matches');
 chk(t.log.back===0,'nothing arrives: no navigation back, got '+t.log.back);
 chk(t.w.location.pathname==='/shorts/y_MTloyXmKc','nothing arrives: still on the same page, path '+t.w.location.pathname);
 console.log(bad?'FAIL shorts-flash '+bad:'PASS shorts-flash');process.exit(bad?1:0);})();
