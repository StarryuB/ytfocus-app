// The "Video unavailable" overlay must follow the page it was raised for, not stay until a path change.
// checkWatchPage() runs on every sweep and shows the overlay as soon as the title or channel matches, but the only clear was
// clearBlocked() from noteNav() (a path change). A later state of the same watch page that no longer matched - the title
// changing, or the real channel arriving after the stale one the app judged the next video on - stayed covered by
// html.ytf-blocked, which hides every page element, so the video was unreachable until a reload or Back.
// watch-dom-test.js covers nav cases only. Run: node tools/watch-overlay-follows-page-test.js
const fs=require('fs'),path=require('path');
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const src=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors;
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
const OWNER='<a class="slim-video-owner-icon" aria-label="%s"></a>';

async function run(cfg,title,steps,opts){
  const o=opts||{};
  const chan=o.noChannel?'':OWNER.replace('%s',o.channel||'Lee, 418K subscribers. Go to channel.');
  const dom=new JSDOM('<!doctype html><html><head><title>'+title+'</title></head><body><div id="x">watch page</div>'+chan+'</body></html>',
    {url:'https://m.youtube.com/watch?v=abc',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await sleep(800);
  const out={raised:!!d.getElementById('ytf-unavailable'),raisedClass:d.documentElement.classList.contains('ytf-blocked')};
  if(steps){ await steps(w,d); d.body.appendChild(d.createElement('div')); await sleep(900); }   /* the mutation that starts a sweep */
  out.after=!!d.getElementById('ytf-unavailable');
  out.afterClass=d.documentElement.classList.contains('ytf-blocked');
  out.title=d.title;
  dom.window.close();
  return out;
}
(async()=>{
  /* the overlay stays while the page still does not match: no flicker when the title is the placeholder the overlay set */
  const stay=await run({showKeywords:['kotlin']},'Cooking pasta - YouTube',async()=>{});
  check('raised for a Show-only miss, then still up after a sweep (no flicker)',stay.raised&&stay.raisedClass&&stay.after);

  /* the real channel arrives on the same page: it now matches, so the overlay must go */
  const fixed=await run({showKeywords:['kotlin']},'Cooking pasta - YouTube',async(w,d)=>{
    const a=d.querySelector('a.slim-video-owner-icon');
    a.setAttribute('aria-label','Kotlin chan, 1K subscribers. Go to channel.');
    d.title='Cooking pasta - YouTube';
  });
  check('the same page stops matching: overlay and html.ytf-blocked are gone',fixed.raised&&!fixed.after&&!fixed.afterClass);

  /* Hide keyword path, same rule: the page was raised for the stale channel and the real one no longer matches it */
  const hide=await run({keywords:['lee']},'Kotlin flows - YouTube',async(w,d)=>{
    const a=d.querySelector('a.slim-video-owner-icon');
    a.setAttribute('aria-label','Kotlin chan, 1K subscribers. Go to channel.');
  });
  check('Hide keyword: overlay raised on the stale channel, cleared when the real channel arrives',hide.raised&&!hide.after);

  /* and the overlay must not be cleared while the page still matches */
  const keep=await run({keywords:['cooking']},'Cooking pasta - YouTube',async(w,d)=>{ d.title='Cooking pasta - YouTube'; });
  check('still matching after a sweep: overlay stays',keep.raised&&keep.after&&keep.afterClass);

  /* a block raised on the title alone must come off the same page when the title stops matching: no channel involved */
  const titleOnly=await run({keywords:['skibidi']},'skibidi clip - YouTube',async(w,d)=>{
    d.title='calm clip - YouTube';
  },{noChannel:true});
  check('title-driven block: a non-matching title on the same page clears the overlay',
    titleOnly.raised&&!titleOnly.after&&!titleOnly.afterClass);

  /* the mirror: a channel that arrives late must not drop a block the title still justifies */
  const late=await run({keywords:['skibidi']},'skibidi clip - YouTube',async(w,d)=>{
    const a=d.createElement('a'); a.className='slim-video-owner-icon';
    a.setAttribute('aria-label','calm channel, 1K subscribers. Go to channel.');
    d.body.appendChild(a);
  },{noChannel:true});
  check('a channel arriving after a title-driven block does not clear it',late.raised&&late.after&&late.afterClass);

  /* and a channel that never matched must not hold the overlay up once the title that did match stops matching: the
     channel text is stable the whole time, so only the title can decide, and it says the page is fine now */
  const stable=await (async()=>{
    const chan='<a class="slim-video-owner-icon" aria-label="calm channel, 1K subscribers. Go to channel."></a>';
    const dom=new JSDOM('<!doctype html><html><head><title>warm up - YouTube</title></head><body><div id="x">watch page</div>'+chan+'</body></html>',
      {url:'https://m.youtube.com/watch?v=abc',runScripts:'outside-only',pretendToBeVisual:true});
    const w=dom.window,d=w.document;
    w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi']})));
    await sleep(800);
    const before=!!d.getElementById('ytf-unavailable');           /* neither side matches: no overlay, correct */
    d.title='skibidi clip - YouTube'; d.body.appendChild(d.createElement('div'));
    await sleep(900);
    const raised=!!d.getElementById('ytf-unavailable');           /* the title matches: overlay up, correct */
    d.title='calm clip - YouTube'; d.body.appendChild(d.createElement('div'));
    await sleep(900);
    const after=!!d.getElementById('ytf-unavailable');
    const afterClass=d.documentElement.classList.contains('ytf-blocked');
    dom.window.close();
    return {before,raised,after,afterClass};
  })();
  check('a channel that never matched does not keep the overlay up after the title stops matching',
    !stable.before&&stable.raised&&!stable.after&&!stable.afterClass);

  /* the mirror, and the case a re-raise used to break: the overlay's state is captured once, when it goes up. A sweep that
     still matches calls showUnavailable() again, and by then document.title is the overlay's own placeholder, so re-capturing
     recorded the placeholder as the page title and dropped the side that actually matched. The channel then decided alone,
     and when it stopped matching the overlay came off a page whose real title still matched. */
  const onceUp=await (async()=>{
    const chan='<a class="slim-video-owner-icon" aria-label="calm channel, 1K subscribers. Go to channel."></a>';
    const dom=new JSDOM('<!doctype html><html><head><title>calm clip - YouTube</title></head><body><div id="x">watch page</div>'+chan+'</body></html>',
      {url:'https://m.youtube.com/watch?v=abc',runScripts:'outside-only',pretendToBeVisual:true});
    const w=dom.window,d=w.document;
    w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi']})));
    await sleep(800);
    const before=!!d.getElementById('ytf-unavailable');           /* channel "calm channel", title "calm clip": down, correct */
    d.title='skibidi clip - YouTube'; d.body.appendChild(d.createElement('div'));
    await sleep(900);
    const raised=!!d.getElementById('ytf-unavailable');           /* the title matches: overlay up, correct */
    const a=d.querySelector('a.slim-video-owner-icon');
    a.setAttribute('aria-label','skibidi channel, 1K subscribers. Go to channel.');   /* the channel starts matching too */
    d.body.appendChild(d.createElement('div'));
    await sleep(900);
    const stillUp=!!d.getElementById('ytf-unavailable');          /* still up, correct */
    a.setAttribute('aria-label','calm channel, 1K subscribers. Go to channel.');      /* the channel stops matching again */
    d.body.appendChild(d.createElement('div'));
    await sleep(900);
    const after=!!d.getElementById('ytf-unavailable');            /* the title still matches: must still be up */
    const afterClass=d.documentElement.classList.contains('ytf-blocked');
    dom.window.close();
    return {before,raised,stillUp,after,afterClass};
  })();
  check('a re-raise while the overlay is up keeps the side that matched: it stays while the real title still matches',
    !onceUp.before&&onceUp.raised&&onceUp.stillUp&&onceUp.after&&onceUp.afterClass);
  console.log(fails?'FAIL watch-overlay-follows-page':'PASS watch-overlay-follows-page');process.exit(fails?1:0);
})();
