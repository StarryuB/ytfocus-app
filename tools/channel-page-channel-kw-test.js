/* A channel keyword must hide the channel's own videos on its channel pages. REAL captures 2026-12-14, signed out:
   channel-videos.html.gz (@BlenderOfficial/videos, 30 cards), channel-shorts.html.gz (36 Shorts), channel.html.gz (channel home, 24 cards).
   Before the fix: keyword "blender" hid 7 of 30, 28 of 36 and 17 of 24 - a channel page's cards carry no byline (the subhead is views + age),
   so the channel was unknown to the filter. Fix: the card's aria-label ("<title> by <channel> <views>") and the page header name the channel.
   Guards: a stats row is never read as a channel, and the page fallback never fires outside a channel page. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
const F=path.join(root,'tests/dom-regression/fixtures');
function page(file){return zlib.gunzipSync(fs.readFileSync(path.join(F,file))).toString('utf8')}
async function hidden(file,url,itemSel,keywords){
  const dom=new JSDOM(page(file).replace('</head>','<style>'+css+'</style></head>'),{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,doc=w.document;
  const items=[...doc.querySelectorAll(itemSel)].filter(e=>!e.parentElement.closest(itemSel));
  w.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify({keywords,showKeywords:[],showOnChannels:false})));
  await new Promise(r=>setTimeout(r,1800));
  let hid=0;
  for(const it of items){let h=it.classList.contains('ytf-keyword-hidden');if(!h)for(let p=it.parentElement;p;p=p.parentElement)if(p.classList&&p.classList.contains('ytf-keyword-hidden')){h=true;break;}if(h)hid++;}
  dom.window.close();return{total:items.length,hid};
}
(async()=>{
  t('injection.js is the real script and carries the channel-page fallback', src.length>60000 && src.indexOf('pageChannel')>0 && src.indexOf('STATS_CH')>0);
  const V='ytm-rich-item-renderer', S='ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2', H='ytm-compact-video-renderer';
  const videos=await hidden('channel-videos.html.gz','https://m.youtube.com/@BlenderOfficial/videos',V,['blender']);
  t('@BlenderOfficial/videos: 30 of 30 hidden by the channel keyword (was 7)', videos.total===30 && videos.hid===30);
  const shorts=await hidden('channel-shorts.html.gz','https://m.youtube.com/@BlenderOfficial/shorts',S,['blender']);
  t('@BlenderOfficial/shorts: 36 of 36 hidden (was 28)', shorts.total===36 && shorts.hid===36);
  const home=await hidden('channel.html.gz','https://m.youtube.com/@BlenderOfficial',H,['blender']);
  t('channel home: 24 of 24 hidden (was 17)', home.total===24 && home.hid===24);
  const clean=await hidden('channel-videos.html.gz','https://m.youtube.com/@BlenderOfficial/videos',V,['cooking']);
  t('a keyword that matches nothing hides nothing on a channel page', clean.total===30 && clean.hid===0);
  const titleOnly=await hidden('channel-videos.html.gz','https://m.youtube.com/@BlenderOfficial/videos',V,['3d']);
  t('a title-only keyword still hides exactly its 2 title matches', titleOnly.hid===2);
  const search=await hidden('m-search.html.gz','https://m.youtube.com/results?search_query=lofi','ytm-video-with-context-renderer, ytm-shorts-lockup-view-model, ytm-compact-radio-renderer, ytm-compact-channel-renderer',['blender']);
  t('the page fallback never fires outside a channel page (search, 0 hidden)', search.hid===0);
  console.log(bad?'FAIL channel-page-channel-kw '+bad:'PASS channel-page-channel-kw');process.exit(bad?1:0);
})();
