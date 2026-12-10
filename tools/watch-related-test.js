/* /watch with keyword blocking, indirect evidence: the 12 real related cards (videoWithContextRenderer titles/channels from
   ytInitialData of a real watch page, tools/fixtures/watch-related.json) rendered as mobile card DOM under a watch-next wrapper.
   (a) keyword hits the playing title -> unavailable page. (b) keyword matches some related titles -> exactly those cards hidden, no leaks. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const {related}=JSON.parse(fs.readFileSync(path.join(root,'tools/fixtures/watch-related.json'),'utf8'));
const esc=s=>s.replace(/&/g,'&amp;').replace(/</g,'&lt;');
const html=pt=>'<head><title>'+esc(pt)+' - YouTube</title></head><body><ytm-watch><ytm-single-column-watch-next-results-renderer><ytm-item-section-renderer>'+related.map((c,i)=>`<ytm-video-with-context-renderer class="item adaptive-feed-item" id="c${i}"><ytm-media-item><div class="media-item-details"><div class="media-item-info"><div class="media-item-metadata"><a href="/watch?v=x${i}"><h3 class="media-item-headline"><span role="text">${esc(c.title)}</span></h3><div><ytm-badge-and-byline-renderer><span class="ytmBadgeAndBylineRendererItemByline"><span>${esc(c.channel)}</span></span></ytm-badge-and-byline-renderer></div></a></div></div></div></ytm-media-item></ytm-video-with-context-renderer>`).join('')+'</ytm-item-section-renderer></ytm-single-column-watch-next-results-renderer></ytm-watch></body>';
async function run(pt,kw){
  const dom=new JSDOM(html(pt),{url:'https://m.youtube.com/watch?v=abc',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify({keywords:kw,showOnChannels:true,hideShorts:false})));
  await new Promise(r=>setTimeout(r,600));
  const d=dom.window.document;
  return {blocked:d.documentElement.classList.contains('ytf-blocked'),hid:related.map((c,i)=>d.getElementById('c'+i).classList.contains('ytf-keyword-hidden'))};
}
let bad=0;const ck=(n,ok)=>{console.log((ok?'PASS ':'FAIL ')+n);if(!ok)bad++};
(async()=>{
  const kw='kotlin',rx=new RegExp(kw,'i');
  const a=await run('Kotlin for beginners',[kw]);
  ck('playing title with keyword -> unavailable page',a.blocked);
  const b=await run('Blender tutorial',[kw]);
  const want=related.map(c=>rx.test(c.title)||rx.test(c.channel));
  const hidden=b.hid.filter(Boolean).length,total=related.length,leak=related.filter((c,i)=>want[i]&&!b.hid[i]).length,over=related.filter((c,i)=>!want[i]&&b.hid[i]).length;
  console.log('related hidden '+hidden+'/'+total+' leaks '+leak+' over-hidden '+over);
  ck('clean playing title -> not blocked',!b.blocked);
  ck('no leaks',leak===0);ck('no over-hiding',over===0);
  const c=await run('Blender tutorial',['coroutine']);
  const w2=related.map(x=>/coroutine/i.test(x.title));
  ck('keyword "coroutine" hides exactly matching related ('+w2.filter(Boolean).length+')',c.hid.every((h,i)=>h===w2[i]));
  process.exit(bad?1:0);
})();
