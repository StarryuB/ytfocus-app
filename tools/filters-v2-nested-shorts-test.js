/* Nested Shorts containers. REAL fixture tests/dom-regression/fixtures/m-search-shorts.html.gz: m.youtube.com/results?search_query=shorts,
   captured 2026-12-15 (headless Chrome 159, Android UA, signed out): 16 ytm-shorts-lockup-view-model inside plain grid cells
   <div class="ytGridShelfViewModelGridShelfItem">, 4 of those cells inside <grid-shelf-view-model>, all of it inside lazy-list /
   ytm-item-section-renderer. Hiding a lockup used to leave its cell behind as an empty box in the grid; a cell is now hidden with its
   card and given back when a card in it is visible again. hideShorts must still remove every lockup and every emptied shelf. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const raw=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/m-search-shorts.html.gz'))).toString('utf8');
let bad=0;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)bad++};
t('injection.js is the real script',src.length>40000&&src.indexOf('ytf-keyword-hidden')>=0);
const LOCK='ytm-shorts-lockup-view-model';
const run=async(cfg)=>{
  const d=new JSDOM(raw.replace('</head>','<style>'+css+'</style></head>'),{url:'https://m.youtube.com/results?search_query=shorts',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  const w=d.window,doc=w.document;
  const locks=[...doc.querySelectorAll(LOCK)],shelves=[...doc.querySelectorAll('grid-shelf-view-model')];
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  await new Promise(r=>setTimeout(r,700));
  const hidden=el=>{for(let e=el;e;e=e.parentElement){const s=w.getComputedStyle(e);if(s.display==='none'||s.visibility==='hidden')return true}return false};
  /* a grid cell that is still painted but has no visible card left in it: the empty box the old code left behind */
  const emptyCells=[...doc.querySelectorAll('div[class*="GridShelfItem"]')].filter(c=>!hidden(c)&&[...c.querySelectorAll(LOCK)].length>0&&[...c.querySelectorAll(LOCK)].every(hidden));
  return {locks,shelves,doc,w,hidden,emptyCells};
};
(async()=>{
  const kw=await run({keywords:['roblox'],showKeywords:[],showOnChannels:false,hideShorts:false});
  t('REAL fixture has 16 Shorts lockups',kw.locks.length===16);
  const kwHidden=kw.locks.filter(kw.hidden);
  t('a keyword hides the matching Shorts lockups ('+kwHidden.length+')',kwHidden.length>0);
  t('no empty grid cell is left behind (empty cells: '+kw.emptyCells.length+')',kw.emptyCells.length===0);
  /* YouTube recycles a lockup: the same cell gets a visible card back. The cell must come back with it, not stay hidden. */
  const hiddenLock=kw.locks.find(kw.hidden), cell=hiddenLock&&hiddenLock.closest('div[class*="GridShelfItem"]');
  t('the hidden lockup sits in a grid cell',!!cell);
  if(cell){
    t('its cell is hidden with it',kw.hidden(cell));
    hiddenLock.classList.remove('ytf-keyword-hidden');
    hiddenLock.removeAttribute('data-ytf-kw');hiddenLock.removeAttribute('data-ytf-auto');
    const tt=hiddenLock.querySelector('h3,ytm-shorts-lockup-view-model-title,h2')||hiddenLock;
    tt.textContent='Recycled visible card';
    await new Promise(r=>setTimeout(r,700));
    t('the cell comes back when a visible card is put in it',!kw.hidden(cell)&&!kw.hidden(hiddenLock));
  }
  const hs=await run({keywords:[],showKeywords:[],showOnChannels:false,hideShorts:true});
  t('hideShorts hides every lockup ('+hs.locks.filter(hs.hidden).length+' of '+hs.locks.length+')',hs.locks.every(hs.hidden));
  t('hideShorts hides the emptied shelves ('+hs.shelves.filter(hs.hidden).length+' of '+hs.shelves.length+')',hs.shelves.every(hs.hidden));
  const none=await run({keywords:[],showKeywords:[],showOnChannels:false});
  t('nothing on, nothing hidden',none.locks.every(l=>!none.hidden(l))&&none.emptyCells.length===0);
  console.log(bad?'FAIL filters-v2-nested-shorts '+bad:'PASS filters-v2-nested-shorts');
  process.exit(bad?1:0);
})();
