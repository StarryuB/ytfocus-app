/* Unhook's rule, applied to search: hide with a class and let the stylesheet do the hiding. Four things are pinned here.
   1. No notice, no replacement, nothing inserted: a blocked query hides the results container and puts nothing in the page.
   2. The hiding is CSS: filters.json carries `.ytf-keyword-hidden { display: none !important; }`.
   3. JS only reads and adds the class: checkSearchPage's own source contains no DOM building and no text.
   4. A DOM the selectors do not match hides nothing: on m.youtube.com with no results container the page is left alone, even
      when the data layer reports that it removed results (that path used to put the "Results hidden" page up).
   Run: NODE_PATH=<jsdom> node tools/search-hide-css-only-test.js   (INJ=<injection.js>) */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const filters=fs.readFileSync(path.join(root,'filters','filters.json'),'utf8');
const sel=JSON.stringify(JSON.parse(filters).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)fails++};
const CFG=JSON.stringify({keywords:['zzqx'],hideChannels:[],showKeywords:[],showChannels:[]});
const card=t=>'<ytm-video-with-context-renderer><h3>'+t+'</h3></ytm-video-with-context-renderer>';

(async()=>{
  /* 1 + 2 + 3: blocked query, results container present */
  const dom=new JSDOM('<!doctype html><html lang="en"><body><ytm-app><ytm-search><ytm-section-list-renderer id="r">'
    +card('meo 1')+card('meo 2')+'</ytm-section-list-renderer></ytm-search></ytm-app></body></html>',
    {url:'https://m.youtube.com/results?search_query='+encodeURIComponent('zzqx piano'),runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,d=w.document;
  const list=d.getElementById('r'), kidsBefore=list.childElementCount, parentKidsBefore=list.parentNode.childElementCount;
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',CFG));
  await sleep(1200);
  ok(list.classList.contains('ytf-keyword-hidden'),'blocked query: the results container carries the hiding class');
  ok(!d.getElementById('ytf-blocked-notice'),'no "Results hidden" notice exists anywhere');
  ok(list.parentNode.childElementCount===parentKidsBefore&&list.childElementCount===kidsBefore,'nothing was inserted next to or inside the results container');
  ok(!/ytf-blocked-notice|Results hidden|K\u1ebft qu\u1ea3 \u0111\u00e3 b\u1ecb \u1ea9n/.test(src),'the page script carries no results-notice code or text at all');
  ok(/\.ytf-keyword-hidden\s*\{\s*display:\s*none\s*!important;\s*\}/.test(filters),'filters.json hides .ytf-keyword-hidden with display:none (the CSS does the hiding)');
  const body=(src.match(/function checkSearchPage\(\)\s*\{[\s\S]*?\n  \}/)||[''])[0];
  ok(body.length>0,'checkSearchPage found in the page script');
  ok(/classList\.add\('ytf-keyword-hidden'\)/.test(body),'checkSearchPage adds the hiding class');
  ok(!/createElement|insertBefore|appendChild|innerHTML|textContent/.test(body),'checkSearchPage builds no DOM and writes no text');
  w.close();

  /* 4: the selectors do not match this DOM (no results container) and the data layer says it removed results */
  const dom2=new JSDOM('<!doctype html><html lang="en"><body><ytm-app><ytm-search><div id="other">'
    +card('meo 1')+'</div></ytm-search></ytm-app></body></html>',
    {url:'https://m.youtube.com/results?search_query=cooking+pasta',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w2=dom2.window,d2=w2.document;
  const kids2=d2.body.childElementCount;
  w2.ytInitialData={ytfRemoved:5,ytfRemovedCause:'kw'};
  w2.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',CFG));
  await sleep(4000);
  ok(!d2.querySelector('[data-ytf-qb="1"]'),'missing container: nothing is marked as query-hidden');
  ok(!d2.getElementById('ytf-blocked-notice'),'missing container: no notice is inserted');
  ok(d2.body.childElementCount===kids2,'missing container: the page keeps exactly its own elements');
  ok(!d2.querySelector('ytm-search').classList.contains('ytf-keyword-hidden'),'missing container: the search page itself is not hidden');
  w2.close();
  console.log(fails?'FAIL search-hide-css-only: '+fails:'PASS search-hide-css-only');process.exit(fails?1:0);
})();
