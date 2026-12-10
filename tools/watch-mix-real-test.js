/* Real mobile /watch DOM of a YouTube Mix (captured on a signed-in device 2026-12-06: ytm-playlist-panel-renderer with 25
   ytm-playlist-panel-video-renderer, no related cards in a mix), tools/fixtures/watch-mix-dom.html (scripts/styles/svg stripped,
   ytf-* classes removed). Runs the real injection.js and checks which panel items and the page get hidden. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const pk=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const preset=id=>{const m=pk.match(new RegExp('Preset\\("'+id+'",\\s*(?:true|false),\\s*listOf\\(([\\s\\S]*?)\\)\\)'));return [...m[1].matchAll(/"([^"]*)"/g)].map(x=>x[1])};
let raw=fs.readFileSync(path.join(root,'tools/fixtures/watch-mix-dom.html'),'utf8').replace(/ ytf-keyword-hidden/g,'');
let LABEL=null;
async function run(cfg){
  const dom=new JSDOM(raw,{url:'https://m.youtube.com/watch?v=xVf4Zk8CBj0&list=RDEMB4pXSfqexQjAYE27XBWebA&start_radio=1',runScripts:'outside-only',pretendToBeVisual:true});
  if(LABEL){const a=dom.window.document.querySelector('a.slim-video-owner-icon[aria-label]');a.setAttribute('aria-label',LABEL);}
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({showOnChannels:true,hideShorts:false},cfg))));
  await new Promise(r=>setTimeout(r,700));
  const d=dom.window.document,items=[...d.querySelectorAll('ytm-playlist-panel-video-renderer')];
  return {total:items.length,titles:items.map(e=>e.querySelector('.YtmCompactMediaItemHeadline').textContent.trim()),hid:items.map(e=>e.classList.contains('ytf-keyword-hidden')),blocked:d.documentElement.classList.contains('ytf-blocked')};
}
let bad=0;const ck=(n,ok)=>{console.log((ok?'PASS ':'FAIL ')+n);if(!ok)bad++};
(async()=>{
  const a=await run({keywords:['kudasaibeats']});
  const wantA=a.titles.map(t=>/kudasaibeats/i.test(t));
  console.log('A hide "kudasaibeats": panel hidden '+a.hid.filter(Boolean).length+'/'+a.total+', expected '+wantA.filter(Boolean).length+', page blocked '+a.blocked);
  ck('panel items: exactly the keyword matches hidden',a.hid.every((h,i)=>h===wantA[i]));
  ck('playing title not matching -> page not blocked',!a.blocked);
  const b=await run({keywords:['lo-fi']});
  console.log('B hide "lo-fi" (playing title has it): blocked '+b.blocked+', panel hidden '+b.hid.filter(Boolean).length+'/'+b.total+', expected '+b.titles.filter(t=>/lo-fi/i.test(t)).length);
  ck('playing title with keyword -> unavailable page',b.blocked);
  const c=await run({showKeywords:preset('code'),keywords:preset('games')});
  console.log('C Show Programming + hide Games: blocked '+c.blocked+', panel hidden '+c.hid.filter(Boolean).length+'/'+c.total);
  ck('Show-only Programming: the playing lofi video is not programming -> unavailable page (channel from the owner icon aria-label)',c.blocked);
  ck('Show-only Programming: page blocked (panel replaced) or all items hidden',c.blocked||c.hid.every(Boolean));
  const h=await run({hideChannels:['Lee']});
  console.log('E hide channel Lee: blocked '+h.blocked);
  ck('hide channel of the playing video -> unavailable page',h.blocked);
  const k=await run({showChannels:['Lee'],showKeywords:['zzzz']});
  console.log('F show channel Lee: blocked '+k.blocked);
  ck('show-only channel Lee keeps the playing video',!k.blocked);
  const e=await run({});
  console.log('D no filters: hidden '+e.hid.filter(Boolean).length+'/'+e.total);
  ck('no filters: nothing hidden or blocked',!e.blocked&&e.hid.every(h=>!h));
  for(const lb of ['Lee, 418 N người đăng ký. Chuyển đến kênh.','Lee, 418.000 Abonnenten. Zum Kanal.','Lee. Go to channel.','Lee, 1.2M subscribers. Go to channel.']){
    LABEL=lb;const r=await run({hideChannels:['Lee']});
    ck('owner icon label "'+lb+'" -> channel Lee parsed (hide channel blocks)',r.blocked);
  }
  LABEL=null;
  process.exit(bad?1:0);
})();
