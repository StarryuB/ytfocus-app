// A nudge pulls the page to the bottom so the continuation sentinel enters the viewport, then puts the scroll offset
// back in the same frame: the user sees nothing move, and the search header never jumps (the owner 2026-12-13).
// fill-budget-test.js only greps for the two source lines; this one drives the loop and watches the offset itself.
// Run: NODE_PATH=<jsdom dir> node tools/nudge-scroll-test.js
const fs=require('fs'),path=require('path');const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const src=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
(async()=>{
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="l"></div></body></html>',{url:'https://m.youtube.com/results?search_query=lofi',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document,de=d.documentElement;
  w.innerHeight=511;
  /* layout stand-in: 28 px per card that is not hidden, plus the spacer, plus the continuation row */
  Object.defineProperty(de,'scrollHeight',{configurable:true,get(){
    let h=0;d.querySelectorAll('ytm-rich-item-renderer').forEach(c=>{if(!c.classList.contains('ytf-keyword-hidden'))h+=28});
    const f=d.getElementById('ytf-fill');if(f)h+=parseFloat(f.style.height)||0;return h+40;}});
  /* jsdom has no layout, so scrollTop is ours: it records every value written and what a listener saw mid-nudge */
  let y=0;const writes=[],seen=[];
  Object.defineProperty(de,'scrollTop',{configurable:true,get(){return y},set(v){y=v;writes.push(v)}});
  w.addEventListener('scroll',()=>seen.push(y));
  const l=d.getElementById('l');
  for(let i=0;i<23;i++){const c=d.createElement('ytm-rich-item-renderer');c.innerHTML='<h3>lofi beats '+i+'</h3>';l.appendChild(c);}
  l.appendChild(d.createElement('ytm-continuation-item-renderer'));
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['lofi']})));
  await sleep(300);
  y=120;                                  /* the user is 120 px down the page when the first nudge goes out */
  const before=seen.length;
  await sleep(2200);
  const nudgeSeen=seen.slice(before);
  const bottom=de.scrollHeight;
  check('a nudge actually went out',nudgeSeen.length>0,'scroll events '+nudgeSeen.length);
  check('the sentinel saw the bottom of the page',nudgeSeen.some(v=>v===bottom),'listener saw '+JSON.stringify(nudgeSeen.slice(0,3))+' bottom '+bottom);
  check('the offset is back where the user left it',y===120,'final scrollTop '+y);
  const twoSets=writes.filter(v=>v===bottom).length>0&&writes[writes.length-1]===120;
  check('bottom then restore, in that order',twoSets,'writes '+JSON.stringify(writes.slice(0,4)));
  dom.window.close();
  console.log(fails?'FAIL nudge-scroll':'PASS nudge-scroll');process.exit(fails?1:0);
})();

