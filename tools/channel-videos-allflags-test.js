/* REAL fixture tests/dom-regression/fixtures/channel-videos.html.gz: m.youtube.com/@BlenderOfficial/videos, signed out, 60 video cards,
   server-rendered snapshot. Characterization test: with every element toggle on, no video card on a channel's Videos tab may be hidden. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const raw=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos.html.gz'))).toString('utf8');
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
t('injection.js is the real 62 KB script (an empty/truncated one would pass vacuously)', src.length>40000 && src.indexOf('ytf-keyword-hidden')>=0);
t('injection.css is the real 10 KB file', css.length>5000 && css.indexOf('ytf-hide-')>=0);
const cardSel='ytm-compact-video-renderer, ytm-video-with-context-renderer, ytm-media-item, ytm-rich-item-renderer';
const flags=[...new Set([...css.matchAll(/html\.(ytf-hide-[a-z-]+)/g)].map(m=>m[1]))].filter(f=>f!=='ytf-hide-inapt-hidden');
const cfgKeys=['hideHome','hideSidebar','hideRecommended','hideChat','hidePlaylist','hideFundraiser','hideEndscreen','hideEndcards','hideShorts','hideComments','hideMixes','hideMerch','hideVideoInfo','hideHeader','hideNotifications','hideInapt','hideExplore','hideMoreFromYouTube','hideSubscriptions','hideInaptShelves','hideActionBar','hideChannelBar','hideDescription','hideCommentAvatars','disableAutoplay','disableAnnotations'];
(async()=>{
  const cfg={keywords:[],showKeywords:[],showOnChannels:false};for(const k of cfgKeys)cfg[k]=true;
  const d=new JSDOM(raw.replace(/<html[^>]*>/i,'<html class="'+flags.join(' ')+'">').replace('</head>','<style>'+css+'</style></head>'),{url:'https://m.youtube.com/@BlenderOfficial/videos',runScripts:'outside-only',virtualConsole:new VirtualConsole()});
  const w=d.window,doc=w.document;
  const cards=[...doc.querySelectorAll(cardSel)];
  t('REAL fixture has 60 video cards',cards.length===60);
  const hiddenNow=()=>cards.filter(e=>!e.isConnected||[e,...ancestors(e)].some(a=>w.getComputedStyle(a).display==='none')).length;
  function ancestors(e){const r=[];let p=e.parentElement;while(p){r.push(p);p=p.parentElement}return r}
  t('all element flags on (CSS only): 0 of 60 cards hidden',hiddenNow()===0);
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await new Promise(r=>setTimeout(r,800));
  t('all element toggles on + injection.js sweep: 0 of 60 cards hidden or removed',hiddenNow()===0);
  console.log(bad?'FAIL channel-videos-allflags '+bad:'PASS channel-videos-allflags');process.exit(bad?1:0);
})();
