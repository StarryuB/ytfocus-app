/* injection scan cost: appending to a long feed must not rescan the cards already there (O(N^2) on infinite scroll) */
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const tag=(sel.containers[0]).split(/[ ,.\[]/)[0];
const cfg={hideShorts:true,keywords:['lofi']};
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
(async()=>{
  const dom=new JSDOM('<body><div id="l"></div></body>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;let qsa=0;const o=w.Element.prototype.querySelector;
  w.Element.prototype.querySelector=function(s){qsa++;return o.call(this,s);};
  w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  const d=w.document,l=d.getElementById('l');
  const card=(t)=>{const a=d.createElement(tag);a.innerHTML='<h3>'+t+'</h3><a href="/watch?v=x">l</a>';return a;};
  const hid=x=>x.classList.contains('ytf-keyword-hidden');
  /* 1: big first dump (400 cards at once) is fully filtered */
  const first=[];for(let i=0;i<400;i++){const c=card(i%5==0?'lofi mix '+i:'kotlin '+i);first.push(c);l.appendChild(c);}
  await sleep(600);
  check('dump400: all lofi hidden, others kept',first.every((c,i)=>hid(c)===(i%5==0)));
  /* 2: append 1 card to the 400-card feed: scan cost must not grow with feed length */
  qsa=0;const extra=card('lofi new');l.appendChild(extra);await sleep(600);
  check('append1: new card filtered',hid(extra));
  check('append1: per-card queries independent of feed length',qsa<40,'qsa='+qsa);
  /* 3: 20-card batch */
  qsa=0;const batch=[];for(let i=0;i<20;i++){const c=card(i%2?'lofi b'+i:'kotlin b'+i);batch.push(c);l.appendChild(c);}await sleep(600);
  check('batch20: filtered',batch.every((c,i)=>hid(c)===!!(i%2)));
  check('batch20: qsa bounded',qsa<200,'qsa='+qsa);
  /* 4: late title (card arrives empty, text comes later) */
  const late=d.createElement(tag);late.innerHTML='<h3></h3><a href="/watch?v=y">l</a>';l.appendChild(late);await sleep(50);
  late.querySelector('h3').textContent='LOFI late';await sleep(600);
  check('late title: card hidden',hid(late));
  /* 5: nested wrapper appended (card inside a new section) */
  const sec=d.createElement('div');const nc=card('lofi nested');sec.appendChild(nc);const kc=card('kotlin nested');sec.appendChild(kc);l.appendChild(sec);await sleep(600);
  check('nested: wrapped cards filtered',hid(nc)&&!hid(kc));
  console.log(fails?'FAIL perf-scan':'PASS perf-scan');process.exit(fails?1:0);
})();
