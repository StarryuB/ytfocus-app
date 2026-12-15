/* YouTube's desktop pages enforce Trusted Types: assigning innerHTML throws ("This document requires 'TrustedHTML' assignment"). The blocked
   notice used innerHTML for its icon, and that throw aborted the whole sweep, so a search page whose query is a blocked keyword filtered
   nothing at all (real www.youtube.com/results?search_query=blender+tutorial, 2026-12-14: 24 results, 0 hidden, exception in checkSearchPage).
   The icon is now built with createElementNS. */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
(async()=>{
  t('injection.js never assigns innerHTML/outerHTML (Trusted Types)', !/\.(inner|outer)HTML\s*=/.test(src) && src.indexOf('insertAdjacentHTML')<0);
  t('the blocked icon is built with createElementNS', /createElementNS\(\s*(?:SVG)?NS\s*,\s*'svg'\s*\)/.test(src));
  const html='<!doctype html><html lang="en"><head></head><body><ytd-search><ytd-section-list-renderer><div id="contents">'+
    '<ytd-video-renderer><h3><a id="video-title">Blender tutorial for beginners</a></h3></ytd-video-renderer></div></ytd-section-list-renderer></ytd-search></body></html>';
  const dom=new JSDOM(html.replace('</head>','<style>'+css+'</style></head>'),{url:'https://www.youtube.com/results?search_query=blender+tutorial',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,doc=w.document;
  let err=null; w.addEventListener('error',e=>{err=e.message});
  w.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify({keywords:['blender'],showKeywords:[],showOnChannels:false})));
  await new Promise(r=>setTimeout(r,1200));
  /* The "Results hidden" notice is gone by design (024f95ea4 removed the page and hides with CSS only, e310747d4
     followed it through the docs and tests), so there is no #ytf-blocked-notice to assert. What this gate keeps is the
     Trusted Types part: the sweep must run on a CSP page without throwing, and the icon it does build (the video-unavailable
     overlay) must come from createElementNS. */
  const hidden=doc.querySelectorAll('.ytf-keyword-hidden').length;
  t('a blocked query still runs the sweep without throwing (hidden cards: '+hidden+')', hidden>0);
  t('no script error', !err);
  dom.window.close();
  console.log(bad?'FAIL trusted-types '+bad:'PASS trusted-types');process.exit(bad?1:0);
})();
