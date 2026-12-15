/* In-feed search ad (REAL capture tests/dom-regression/fixtures/search-ad-slot.html, youtube.com/results 2026-12-14, query "vay tien nhanh",
   ad title "Upgrade on your terms", advertiser AT&T). The ad slot is a card: hideInapt hides it, and with hideInapt off a keyword must judge
   its title like any other card. Before the fix the ad renderer was not a container, so a keyword matching its title left it visible. */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const ad=fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/search-ad-slot.html'),'utf8');
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
async function run(cfg){
  const html='<!doctype html><html><head></head><body><ytd-search><ytd-item-section-renderer><div id="contents">'+ad+'</div></ytd-item-section-renderer></ytd-search></body></html>';
  const dom=new JSDOM(html.replace('</head>','<style>'+css+'</style></head>'),{url:'https://www.youtube.com/results?search_query=vay+tien+nhanh',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,doc=w.document;
  w.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({keywords:[],showKeywords:[],showOnChannels:false},cfg))));
  await new Promise(r=>setTimeout(r,900));
  const slot=doc.querySelector('ytd-ad-slot-renderer');
  const hidden=!slot.isConnected||slot.classList.contains('ytf-keyword-hidden')||w.getComputedStyle(slot).display==='none';
  dom.window.close();return hidden;
}
(async()=>{
  t('injection.js names the ad slot as a container', src.indexOf("'ytd-ad-slot-renderer'")>0 && src.indexOf('.ytwFeedAdMetadataViewModelHostTextsStyleCompactHeadline')>0);
  t('hideInapt on: the in-feed ad is hidden', await run({hideInapt:true}));
  t('hideInapt off + keyword "upgrade" (the ad title): the ad is hidden', await run({hideInapt:false,keywords:['upgrade']}));
  t('hideInapt off + keyword "cooking" (no match): the ad stays', !(await run({hideInapt:false,keywords:['cooking']})));
  console.log(bad?'FAIL search-ad-keyword '+bad:'PASS search-ad-keyword');process.exit(bad?1:0);
})();
