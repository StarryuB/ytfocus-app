/* Attribute observer (aria-label/title) on the page script. Real rig count (VPN agent, search "lofi"): 240 mutations, 151 attributes, only 1 of them aria-label/title.
   1) a card whose title node has no text and whose aria-label changes to the keyword is hidden;
   2) 200 title/aria-label flips outside any card (player buttons) cause no scan flush and no 120 ms batch;
   3) the same flips inside a card are rejudged once per round, not per flip.  Usage: NODE_PATH=<jsdom> node tools/attr-observer-test.js */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const wait=ms=>new Promise(r=>setTimeout(r,ms));
(async()=>{
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"><ytm-compact-video-renderer id="k"><h3 aria-label="calm piano"></h3><ytm-badge-and-byline-renderer><span>chan</span></ytm-badge-and-byline-renderer></ytm-compact-video-renderer></div><button id="b" title="Play"></button></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document,cnt={raf:0,t120:0};
  const raf=w.requestAnimationFrame.bind(w);w.requestAnimationFrame=f=>raf(function(t){cnt.raf++;return f(t)});
  const st=w.setTimeout.bind(w);w.setTimeout=(f,dl,...a)=>st(function(){if(dl===120)cnt.t120++;return f(...a)},dl,...a);
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzzz'],showKeywords:[],showOnChannels:true})));
  await wait(300);
  let ok=true;const say=(p,m)=>{ok=ok&&p;console.log((p?'PASS ':'FAIL ')+m)};
  const k=d.getElementById('k');
  k.querySelector('h3').setAttribute('aria-label','zzzz tutorial');await wait(700);
  say(k.classList.contains('ytf-keyword-hidden'),'aria-label change to the keyword hides the card');
  k.querySelector('h3').setAttribute('aria-label','calm piano');await wait(700);
  say(!k.classList.contains('ytf-keyword-hidden'),'aria-label change back shows it again');
  cnt.raf=0;cnt.t120=0;
  const b=d.getElementById('b');for(let i=0;i<200;i++){b.setAttribute('title',i%2?'Play':'Pause');if(i%20===19)await wait(30)}
  await wait(700);
  say(cnt.raf===0&&cnt.t120===0,'200 title flips outside cards: flushes='+cnt.raf+' batches='+cnt.t120+' (expect 0/0)');
  cnt.raf=0;cnt.t120=0;
  const h=k.querySelector('h3');for(let i=0;i<200;i++)h.setAttribute('title','t'+i);
  await wait(700);
  say(cnt.raf<=2&&cnt.t120===0,'200 title flips in one card, one synchronous round: flushes='+cnt.raf+' batches='+cnt.t120+' (expect <=2/0)');
  process.exit(ok?0:1);
})();
