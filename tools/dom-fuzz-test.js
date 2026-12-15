/* Malformed-DOM fuzz of injection.js (jsdom). For every case: no exception (eval, window 'error' events), sweep+flush stay under 50 ms per 500 nodes,
   and a card without the hidden keyword is never hidden (a card with it is). Usage: NODE_PATH=<jsdom> node tools/dom-fuzz-test.js
   Flake policy (2026-12-13): the sweep budget is a timing assert, so it is calibrated per case, in this process, right before the timed
   sweep (calib.js measures once at require time and its best-of-7 under-reads a sustained load: load 7.6 on 4 cores made this test red
   while every case passed alone). A case whose only failure is the time assert is rebuilt and re-timed up to 3 times and the best attempt
   decides; a real regression is slow on all three. Behaviour and work-counter asserts are never retried - they are deterministic. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const CAL=require('./calib');CAL.log('dom-fuzz');
const src0=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
/* work counters (deterministic, load-independent): characters walked by the keyword automaton and keyword verifications */
function hook(s){const o=s.replace('scan: for (i = 0; i < hayNorm.length; i++) {','scan: for (i = 0; i < hayNorm.length; i++) { window.__W=(window.__W||0)+1;').replace('ytfStats.verif++;','ytfStats.verif++; window.__V=(window.__V||0)+1;');
  if(!o.includes('window.__W')||!o.includes('window.__V')){console.log('FAIL injection.js hooks not found (scan loop / verif counter moved)');process.exit(1)}return o}
const src=hook(src0);
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const KW='minecraft';
const cfg=JSON.stringify({keywords:[KW],showKeywords:[],showOnChannels:true,hideShorts:false});
const T='ytm-video-with-context-renderer';
const card=(i,title,extra)=>`<${T} data-i="${i}"><a href="/watch?v=v${i}"><h3>${title}</h3></a><ytm-badge-and-byline-renderer><span>Chan ${i%7}</span></ytm-badge-and-byline-renderer>${extra||''}</${T}>`;
const wait=ms=>new Promise(r=>setTimeout(r,ms));
const results=[];
const BOUND=JSON.parse(fs.readFileSync(path.join(__dirname,'dom-fuzz-work.json'),'utf8'));   /* per case: max [chars, verif], measured on the clean script */
const TRIES=3;
async function attempt(name,build,check,nodes,mult){
  const errs=[];
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  w.addEventListener('error',e=>errs.push(String(e.message||e.error)));
  try{ w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',cfg)); }catch(e){errs.push('eval: '+e.message)}
  await wait(80);
  let ms=0,msg='';
  try{
    const c=d.getElementById('c');
    build(w,d,c);
    /* this run's own machine speed, measured immediately before the sweep: a sustained load moves both sides */
    const slow=Math.max(CAL.slow,CAL.measure(3)/CAL.base);
    const t=process.hrtime.bigint();
    w.dispatchEvent(new w.Event('yt-page-data-updated'));
    ms=Number(process.hrtime.bigint()-t)/1e6;
    await wait(700);   /* MO callback, rAF flush, 120 ms batch, 400 ms backstop */
    msg=check(d)||'';
    const n=nodes||d.getElementsByTagName('*').length;
    const lim=Math.max(50,50*n/500)*slow*(mult||1);
    const W=w.__W||0,V=w.__V||0,b=BOUND[name];
    if(process.env.DUMP)console.log('WORK '+JSON.stringify(name)+': ['+W+','+V+']');
    const wk=b&&(W>b[0]||V>b[1])?' WORK chars='+W+' (max '+b[0]+') verif='+V+' (max '+b[1]+')':(b?'':' no work bound recorded for this case');
    const ok=!errs.length&&!msg&&!wk&&ms<lim;
    w.close();
    return {ok,errs,msg,wk,ms,lim,n,slow};
  }catch(e){errs.push('case: '+(e&&e.stack||e).toString().split('\n')[0])}
  w.close();
  return {ok:false,errs,msg,wk:'',ms,lim:0,n:0,slow:0};
}
async function kase(name,build,check,nodes,mult){
  let r=null,tries=0;
  for(let i=0;i<TRIES;i++){
    tries=i+1;
    r=await attempt(name,build,check,nodes,mult);
    /* only a pure time failure is re-tried: exceptions, wrong hiding and work-counter breaks are deterministic */
    if(r.ok||r.errs.length||r.msg||r.wk)break;
  }
  const n=r.n||nodes||0;
  const lim=r.lim||0;
  console.log((r.ok?'PASS ':'FAIL ')+name.padEnd(38)+' sweep='+r.ms.toFixed(1)+'ms (limit '+lim.toFixed(0)+', nodes '+n+(tries>1?', tries '+tries:'')+')'+(r.errs.length?' ERR '+r.errs[0]:'')+(r.msg?' '+r.msg:'')+r.wk);
  results.push(r.ok);
}
const hidden=(d,sel2)=>[...d.querySelectorAll(sel2||T)].filter(e=>e.classList.contains('ytf-keyword-hidden'));
const longRtl=('مرحبا بالعالم שלום עולם '+'😀👨‍👩‍👧‍👦🏳️‍🌈 ').repeat(2500);
(async()=>{
  await kase('cards without title/channel/href',(w,d,c)=>{c.innerHTML=`<${T}></${T}><${T}><a></a></${T}><${T}><h3></h3></${T}><${T}><a href=""><h3 aria-label=""></h3></a></${T}><ytm-rich-item-renderer><div></div></ytm-rich-item-renderer>`+card(1,'minecraft survival')},
    d=>{const h=hidden(d);return h.length===1&&h[0].getAttribute('data-i')==='1'?'':'expected only the minecraft card hidden, got '+h.length});
  await kase('50 levels nested cards',(w,d,c)=>{let s=card(99,'calm piano');for(let i=0;i<50;i++)s=`<${T}>${s}<h3>level ${i}</h3></${T}>`;c.innerHTML=s+card(2,'minecraft x')},
    d=>{const bad=[...d.querySelectorAll(T)].filter(e=>e.classList.contains('ytf-keyword-hidden')&&!/minecraft/.test(e.textContent)); return bad.length?'wrongly hidden '+bad.length:''});
  await kase('5000 nodes in one append',(w,d,c)=>{let s='';for(let i=0;i<1000;i++)s+=card(i,i%10===0?'minecraft ep '+i:'calm piano '+i);c.insertAdjacentHTML('beforeend',s)},
    d=>{const all=[...d.querySelectorAll(T)];const wrong=all.filter(e=>e.classList.contains('ytf-keyword-hidden')!==/minecraft/.test(e.textContent));return wrong.length?'misjudged '+wrong.length+' of '+all.length:''});
  await kase('empty shadow roots',(w,d,c)=>{c.innerHTML=card(1,'calm piano')+card(2,'minecraft');for(const e of c.querySelectorAll('*'))try{e.attachShadow({mode:'open'})}catch(x){}},
    d=>{const h=hidden(d);return h.length===1&&h[0].getAttribute('data-i')==='2'?'':'got hidden '+h.length});
  await kase('closed shadow root on card',(w,d,c)=>{c.innerHTML=card(1,'calm piano');c.firstElementChild.attachShadow({mode:'closed'}).innerHTML='<h3>minecraft</h3>'},
    d=>hidden(d).length?'hid a card because of shadow-only text':'');
  /* budget x1.47: the flat per-node limit misses this case - its cost is 100k chars of RTL+emoji through the keyword
     automaton, which scales worse than the calib jsdom baseline on PARTIALLY loaded boxes (sweep/limit up to 1.18 measured
     2026-12-09: 1.01-1.18 medium load, 0.64-0.74 idle, 0.66-0.73 under full-suite load; 1.47 = 1.18 x 1.25 headroom).
     Under medium load a 50% regression stays red (ratio ~1.8 > 1.47); on a fully idle box the ratio has
     0.64-0.74 headroom, so only a ~2.2x slowdown trips it there. Behaviour asserts unchanged. */
  await kase('long RTL+emoji title (50k chars)',(w,d,c)=>{c.innerHTML=card(1,longRtl)+card(2,longRtl+' minecraft')},
    d=>{const h=hidden(d);return h.length===1&&h[0].getAttribute('data-i')==='2'?'':'got hidden '+h.length},undefined,1.47);
  await kase('long RTL title in channel + links',(w,d,c)=>{c.innerHTML=`<${T} data-i="1"><a href="/watch?v=1"></a><ytm-badge-and-byline-renderer><span>${longRtl}</span></ytm-badge-and-byline-renderer></${T}>`},
    d=>hidden(d).length?'hid a card with no keyword':'');
  await kase('lone surrogates / odd chars',(w,d,c)=>{c.innerHTML=card(1,'calm \ud800 piano \udc00 \u0000 \u202e')+card(2,'minecraft \ud83d')},
    d=>{const h=hidden(d);return h.length===1&&h[0].getAttribute('data-i')==='2'?'':'got hidden '+h.length});
  await kase('cards removed while flushing',(w,d,c)=>{c.innerHTML=card(1,'minecraft')+card(2,'calm');const k=c.firstElementChild;w.setTimeout(()=>k.remove(),0);c.appendChild(d.createElement(T))},
    d=>'');
  await kase('script-ish attrs and huge attr',(w,d,c)=>{c.innerHTML=`<${T} data-i="1" class="${'x '.repeat(5000)}" aria-label="${'a'.repeat(100000)}"><h3 aria-label="${'b'.repeat(100000)} minecraft"></h3></${T}>`+card(2,'calm')},
    d=>'');
  process.exit(results.every(Boolean)?0:1);
})();

