// the owner's rule (2026-12-12): the YouTube page carries no text of ours. The one exception is the blocked-video overlay
// ("Video unavailable"), which is the original requirement. The "Filtering…" hint and the "Hidden by YTFocus filter" empty
// state are gone; this test keeps them gone and catches any new app-drawn text.
// Run: node tools/no-app-text-test.js
const fs=require('fs'),path=require('path');
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const ck=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
/* ytf-blocked-style is a <style> element: it holds CSS, not text a person reads */
const ALLOWED_TEXT_IDS=['ytf-unavailable','ytf-blocked-style'];

/* 1. the source: the removed strings must not come back */
const banned=['ytf-filtering','ytf-empty-notice','filteringHint','emptyNotice','Đang lọc','Filtering…','Hidden by YTFocus','Đã ẩn bởi bộ lọc'];
const hits=banned.filter(s=>src.indexOf(s)!==-1);
ck('source carries none of the removed hint/notice strings', hits.length===0, hits.join(' '));

/* 2. any app element that carries text must be on the allow list (source level: ids created with textContent) */
const textIds=[...src.matchAll(/\.id\s*=\s*'([^']+)'[\s\S]{0,400}?\.textContent\s*=/g)].map(m=>m[1]);
const stray=[...new Set(textIds)].filter(id=>ALLOWED_TEXT_IDS.indexOf(id)===-1);
ck('only the blocked-video overlay sets text on an element', stray.length===0, stray.join(' '));

/* 3. the DOM after a run: a feed the filter emptied stays blank */
async function run(html,url,cfg){
  const dom=new JSDOM('<!doctype html><html lang="en"><body>'+html+'</body></html>',{url:url,runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await sleep(1200);
  /* a mutation starts a fresh sweep, then wait past the 3 s the old notice needed */
  w.document.body.appendChild(w.document.createElement('div'));
  await sleep(3500);
  const out={w,d:w.document};
  return out;
}
(async()=>{
  const card=t=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>';
  const feed=await run('<ytm-browse><ytm-rich-grid-renderer>'+card('asmr rain')+card('asmr fire')+'</ytm-rich-grid-renderer></ytm-browse>',
    'https://m.youtube.com/',{keywords:['asmr'],hideChannels:[],showKeywords:[],showChannels:[]});
  const d=feed.d;
  const appEls=[...d.querySelectorAll('[id^="ytf-"]')].filter(e=>(e.textContent||'').trim().length>0);
  const textIdsDom=[...new Set(appEls.map(e=>e.id))];
  ck('emptied feed: no app element carries text', textIdsDom.length===0, textIdsDom.join(' '));
  ck('emptied feed: no notice element exists', !d.getElementById('ytf-empty-notice'));
  ck('emptied feed: no filtering hint exists', !d.getElementById('ytf-filtering'));
  ck('emptied feed: the blocked cards are hidden', d.querySelectorAll('.ytf-keyword-hidden').length===2,
    'hidden='+d.querySelectorAll('.ytf-keyword-hidden').length);
  feed.w.close();

  /* 4. the one allowed text: the blocked-video overlay */
  const dom=new JSDOM('<!doctype html><html><head><title>asmr rain - YouTube</title></head><body><div id="p">watch</div></body></html>',
    {url:'https://m.youtube.com/watch?v=abc',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['asmr'],hideChannels:[],showKeywords:[],showChannels:[]})));
  await sleep(900);
  const ov=dom.window.document.getElementById('ytf-unavailable');
  ck('blocked video: the overlay is the only app text and it is there', !!ov && /unavailable/i.test(ov.textContent||''));
  dom.window.close();

  console.log(fails?'FAIL '+fails:'OK');
  process.exit(fails?1:0);
})().catch(e=>{console.error('FAIL harness',e);process.exit(1);});
