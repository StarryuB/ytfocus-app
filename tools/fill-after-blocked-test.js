// A blocked video must not latch the feed spacer off for the rest of the tab.
// showUnavailable() sets blockedShown; ensureFill() and checkEmptyNotice() stay off while it is set; clearBlocked() runs on a
// path change but used to leave the latch on, so after one blocked video the feed kept hiding cards with no spacer: an
// all-filtered feed stayed too short for YouTube to load more and "Hidden by YTFocus filter" could not come back.
// fill-test.js only ever measures a freshly loaded page. Run: node tools/fill-after-blocked-test.js
const fs=require('fs'),path=require('path');
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const src=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};

async function run(){
  const dom=new JSDOM('<body><div id="l"></div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  w.innerHeight=511;
  /* layout stand-in, same idea as fill-test.js: 28 px per visible card plus the spacer */
  Object.defineProperty(w.HTMLElement.prototype,'scrollHeight',{configurable:true,get(){
    if(this!==d.documentElement&&this!==d.body)return 0;
    let h=0;d.querySelectorAll('ytm-rich-item-renderer').forEach(c=>{if(!c.classList.contains('ytf-keyword-hidden'))h+=28});
    const f=d.getElementById('ytf-fill');if(f)h+=parseFloat(f.style.height)||0;return h;}});
  const l=d.getElementById('l');
  for(let i=0;i<23;i++){const c=d.createElement('ytm-rich-item-renderer');c.innerHTML='<h3>lofi beats '+i+'</h3>'   /* every card matches: the feed is all-filtered */;l.appendChild(c);}
  /* the feed holds a continuation sentinel while more results exist: without it the loop stops on purpose and the
     spacer is never armed (see injection.js "no continuation at all"). */
  const sen=d.createElement('ytm-continuation-item-renderer');sen.id='sen';l.appendChild(sen);
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['lofi']})));
  await sleep(3200);
  const fillOn=()=>!!d.getElementById('ytf-fill');
  const out={feedFill:fillOn()};
  /* open a blocked video in the same tab (the same thing the user does from the feed) */
  w.history.pushState({}, '', '/watch?v=abc'); d.title='lofi beats live - YouTube';
  l.appendChild(d.createElement('div'));   /* a mutation, the way YouTube streams the watch page in */
  await sleep(900);
  out.overlay=!!d.getElementById('ytf-unavailable');
  out.fillWhileBlocked=fillOn();
  /* back to the feed, same tab */
  w.history.pushState({}, '', '/'); d.title='YouTube';
  l.appendChild(d.createElement('div'));
  await sleep(3600);   /* the spacer needs the same settle time fill-test.js gives a fresh load */
  out.overlayAfter=!!d.getElementById('ytf-unavailable');
  out.blockedClassAfter=d.documentElement.classList.contains('ytf-blocked');
  out.feedFillAfter=fillOn();
  dom.window.close();
  return out;
}
(async()=>{
  const r=await run();
  console.log(JSON.stringify(r));
  check('a short all-filtered feed gets the spacer',r.feedFill);
  check('a blocked video in the tab raises the overlay and drops the spacer',r.overlay&&!r.fillWhileBlocked);
  check('the overlay is gone after going back to the feed',!r.overlayAfter&&!r.blockedClassAfter);
  check('the spacer is back on the feed after a blocked video',r.feedFillAfter);
  console.log(fails?'FAIL fill-after-blocked':'PASS fill-after-blocked');process.exit(fails?1:0);
})();
