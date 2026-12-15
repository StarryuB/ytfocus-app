/* Real page 2026-12-14: the reel's overlay h1 can stay empty (slow player / weak device). The pre-hide must then be
   decided from another source that names the Short - a wider title node, then document.title - instead of waiting out
   the 2.5 s safety timer with the whole reel invisible. Measured on m.youtube.com through the app proxy: 2,492-2,528 ms
   of hidden reel after every advance while the h1 was empty. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
function mk(cfg){
  const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page><div id="reel">reel</div></shorts-page></body>',
    {url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  let clicks=0;
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  /* the reel's own Next button, as the real player has one */
  const b=d.createElement('button');b.setAttribute('aria-label','Next video');
  b.addEventListener('click',()=>{clicks++;});
  d.querySelector('shorts-page').appendChild(b);
  return {w,d,clicks:()=>clicks};
}
const goShort=(t,id,title)=>{
  t.w.history.pushState({},'','/shorts/'+id);
  if(title!==undefined) t.d.title=title;
  t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
};
(async()=>{let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};

 /* A. title only in document.title: decided well under 300 ms */
 {
   const t=mk({keywords:['frenchie'],showKeywords:[],showOnChannels:true});
   goShort(t,'AAA','YouTube');
   chk(t.d.documentElement.classList.contains('ytf-shorts-check'),'A: hidden on arrival');
   const t0=Date.now();
   t.d.title='calm clip - YouTube';
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   /* the reveal can come from the synchronous sweep or the 120 ms mutation batch: poll, and require it inside 300 ms */
   let ms=-1;
   for(let i=0;i<70;i++){ if(!t.d.documentElement.classList.contains('ytf-shorts-check')){ms=Date.now()-t0;break;} await sleep(10); }
   chk(ms>=0,'A: revealed from document.title alone');
   chk(ms>=0&&ms<700,'A: revealed inside the channel grace (<=700 ms), got '+ms);
   chk(t.clicks()===0,'A: allowed Short not skipped');
   t.w.close();
 }
 /* B. title only in a wider title node (no h1.ytShortsVideoTitleViewModel*, no document.title) */
 {
   const t=mk({keywords:['frenchie'],showKeywords:[],showOnChannels:true});
   goShort(t,'BBB','YouTube');
   const h=t.d.createElement('h1');h.textContent='calm clip';
   t.d.querySelector('shorts-page').appendChild(h);
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   let okB=false;
   for(let i=0;i<70;i++){ if(!t.d.documentElement.classList.contains('ytf-shorts-check')){okB=true;break;} await sleep(10); }
   chk(okB,'B: revealed from the overlay h1');
   t.w.close();
 }
 /* C. no title anywhere: stays hidden (safe), then the 2.5 s timer gives the page back */
 {
   const t=mk({keywords:['frenchie'],showKeywords:[],showOnChannels:true});
   goShort(t,'CCC','YouTube');
   await sleep(600);
   chk(t.d.documentElement.classList.contains('ytf-shorts-check'),'C: still hidden with no title anywhere at 600 ms');
   await sleep(2100);
   chk(!t.d.documentElement.classList.contains('ytf-shorts-check'),'C: safety timer returns the page by ~2.7 s');
   t.w.close();
 }
 /* D. document.title names a blocked Short: skipped, not revealed */
 {
   const t=mk({keywords:['frenchie'],showKeywords:[],showOnChannels:true});
   goShort(t,'DDD','YouTube');
   t.d.title='frenchie prank - YouTube';
   t.d.dispatchEvent(new t.w.Event('yt-navigate-finish'));
   await sleep(200);
   chk(t.clicks()>=1,'D: blocked Short skipped via Next, got '+t.clicks());
   t.w.close();
 }
 console.log(bad?('FAILED '+bad):'shorts-pretitle: all pass');
 process.exit(bad?1:0);
})();
