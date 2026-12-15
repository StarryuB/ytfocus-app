/* Scroll/scan cost at larger sizes: the four gate cases (search feed at 220 / 460 / 1160 cards, steady 620) plus two larger ones the
   gate does not cover: a mobile watch page whose recommendation column holds 200 cards, and a search feed holding 2000 cards.
   Same harness and the same counter as tools/scroll-work-test.js: nodes returned by querySelectorAll and the number of calls per round,
   which are deterministic and independent of machine speed. Usage: NODE_PATH=<jsdom> node tools/scroll-scale-test.js [case] [reps]
   case: all (default) | c60 | c300 | c1000 | steady | watch200 | feed2000. Prints one JSON line per run. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');
const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const CONT=sel.containers.join(',');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const FX={search:'tests/dom-regression/fixtures/search.html.gz',watch:'tests/dom-regression/fixtures/watch.html.gz'};
const URLS={search:'https://m.youtube.com/results?search_query=test',watch:'https://m.youtube.com/watch?v=test'};
function load(kind){return zlib.gunzipSync(fs.readFileSync(path.join(root,FX[kind]))).toString('utf8');}
const CFG={keywords:['a','e','i','o','u'],showKeywords:[],showOnChannels:true,hideShorts:true,
  filterComments:true,disableAutoplay:true,hideMoreFromYouTube:true};
const SIZES=[60,300,1000], ROUNDS=8, ADD=20, MAX_QSA_CALLS=95;
async function build(target,kind){
  kind=kind||'search';
  const dom=new JSDOM(load(kind),{url:URLS[kind],runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  const cards=[...d.querySelectorAll(CONT)];
  if(!cards.length){console.log('FAIL no container in fixture');process.exit(1);}
  if(target>cards.length){const par=cards[cards.length-1].parentNode;let i=0,n=cards.length;
    while(n<target){const c=cards[i++%cards.length].cloneNode(true);
      c.querySelectorAll('a[href*="/watch?v="]').forEach(a=>a.setAttribute('href','/watch?v=x'+i));
      par.appendChild(c);
      /* recount every 32 appends instead of every one: a querySelectorAll per append made the build O(n^2) on the 2000-card case,
         and the counter that matters is installed after the build */
      if(i%32===0) n=d.querySelectorAll(CONT).length; else n++;}}
  const cardsAfter=d.querySelectorAll(CONT).length;
  w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify(CFG)));
  await new Promise(x=>setTimeout(x,250));
  return {w,d,cards,n:d.querySelectorAll(CONT).length,par:cards[cards.length-1].parentNode};
}
function counter(w){
  const c={calls:0,nodes:0};
  const P=w.Element.prototype, D=w.Document.prototype;
  const a=P.querySelectorAll, b=D.querySelectorAll;
  P.querySelectorAll=function(){const r=a.apply(this,arguments);c.calls++;c.nodes+=r.length;return r;};
  D.querySelectorAll=function(){const r=b.apply(this,arguments);c.calls++;c.nodes+=r.length;return r;};
  return c;
}
async function continuation(target,kind){
  const {w,d,cards,par}=await build(target,kind);
  const c=counter(w);
  for(let r=0;r<ROUNDS;r++){
    for(let k=0;k<ADD;k++){const el=cards[(r*ADD+k)%cards.length].cloneNode(true);
      el.querySelectorAll('a[href*="/watch?v="]').forEach(a=>a.setAttribute('href','/watch?v=y'+r+k));
      par.appendChild(el);}
    const tt=cards[r%cards.length].querySelector(sel.title[0])||cards[r%cards.length];
    if(tt) tt.textContent='Rewritten '+r;
    await new Promise(x=>setTimeout(x,0));
    await new Promise(x=>w.requestAnimationFrame(()=>x()));
    await new Promise(x=>setTimeout(x,160));
  }
  const out={case:(kind==='watch'?'watch':'continuation'),cards:d.querySelectorAll(CONT).length,
    qsa_calls_per_round:+(c.calls/ROUNDS).toFixed(1),qsa_nodes_per_round:Math.round(c.nodes/ROUNDS)};
  w.close();return out;
}
async function steady(target,kind){
  const {w,d,cards,par}=await build(target,kind);
  for(let k=0;k<ADD;k++){const el=cards[k].cloneNode(true);
    el.querySelectorAll('a[href*="/watch?v="]').forEach(a=>a.setAttribute('href','/watch?v=z'+k));
    par.appendChild(el);}
  await new Promise(x=>setTimeout(x,200));
  const c=counter(w);
  for(let r=0;r<ROUNDS;r++){
    for(let k=0;k<6;k++){const el=cards[(r*6+k)%cards.length];
      const tt=el.querySelector(sel.title[0])||el; tt.textContent='Recycled '+r+'-'+k;}
    await new Promise(x=>setTimeout(x,0));
    await new Promise(x=>w.requestAnimationFrame(()=>x()));
    await new Promise(x=>setTimeout(x,160));
  }
  const out={case:'steady',cards:d.querySelectorAll(CONT).length,
    qsa_calls_per_round:+(c.calls/ROUNDS).toFixed(1),qsa_nodes_per_round:Math.round(c.nodes/ROUNDS)};
  w.close();return out;
}
(async()=>{
  const argCase=(process.argv[2]||'all'), reps=Math.max(1,parseInt(process.argv[3]||'1',10));
  const CASES={
    c60:()=>continuation(60,'search'),
    c300:()=>continuation(300,'search'),
    c1000:()=>continuation(1000,'search'),
    steady:()=>steady(600,'search'),
    watch200:()=>continuation(200,'watch'),
    feed2000:()=>continuation(2000,'search'),
  };
  const names=argCase==='all'?Object.keys(CASES):[argCase];
  for(const n of names){
    if(!CASES[n]){console.error('unknown case '+n);process.exit(2);}
    for(let r=1;r<=reps;r++){
      const t0=Date.now();const res=await CASES[n]();
      console.log(JSON.stringify(Object.assign({case:n,run:r,ms:Date.now()-t0},res)));
    }
  }
})();
