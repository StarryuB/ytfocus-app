/* An embedded player (youtube.com/embed/ID) is a youtube.com document like any other, so the proxy injects the same script into it and a
   blocked video must not play inside a page on another site either. Before v2 the watch-page check only knew /watch, /live and /v, so an
   embed of a blocked video played normally.
   REAL fixture tests/dom-regression/fixtures/embed-m.html.gz: m.youtube.com/embed/aqz-KE-bpKQ, captured 2026-12-15 with headless Chrome
   159 (Android UA, signed out, fresh profile); document.title is the video title with a " - YouTube" tail.
   Also: an embed whose title matches nothing is left alone, and Show-only topics do not block an embed (an embed is one deliberate video,
   and the embed page carries no channel field the JSON layer agrees on). */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const raw=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/embed-m.html.gz'))).toString('utf8');
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
t('injection.js is the real script',src.length>40000&&src.indexOf('ytf-keyword-hidden')>=0);
t('REAL embed fixture carries the video title',/<title>Big Buck Bunny/.test(raw));
const run=async(cfg)=>{
  const d=new JSDOM(raw.replace('</head>','<style>'+css+'</style></head>'),{url:'https://m.youtube.com/embed/aqz-KE-bpKQ',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=d.window;
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await new Promise(r=>setTimeout(r,500));
  const doc=w.document;
  const player=doc.querySelector('#player, #movie_player, ytm-player, .html5-video-player')||doc.body.firstElementChild;
  return {doc,w,blocked:!!doc.getElementById('ytf-unavailable'),
    playerHidden:player?w.getComputedStyle(player).display==='none':false,
    html:doc.documentElement.className};
};
(async()=>{
  const hit=await run({keywords:['big buck bunny'],showKeywords:[],showOnChannels:false});
  t('blocked embed: the unavailable page is shown',hit.blocked);
  t('blocked embed: the player element is hidden by the overlay rule',hit.playerHidden);
  t('blocked embed: the page is marked ytf-blocked',/ytf-blocked/.test(hit.html));
  const miss=await run({keywords:['nothing-matches-this-at-all'],showKeywords:[],showOnChannels:false});
  t('embed with a clean title: no overlay',!miss.blocked);
  const showOnly=await run({keywords:[],showKeywords:['programming'],showOnChannels:false});
  t('Show-only topics never block an embed',!showOnly.blocked);
  console.log(bad?'FAIL filters-v2-embed '+bad:'PASS filters-v2-embed');
  process.exit(bad?1:0);
})();
