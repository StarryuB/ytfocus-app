/* Blocked Short must never be visible: /shorts/ pages start hidden when keywords are set, are revealed once the overlay title is allowed, and the last-Short fallback works. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const ov=fs.readFileSync(path.join(__dirname,'fixtures','shorts-overlay.html'),'utf8');
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
function mk(o){
 const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page>'+(o.overlay?ov:'')+(o.btn?'<button aria-label="Next video" id="nx"></button>':'')+'</shorts-page></body>',{url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
 const w=dom.window; const log={clicks:0,back:0,bare:[],clsT:[]};
 if(o.pushFirst) w.history.pushState({}, '', '/shorts/y_MTloyXmKc');
 if(o.lateBtn) setTimeout(()=>{const b=w.document.createElement('button');b.setAttribute('aria-label','Next video');b.id='nx';w.document.querySelector('shorts-page').appendChild(b);b.addEventListener('click',()=>{log.clicks++;w.history.pushState({}, '', '/shorts/NEXTSHORT01');});},o.lateBtn);
 const nx=w.document.getElementById('nx'); if(nx) nx.addEventListener('click',()=>{log.clicks++; if(o.nav) w.history.pushState({}, '', '/shorts/NEXTSHORT01');});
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
 chk(t.log.clicks===1,'next pressed once, got '+t.log.clicks); chk(t.log.bare.length===0,'blocked Short never visible, bare transitions '+t.log.bare.length);
 /* 4b. Next button appears 600 ms after load: no unavailable page, one click */
 t=mk({kw:['frenchie'],overlay:true,lateBtn:600}); await sleep(450); chk(!t.cl.contains("ytf-blocked"),"no unavailable flash while waiting for Next"); await sleep(350);
 chk(t.log.clicks>=1,'late Next pressed, got '+t.log.clicks); chk(!t.cl.contains('ytf-blocked')&&!/unavailable/i.test(t.d.title),'never unavailable when Next shows up late');
 /* 5. last Short: next button does nothing, history exists -> history.back after ~1 s */
 t=mk({kw:['frenchie'],overlay:true,btn:true,pushFirst:true}); await sleep(1700);
 chk(t.log.clicks===1,'fallback: one click '+t.log.clicks); chk(t.log.back===1,'fallback: history.back once, got '+t.log.back);
 /* 6. last Short, no history -> unavailable page */
 t=mk({kw:['frenchie'],overlay:true,btn:true}); await sleep(1700);
 chk(/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(t.d.title),'fallback: unavailable page without history, title '+t.d.title);
 console.log(bad?'FAIL shorts-flash '+bad:'PASS shorts-flash');process.exit(bad?1:0);})();
