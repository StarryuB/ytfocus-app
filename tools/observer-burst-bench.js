/* observer burst bench (jsdom stand-in, NOT phone/Chrome). A feed with 300 cards, then 20 batches (150 ms apart) of 500 added nodes, per scenario:
   one500 = 500 cards in ONE insertAdjacentHTML; each500 = 500 cards via 500 appendChild calls (500 mutation records in one callback); noncard500 = 500 text/comment/script/span nodes (no container) via appendChild.
   Wrapped: MutationObserver callback (count, ms, records), scanNode (calls, ms), scanCard (calls), flushDirty (count, ms, dirty length). Final check: matching cards (1 in 10) hidden?
   Usage: NODE_PATH=<jsdom> node --expose-gc tools/observer-burst-bench.js <git-rev> */
const path=require('path'),cp=require('child_process');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..'),rev=process.argv[2];if(!rev){console.log('rev required');process.exit(1)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',rev+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
let src=get('app/src/main/assets/injection.js');const sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const A=['function scanCard(el) {','function scanNode(scope) {','function flushDirty() {'];
for(const a of A)if(src.split(a).length!==2){console.log('FAIL anchor '+a);process.exit(1)}
src=src.replace(A[0],'function scanCard(el) { window.__S.card++; return __scanCard(el) } function __scanCard(el) {')
 .replace(A[1],'function scanNode(scope) { var __s=performance.now(); try { return __scanNode(scope) } finally { window.__S.node++; window.__S.nodeMs+=performance.now()-__s; window.__S.nodeT.push(scope.nodeType+":"+scope.tagName) } } function __scanNode(scope) {')
 .replace(A[2],'function flushDirty() { var __t=performance.now(),__d=dirty.length; try { return __flushDirty() } finally { if(__d){window.__S.fl.push(performance.now()-__t);window.__S.fd.push(__d)} } } function __flushDirty() {');
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const pct=(a,p)=>{if(!a.length)return 0;const s=[...a].sort((x,y)=>x-y);return +s[Math.min(s.length-1,Math.floor(p*s.length))].toFixed(2)};
const card=(i,t)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+t+' '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
(async()=>{console.log('tree '+sha+' injection.js '+src.length+' bytes');
 for(const sc of (process.env.SC||'one500,each500,noncard500').split(',')){
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});const w=dom.window;
  w.__S={card:0,node:0,nodeMs:0,nodeT:[],fl:[],fd:[],cb:[],recs:[]};
  const MO=w.MutationObserver;w.MutationObserver=class extends MO{constructor(cb){super(function(m,o){const s=performance.now();try{return cb.call(this,m,o)}finally{w.__S.cb.push(performance.now()-s);w.__S.recs.push(m.length)}})}};
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi'],showKeywords:[],showOnChannels:true})));
  await sleep(100);const c=w.document.getElementById('c');
  let n=0;c.innerHTML=Array.from({length:300},(_,i)=>card(n++,i%10==0?'skibidi toilet':'calm piano')).join('');await sleep(1500);
  const S=w.__S;S.card=S.node=S.nodeMs=0;S.nodeT=[];S.fl=[];S.fd=[];S.cb=[];S.recs=[];
  const t0=Date.now();
  for(let b=0;b<20;b++){
   if(sc=='one500'){c.insertAdjacentHTML('beforeend',Array.from({length:500},(_,i)=>{const k=n++;return card(k,k%10==0?'skibidi toilet':'calm piano')}).join(''))}
   else if(sc=='each500'){const t=w.document.createElement('template');t.innerHTML=Array.from({length:500},(_,i)=>{const k=n++;return card(k,k%10==0?'skibidi toilet':'calm piano')}).join('');for(const e of Array.from(t.content.children))c.appendChild(e)}
   else{const NN=sc=='noncard100'?100:500;for(let i=0;i<NN;i++){const r=i%4;c.appendChild(r==0?w.document.createTextNode('x'+i):r==1?w.document.createComment('c'+i):r==2?w.document.createElement('script'):w.document.createElement('span'))}}
   await sleep(150)}
  await sleep(2500);
  const cs=c.querySelectorAll('ytm-video-with-context-renderer');let miss=0,over=0;cs.forEach((e,i)=>{const m=e.querySelector('h3').textContent.indexOf('skibidi')>=0,h=e.classList.contains('ytf-keyword-hidden');if(m&&!h)miss++;if(!m&&h)over++});
  const kinds={};S.nodeT.forEach(k=>kinds[k]=(kinds[k]||0)+1);
  console.log(JSON.stringify({tree:sha,scenario:sc,wall_s:+((Date.now()-t0)/1000).toFixed(1),cards_total:cs.length,observer_callbacks:S.cb.length,cb_records_p50:pct(S.recs,.5),cb_records_max:pct(S.recs,1),cb_ms_p50:pct(S.cb,.5),cb_ms_p95:pct(S.cb,.95),cb_ms_max:pct(S.cb,1),flushes:S.fl.length,flush_ms_p50:pct(S.fl,.5),flush_ms_p95:pct(S.fl,.95),flush_ms_max:pct(S.fl,1),dirty_len_p50:pct(S.fd,.5),dirty_len_max:pct(S.fd,1),scanNode_calls:S.node,scanNode_ms_total:+S.nodeMs.toFixed(0),scanNode_ms_per_call:+(S.nodeMs/Math.max(1,S.node)).toFixed(3),scanNode_scope_kinds:kinds,scanCard_calls:S.card,matching_not_hidden:miss,wrongly_hidden:over}));
  w.close()}
 process.exit(0)})();
