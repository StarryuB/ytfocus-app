/* Late hide. A card that arrives complete (a continuation batch, a card YouTube recycles with its title already in place) used to be
   marked dirty and hidden on the next animation frame: one painted frame of a blocked card, measured as "0 of 6 batches hidden before
   the next frame" in tools/filters-v2-bench.js. The mutation callback now judges the added cards itself, so the hide lands before the
   next frame. This test inserts batches of matching cards and checks, at a setTimeout(0) boundary (after the mutation microtask
   checkpoint, before the next frame), that every one of them is already hidden. */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
t('injection.js is the real script',src.length>40000&&src.indexOf('ytf-keyword-hidden')>=0);
const card=(i,title)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><ytm-media-item><h3 class="media-item-headline">'
  +'<a href="/watch?v=v'+i+'">'+title+'</a></h3><ytm-badge-and-byline-renderer><span>Channel '+(i%9)+'</span></ytm-badge-and-byline-renderer>'
  +'</ytm-media-item></a></ytm-video-with-context-renderer>';
(async()=>{
  const cfg={keywords:['minecraft'],showKeywords:[],showOnChannels:false};
  const base=Array.from({length:60},(_,i)=>card(i,'calm piano lofi video '+i)).join('');
  const d=new JSDOM('<!doctype html><html lang="en"><head><style>'+css+'</style></head><body><ytm-app><ytm-browse><div id="contents">'+base+'</div></ytm-browse></ytm-app></body></html>',
    {url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=d.window,doc=w.document;
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  const frame=()=>new Promise(r=>w.requestAnimationFrame(()=>r()));
  const sleep=ms=>new Promise(r=>setTimeout(r,ms));
  await frame();await frame();await sleep(60);
  const hidden=el=>{for(let e=el;e;e=e.parentElement){const s=w.getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return true}return false};
  const cont=doc.getElementById('contents');
  const results=[];
  for(let rep=0;rep<4;rep++){
    cont.insertAdjacentHTML('beforeend',Array.from({length:12},(_,i)=>card(1000+rep*100+i,'minecraft survival episode '+(rep*100+i))).join(''));
    const added=[...cont.children].slice(-12);
    await sleep(0);   /* after the mutation microtask checkpoint, before the next frame */
    results.push(added.filter(hidden).length);
    await frame();await frame();await sleep(20);
  }
  t('every matching card of a 12-card batch is hidden before the next frame ('+results.join(', ')+' of 12)',results.every(n=>n===12));
  const rest=[...cont.children].slice(-48);
  t('and they stay hidden',rest.every(hidden));
  const clean=[...cont.children].slice(0,60);
  t('the cards that match nothing are still shown',clean.every(e=>!hidden(e)));
  console.log(bad?'FAIL filters-v2-flicker '+bad:'PASS filters-v2-flicker');
  process.exit(bad?1:0);
})();
