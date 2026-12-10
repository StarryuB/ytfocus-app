// Continuation starvation: after hiding cards the feed is too short, YouTube never loads more.
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
async function run(url,nCards,nHide,cardPx){
  const dom=new JSDOM('<body><div id="l"></div></body>',{url,runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  w.innerHeight=511;
  // layout stand-in: visible cards * cardPx + sentinel height
  Object.defineProperty(w.HTMLElement.prototype,'scrollHeight',{configurable:true,get(){
    if(this!==d.documentElement&&this!==d.body)return 0;
    let h=0;d.querySelectorAll('ytm-rich-item-renderer').forEach(c=>{if(!c.classList.contains('ytf-keyword-hidden'))h+=cardPx});
    const f=d.getElementById('ytf-fill');if(f)h+=parseFloat(f.style.height)||0;return h;}});
  let scrolls=0;w.addEventListener('scroll',()=>scrolls++);
  const l=d.getElementById('l');
  for(let i=0;i<nCards;i++){const c=d.createElement('ytm-rich-item-renderer');c.innerHTML='<h3>'+(i<nHide?'lofi beats '+i:'Kotlin '+i)+'</h3>';l.appendChild(c);}
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['lofi']})));
  await new Promise(r=>setTimeout(r,3200));
  const f=d.getElementById('ytf-fill');
  return {hidden:d.querySelectorAll('.ytf-keyword-hidden').length,fill:f?parseFloat(f.style.height):0,total:+w.document.documentElement.scrollHeight,scrolls};
}
(async()=>{
  let ok=true;const chk=(n,c)=>{console.log((c?'ok  ':'FAIL')+' '+n);if(!c)ok=false;};
  const a=await run('https://m.youtube.com/',23,5,28); // 18 visible*28=504 < 1.5*511
  console.log(JSON.stringify(a));
  chk('short feed: cards hidden',a.hidden===5);
  chk('short feed: sentinel exists and page reaches 1.5 screens',a.fill>0&&a.total>=511*1.5);
  chk('short feed: scroll nudges happen then stop (1..6)',a.scrolls>=1&&a.scrolls<=6);
  const b=await run('https://m.youtube.com/',23,5,200); // tall enough
  console.log(JSON.stringify(b));
  chk('tall feed: no sentinel, no nudges',b.fill===0&&b.scrolls===0);
  const e=await run('https://m.youtube.com/',0,0,28); // nothing hidden (empty or unfiltered feed)
  chk('nothing hidden: no sentinel, no nudges',e.fill===0&&e.scrolls===0);
  const c=await run('https://m.youtube.com/watch?v=abc',23,5,28);
  chk('non-feed page: no sentinel',c.fill===0&&c.scrolls===0);
  console.log(ok?'PASS fill':'FAIL fill');process.exit(ok?0:1);
})();
