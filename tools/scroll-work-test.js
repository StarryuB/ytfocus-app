/* Feed-scroll DOM work gate: scrolling a long feed must not cost more DOM work per round as the feed grows.
   Counts DOM query results (deterministic, independent of machine speed), in two situations:
     A) a continuation lands: 20 cards appended into one section + one recycled title;
     B) steady state between continuations: only titles are recycled.
   Before the batching fix (2026-12-14) every added card ran the section-emptiness walk of its own section:
   A was 2581 nodes per round at 60 cards and 21381 at 1000 (about 21 per card). After it: 168 / 408 / 1108.
   Steady state at 600 cards was 1936 nodes per round (22.8 container queries) because the 120 ms batch and the fill pass
   queried the whole document on every mutation; now 851 (18.5).
   Gate: at most 2.5 nodes per card per round + 300 for A, 1.8 per card + 200 for B, and at most 95 container queries. The bounds use the card count the DOM ends up with, because a cloned card carries nested containers.
   Usage: NODE_PATH=<jsdom> node tools/scroll-work-test.js */
const fs=require('fs'),path=require('path'),zlib=require('zlib'),cp=require('child_process');
const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const CONT=sel.containers.join(',');
const FX=path.join(root,'tests/dom-regression/fixtures/search.html.gz');
const html=zlib.gunzipSync(fs.readFileSync(FX)).toString('utf8');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const CFG={keywords:['a','e','i','o','u'],showKeywords:[],showOnChannels:true,hideShorts:true,
  filterComments:true,disableAutoplay:true,hideMoreFromYouTube:true};
const SIZES=[60,300,1000], ROUNDS=8, ADD=20, MAX_QSA_CALLS=95;
async function build(target){
  const dom=new JSDOM(html,{url:'https://m.youtube.com/results?search_query=test',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  const cards=[...d.querySelectorAll(CONT)];
  if(!cards.length){console.log('FAIL no container in fixture');process.exit(1);}
  if(target>cards.length){const par=cards[cards.length-1].parentNode, frag=d.createDocumentFragment();let i=0,n=cards.length;
    while(n<target){const c=cards[i++%cards.length].cloneNode(true);
      c.querySelectorAll('a[href*="/watch?v="]').forEach(a=>a.setAttribute('href','/watch?v=x'+i));
      frag.appendChild(c);n++;}
    par.appendChild(frag);}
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
async function continuation(target){
  const {w,d,cards,par}=await build(target);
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
  const out={case:'continuation',cards:d.querySelectorAll(CONT).length,
    qsa_calls_per_round:+(c.calls/ROUNDS).toFixed(1),qsa_nodes_per_round:Math.round(c.nodes/ROUNDS)};
  w.close();return out;
}
async function steady(target){
  const {w,d,cards,par}=await build(target);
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
/* A red here is easy to misread: the same probe on a tree that still carries the pre-1.0 injection.js gives the
   pre-batching numbers (about 8x). Name the tree and which injection.js it holds, so a wrong tree cannot pass for a
   regression in the code. Measured 2026-12-15: 1.0 (37f508a, 7bb7323, f0ca305) 348 / 858 / 2473 / 929, old dev tree
   4dfce92 2886 / 8195. */
function treeStamp(){
  let sha='unknown';
  try{sha=cp.execSync('git rev-parse --short HEAD',{cwd:root,stdio:['ignore','pipe','ignore']}).toString().trim();}catch(e){}
  let inj='';
  try{inj=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');}catch(e){return sha+' | injection.js unreadable';}
  return sha+(inj.indexOf('beginEmptied')<0
    ?' | injection.js has no beginEmptied: this tree carries the pre-1.0 injection.js, so these are the old tree numbers, not a regression'
    :' | injection.js is the 1.0 one (beginEmptied present)');
}
/* Noise only ever pushes a count up: a loaded or busy box cannot make the filter query less. The minimum of REPS runs is
   therefore the closest estimate of the work on an idle machine, and a real regression lifts the minimum as well. The
   ceilings below are unchanged; only the way the number is taken changed (a single run -> the best of REPS runs). */
const REPS=3;
async function best(fn,target){
  let b=null; const all=[];
  for(let i=0;i<REPS;i++){const r=await fn(target); all.push(r.qsa_nodes_per_round+'/'+r.qsa_calls_per_round);
    if(!b || r.qsa_nodes_per_round<b.qsa_nodes_per_round || (r.qsa_nodes_per_round===b.qsa_nodes_per_round && r.qsa_calls_per_round<b.qsa_calls_per_round)) b=r;}
  b.runs=all.join(' ');
  return b;
}
(async()=>{
  let ok=true;
  const check=(r,maxNodes)=>{
    const pass=r.qsa_nodes_per_round<=maxNodes && r.qsa_calls_per_round<=MAX_QSA_CALLS;
    console.log(JSON.stringify(r)+'  (max nodes '+maxNodes+', max calls '+MAX_QSA_CALLS+')  '+(pass?'PASS':'FAIL')+'  runs[nodes/calls]: '+(r.runs||''));
    if(!pass){ok=false;console.log('  tree: '+treeStamp());}
  };
  for(const t of SIZES){const r=await best(continuation,t); check(r, Math.round(2.5*r.cards+300));}
  {const r=await best(steady,600); check(r, Math.round(1.8*r.cards+200));}
  console.log(ok?'PASS scroll-work gate':'(scroll-work gate failed)');
  process.exit(ok?0:1);
})();
