/* The carousel DOM: the Short is named only by document.title (no reel h1, no channel anchor), the only control is a 12x12
   a11y "Next video" button, and a Short that is still blocked must never be un-hidden because the reel would not move.
   Real page 2026-12-14 (m.youtube.com, Chromium 153/154, mobile UA): shorts-page > shorts-carousel.ytShortsCarouselHost >
   .ytShortsCarouselCarouselItems > .ytShortsCarouselCarouselItem, 9-12 items, no overlay, no h1, no /@ anchor,
   button.ytShortsCarouselShortsA11yNavButton[aria-label="Next video"] at 12x12. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const ov=fs.readFileSync(path.join(__dirname,'fixtures','shorts-overlay.html'),'utf8');
const CFG={hideShorts:false,keywords:['frenchie'],showKeywords:[],showOnChannels:true};
const BLOCKED='frenchie cooks - YouTube';
function carousel(title){
  return '<head><title>'+title+'</title></head><body><shorts-page><shorts-carousel class="ytShortsCarouselHost">'
   +'<div class="ytShortsCarouselCarouselItems"><div class="ytShortsCarouselCarouselItem" id="i1"></div>'
   +'<div class="ytShortsCarouselCarouselItem" id="i2"></div></div></shorts-carousel>'
   +'<button class="ytShortsCarouselShortsA11yNavButton" aria-label="Next video" id="nx" '
   +'style="position:absolute;left:6px;top:69px;width:12px;height:12px;opacity:0;overflow:hidden"></button></shorts-page></body>';
}
function boot(html,pre){
  const dom=new JSDOM(html,{url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
  if(pre) pre(dom.window.document);   /* listeners before eval: the first sweep runs inside eval and presses Next at once */
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(CFG)));
  return dom;
}
(async()=>{let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};

 /* 1. Carousel, blocked by the page title alone: the Short is hidden and the 12x12 a11y button is what moves the reel. */
 const one=await (async()=>{
  let clicks=0;
  const dom=boot(carousel(BLOCKED),(doc)=>{doc.getElementById('nx').addEventListener('click',()=>{clicks++;});});
  const d=dom.window.document;
  await new Promise(r=>setTimeout(r,900));
  const out={clicks:clicks,hidden:d.documentElement.classList.contains('ytf-skipping'),
   carousel:!!d.querySelector('shorts-carousel'),noH1:d.querySelector('h1')===null,noAnchor:d.querySelector('a[href^="/@"]')===null};
  dom.window.close();return out;})();
 chk(one.carousel&&one.noH1&&one.noAnchor,'fixture is the carousel DOM: shorts-carousel, no reel h1, no channel anchor');
 chk(one.hidden,'carousel: the blocked Short is hidden from document.title alone');
 chk(one.clicks>=1,'carousel: the 12x12 invisible a11y Next button is pressed, got '+one.clicks);

 /* 2. Carousel, Next pressed but the reel does not move (measured on the real page: hidden 1.44 s, Next 2.30 s, give-up
    3.28 s and the blocked Short was shown). The title still matches, so it must stay hidden the whole time. */
 const two=await (async()=>{
  let clicks=0;
  const dom=boot(carousel(BLOCKED),(doc)=>{doc.getElementById('nx').addEventListener('click',()=>{clicks++;});});   /* the page does nothing: no navigation, same title */
  const d=dom.window.document;let visible=0,overlay=false;
  for(let i=0;i<45;i++){ await new Promise(r=>setTimeout(r,100));
   if(i>=3&&!d.documentElement.classList.contains('ytf-skipping')) visible++;   /* i<3: before the pre-hide settles */
   if(d.getElementById('ytf-unavailable')) overlay=true; }
  const out={clicks:clicks,visible:visible,overlay:overlay,stillHidden:d.documentElement.classList.contains('ytf-skipping')};
  dom.window.close();return out;})();
 chk(two.clicks>=1,'carousel, dead Next: the Next button was tried, got '+two.clicks);
 chk(two.visible===0,'carousel, dead Next: the still-blocked Short is never un-hidden (0 of 42 samples from 0.4 s to 4.5 s, got '+two.visible+')');
 chk(two.stillHidden,'carousel, dead Next: hidden 4.5 s in, the page left to YouTube behind it');
 chk(!two.overlay,'carousel, dead Next: no unavailable page drawn over it');

 /* 3. Reel DOM, Next pressed but the reel does not move: same rule on the old DOM. */
 const three=await (async()=>{
  let clicks=0;
  const dom=boot('<head><title>YouTube</title></head><body><shorts-page>'+ov+'<button aria-label="Next video" id="nx"></button></shorts-page></body>',
    (doc)=>{doc.getElementById('nx').addEventListener('click',()=>{clicks++;});});
  const d=dom.window.document;let visible=0;
  for(let i=0;i<45;i++){ await new Promise(r=>setTimeout(r,100));
   if(i>=3&&!d.documentElement.classList.contains('ytf-skipping')) visible++; }
  const out={clicks:clicks,visible:visible};
  dom.window.close();return out;})();
 chk(three.clicks>=1,'reel, dead Next: the Next button was tried, got '+three.clicks);
 chk(three.visible===0,'reel, dead Next: the still-blocked Short is never un-hidden (got '+three.visible+')');

 /* 4. The rule must not leak: once the feed moves to a Short whose title is allowed, the app un-hides it. */
 const four=await (async()=>{
  const dom=boot(carousel(BLOCKED));const w=dom.window,d=w.document;
  await new Promise(r=>setTimeout(r,1500));
  const stillHidden=d.documentElement.classList.contains('ytf-skipping');
  w.history.pushState({},'','/shorts/CLEAN001'); d.title='calm clip - YouTube'; w.dispatchEvent(new w.Event('yt-navigate-finish'));
  await new Promise(r=>setTimeout(r,500));
  const shown=!d.documentElement.classList.contains('ytf-skipping');
  w.close();return {stillHidden:stillHidden,shown:shown};})();
 chk(four.stillHidden,'allowed-title check: the blocked Short was still hidden before the feed moved');
 chk(four.shown,'allowed-title check: the next Short with an allowed title is shown, the rule does not leak');

 console.log(bad?'FAIL shorts-carousel '+bad:'PASS shorts-carousel 10/10');process.exit(bad?1:0);})();
