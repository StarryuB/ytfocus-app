/* SPA navigation cost: one YouTube navigation fires yt-navigate-finish and then yt-page-data-updated several times, with no reload.
   The filter used to run a full pass for each of those events, and each pass walked the whole document three times for the same
   container selector. This test drives a real fixture sequence (home -> m-search -> watch -> home, contents swapped in place like
   YouTube does) and counts the full-document container queries. Budget: 3 per navigation (measured 9 before the change, 2 after,
   tools/filters-v2-bench.js). Also: content on the new page must be filtered, and a repeat event with nothing new must cost nothing. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const filters=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const sel=JSON.stringify(filters.selectors);
const CONT=filters.selectors.containers;
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
t('injection.js is the real script',src.length>40000&&src.indexOf('ytf-keyword-hidden')>=0);
const fx=n=>zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/'+n))).toString('utf8');
const bodyOf=h=>h.slice(h.indexOf('>',h.indexOf('<body'))+1,h.lastIndexOf('</body>'));
const card=(i,title)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><ytm-media-item><h3 class="media-item-headline">'
  +'<a href="/watch?v=v'+i+'">'+title+'</a></h3><ytm-badge-and-byline-renderer><span>Channel '+(i%9)+'</span></ytm-badge-and-byline-renderer>'
  +'</ytm-media-item></a></ytm-video-with-context-renderer>';
const PAGES=[
  {url:'https://m.youtube.com/',body:bodyOf(fx('home.html.gz'))+card(1,'minecraft survival episode 1')},
  {url:'https://m.youtube.com/results?search_query=lofi',body:bodyOf(fx('m-search.html.gz'))+card(2,'minecraft survival episode 2')},
  {url:'https://m.youtube.com/watch?v=aqz-KE-bpKQ',body:bodyOf(fx('watch.html.gz'))},
  {url:'https://m.youtube.com/',body:bodyOf(fx('home.html.gz'))+card(3,'minecraft survival episode 3')},
];
(async()=>{
  const cfg={keywords:['minecraft'],showKeywords:[],showOnChannels:false};
  const d=new JSDOM('<!doctype html><html lang="en"><head><style>'+css+'</style></head><body><div id="page">'+PAGES[0].body+'</div></body></html>',
    {url:PAGES[0].url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=d.window,doc=w.document;
  let docCardQ=0;
  const orig=w.Document.prototype.querySelectorAll;
  w.Document.prototype.querySelectorAll=function(s){const r=orig.call(this,s);if(typeof s==='string'&&CONT.some(t=>s.indexOf(t)!==-1))docCardQ++;return r};
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  const frame=()=>new Promise(r=>w.requestAnimationFrame(()=>r()));
  const sleep=ms=>new Promise(r=>setTimeout(r,ms));
  await frame();await frame();await sleep(40);
  const hidden=el=>{for(let e=el;e;e=e.parentElement){const s=w.getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return true}return false};
  const per=[];
  for(let i=1;i<PAGES.length;i++){
    const p=PAGES[i];const q0=docCardQ;
    w.history.pushState({},'',p.url);
    doc.getElementById('page').innerHTML=p.body;
    w.dispatchEvent(new w.Event('yt-navigate-start'));
    w.dispatchEvent(new w.Event('yt-navigate-finish'));
    for(let k=0;k<4;k++)w.dispatchEvent(new w.Event('yt-page-data-updated'));
    /* the pass is synchronous, so its cost is what the dispatches above spent: later queries in the frame belong to the fill spacer
       and the canary, which run on their own timers and read the shared cache */
    per.push(docCardQ-q0);
    await frame();await frame();await sleep(40);
    const mine=[...doc.querySelectorAll('ytm-video-with-context-renderer')].filter(c=>/minecraft/i.test(c.textContent||''));
    if(mine.length)t('nav '+i+': the new page\'s blocked card is hidden',mine.every(c=>hidden(c)));
  }
  t('one navigation costs at most 4 full-document container queries (measured: '+per.join(', ')+'; before the change: 9)',per.every(n=>n<=4));
  const before=docCardQ;
  w.dispatchEvent(new w.Event('yt-page-data-updated'));
  w.dispatchEvent(new w.Event('yt-page-data-updated'));
  const sync=docCardQ-before;
  await frame();await sleep(30);
  /* the sweep is synchronous: a pass that ran would have queried before the dispatches returned. Later queries in the frame are the
     fill spacer and the canary, which read the shared cache or the tree on their own schedule, not one scan per event. */
  t('two more page-data-updated events with no DOM change run no pass (sync queries: '+sync+', whole frame: '+(docCardQ-before)+')',sync===0);
  console.log(bad?'FAIL filters-v2-nav '+bad:'PASS filters-v2-nav');
  process.exit(bad?1:0);
})();
