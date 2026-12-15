/* A channel page's name arrives after the first cards are judged (real /@BlenderOfficial/playlists 2026-12-14: 6 of 30 playlist cards stayed
   visible with the channel keyword because the page channel was still empty when they were judged). The name must resolve late and the cards
   must be judged again - with a bounded number of re-sweeps. Guards: the raw page title "YouTube" is never a channel name, and a channel page
   that never names itself must not keep re-sweeping. */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
const card=(title)=>'<yt-lockup-view-model class="ytLockupViewModelWrapper"><div class="ytLockupViewModelHost"><yt-lockup-metadata-view-model class="ytLockupMetadataViewModelHost"><h3 class="ytLockupMetadataViewModelHeadingReset"><a class="ytLockupMetadataViewModelTitle" href="/playlist?list=PLx">'+title+'</a></h3><div class="ytLockupMetadataViewModelMetadata"><div class="ytContentMetadataViewModelMetadataRow"><span class="ytContentMetadataViewModelMetadataText">10 videos</span></div></div></yt-lockup-metadata-view-model></div></yt-lockup-view-model>';
async function run(lateHeader){
  const html='<!doctype html><html lang="en"><head><title>YouTube</title></head><body><ytd-browse>'+card('Development Updates')+card('Scripting for Artists')+'</ytd-browse></body></html>';
  const dom=new JSDOM(html,{url:'https://www.youtube.com/@BlenderOfficial/playlists',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=dom.window,doc=w.document;
  doc.head.insertAdjacentHTML('beforeend','<style>'+css+'</style>');
  w.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify({keywords:['blender'],showKeywords:[],showOnChannels:false})));
  if(lateHeader){
    await new Promise(r=>setTimeout(r,500));
    doc.title='Blender - YouTube';
    doc.head.insertAdjacentHTML('beforeend','<meta property="og:title" content="Blender">');
  }
  await new Promise(r=>setTimeout(r,2400));
  const cards=[...doc.querySelectorAll('yt-lockup-view-model')];
  const hidden=cards.filter(e=>e.classList.contains('ytf-keyword-hidden')||e.closest('.ytf-keyword-hidden')||w.getComputedStyle(e).display==='none').length;
  dom.window.close();return {total:cards.length,hidden};
}
(async()=>{
  const late=await run(true);
  t('page channel appears at 500 ms: both playlist cards hidden (was 0)', late.total===2 && late.hidden===2);
  const none=await run(false);
  t('channel page that never names itself: cards stay, no endless re-sweep', none.hidden===0);
  t('re-sweeps are bounded (6 attempts, channel pages only)', /pageChanTry < 6/.test(src) && src.indexOf("if (onChannelPage() && !channel)")>0);
  console.log(bad?'FAIL channel-header-late '+bad:'PASS channel-header-late');process.exit(bad?1:0);
})();
