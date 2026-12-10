/* Display-layer test: the line under "Results hidden" must name the filter that really hid the results.
   Real injection.js in jsdom, real DOM nodes: a keyword-blocked search query whose data was ALSO emptied by a Show-only
   topic must say "Blocked by the YTFocus filters", not the keyword text (rig 2026-12-10, keywords=piano + topic Programming).
   Usage: NODE_PATH=<jsdom> node tools/blocked-cause-page-test.js */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const card=t=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>';
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)fails++};
async function page(query, cfg, removedCause, hl){
  const url='https://m.youtube.com/results?search_query='+encodeURIComponent(query)+(hl?'&hl='+hl:'');
  const dom=new JSDOM('<!doctype html><html lang="en"><body><ytm-app><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>'+card('a')+card('b')+'</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search></ytm-app></body></html>',
    {url:url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,d=w.document;
  Object.defineProperty(w,'innerHeight',{value:500});
  w.ytInitialData = removedCause ? {ytfRemovedCause:removedCause} : {};
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await sleep(600);
  const why=d.getElementById('ytf-blocked-why');
  const text=why?why.textContent:'';
  w.close();
  return text;
}
(async()=>{
  const kwCfg={keywords:['piano'],hideChannels:[],showKeywords:['programming'],showChannels:[]};
  let t=await page('piano lesson',kwCfg,'both');
  ok(t==='Blocked by the YTFocus filters','blocked query + both-cause data -> filters (got: "'+t+'")');
  t=await page('piano lesson',kwCfg,'topic');
  ok(t==='Blocked by the YTFocus filters','blocked query + topic-cause data -> filters (got: "'+t+'")');
  t=await page('piano lesson',kwCfg,'kw');
  ok(t==='Blocked by the YTFocus keyword filter','blocked query + keyword data -> keyword text (got: "'+t+'")');
  t=await page('piano lesson',kwCfg,'');
  ok(t==='Blocked by the YTFocus keyword filter','blocked query, no data cause -> keyword text (got: "'+t+'")');
  t=await page('piano lesson',kwCfg,'both','vi');
  ok(t==='Bị chặn bởi bộ lọc YTFocus','VI both -> "Bị chặn bởi bộ lọc YTFocus" (got: "'+t+'")');
  console.log(fails?'FAIL blocked-cause-page ('+fails+')':'PASS blocked-cause-page (5 cases)');
  process.exit(fails?1:0);
})();
