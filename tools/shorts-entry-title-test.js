/* Opening /shorts/ (YouTube then moves to /shorts/<id>): the new title can already be in document.title when the path
   changes, so curTitle() must not blank it. Blanking it left the first Short without a title, and a keyword-blocked first
   Short was then shown instead of skipped (measured on real m.youtube.com 2026-12-14: 0 Next presses, 212/238 samples
   visible). */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
function mk(){
  const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page><div id="reel">reel</div></shorts-page></body>',
    {url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;let clicks=0;
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['axe'],showKeywords:[],showOnChannels:true})));
  const b=d.createElement('button');b.setAttribute('aria-label','Next video');
  b.addEventListener('click',()=>{clicks++;});
  d.querySelector('shorts-page').appendChild(b);
  return {w,d,clicks:()=>clicks};
}
(async()=>{let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
 /* 1. first Short of /shorts/ matches a keyword: skipped even though the title arrived before the path change */
 {
   const t=mk();
   /* YouTube sets the new title first, then the SPA moves to /shorts/<id> */
   t.d.title='The Axe \u{1FA93} - YouTube';
   t.w.history.pushState({},'','/shorts/AXE0000001');
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   await sleep(250);
   chk(t.clicks()>=1,'1: blocked first Short of /shorts/ is skipped, clicks='+t.clicks());
   t.w.close();
 }
 /* 2. first Short does not match: nothing is skipped and the reel is shown */
 {
   const t=mk();
   t.d.title='Calm clip - YouTube';
   t.w.history.pushState({},'','/shorts/CALM000001');
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   await sleep(800);
   chk(t.clicks()===0,'2: allowed first Short not skipped, clicks='+t.clicks());
   chk(!t.d.documentElement.classList.contains('ytf-shorts-check'),'2: allowed first Short revealed');
   t.w.close();
 }
 /* 3. a page that only has YouTube's placeholder title stays hidden, then the 2.5 s timer gives it back */
 {
   const t=mk();
   t.w.history.pushState({},'','/shorts/NONAME0001');
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   await sleep(500);
   chk(t.d.documentElement.classList.contains('ytf-shorts-check'),'3: still hidden with the placeholder title');
   chk(t.clicks()===0,'3: placeholder title never skips');
   await sleep(2200);
   chk(!t.d.documentElement.classList.contains('ytf-shorts-check'),'3: page returned after the safety timer');
   t.w.close();
 }
 /* 4. the previous page's title, still on screen at the new path, must not judge the new Short */
 {
   const t=mk();
   t.d.title='The Axe \u{1FA93} - YouTube';            /* the page we are on */
   t.w.history.pushState({},'','/shorts/FIRST00001');  /* it settles here */
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   await sleep(500);
   const before=t.clicks();
   t.w.history.pushState({},'','/shorts/SECOND0001');  /* move on: document.title is still the old one */
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   await sleep(150);
   chk(t.clicks()===before,'4: stale previous title does not skip the new Short');
   t.w.close();
 }
 console.log(bad?('FAILED '+bad):'shorts-entry-title: all pass');
 process.exit(bad?1:0);
})();
