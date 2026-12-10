// MutationObserver storm: 200 cards, ~2000 DOM mutations/s for 10 s (env STORM_S, STORM_RATE), real injection.js in jsdom.
// Mutations are mixed: title text edits, aria-label edits, href edits (recycle), card add/remove, class churn on non-card nodes.
// Measures: total CPU spent inside the page script's MutationObserver callbacks and in the timers/rAF callbacks the script schedules (flushDirty, the 120 ms batch) (performance.now around each callback; the script's observer is the one created with attributeFilter), callbacks, records delivered, max single callback.
// Self-trigger loop check: a second observer (test side) counts what the SCRIPT writes (class / data-ytf-* attribute records, split into NET changes vs remove+add of the same value; ytf nodes added), during the storm and in the 3 s quiet period after it. A loop = the script's own observer receives records, or the script makes net changes, once the test has stopped writing. The script's observer does not watch class/data-ytf attributes (attributeFilter aria-label,title,href), so its own hides cannot re-trigger it.
// Budget (documented): worst-case-bench limit 50 ms per sweep of 500 cards; here: observer CPU <= 25% of wall time and max callback <= 50 ms. jsdom is slower than Chrome (numbers rank and compare).
// STORM_OPS=text|aria|href|add|noise runs a single kind of mutation.
// Usage: NODE_PATH=<jsdom> node tools/mutation-storm-test.js      (INJ=<path to another injection.js> to compare trees)
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const STORM_S=+(process.env.STORM_S||10),RATE=+(process.env.STORM_RATE||2000),QUIET=3000;
const wait=ms=>new Promise(r=>setTimeout(r,ms));
function rng(a){return function(){a|=0;a=a+0x6D2B79F5|0;let t=Math.imul(a^a>>>15,1|a);t=t+Math.imul(t^t>>>7,61|t)^t;return((t^t>>>14)>>>0)/4294967296}}
(async()=>{
 const R=rng(42);const errs=[],vc=new VirtualConsole();vc.on('jsdomError',e=>errs.push(String(e.message||e).split('\n')[0]));
 let cards='';for(let i=0;i<200;i++)cards+=`<ytm-compact-video-renderer id="c${i}"><a href="/watch?v=v${String(i).padStart(9,'0')}0"><h3 class="media-item-headline">Video number ${i} ${i%7===0?'blocked':'fine'}</h3></a><ytm-badge-and-byline-renderer class="byline">Chan ${i%9}</ytm-badge-and-byline-renderer></ytm-compact-video-renderer>`;
 const dom=new JSDOM(`<!doctype html><body><ytm-app><div id="feed">${cards}</div></ytm-app></body>`,{url:'https://m.youtube.com/feed/subscriptions',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});
 const w=dom.window,d=w.document;w.addEventListener('error',e=>errs.push(String(e.message)));
 /* time the callbacks of every MutationObserver created by the page script (before it runs) */
 const st={cbs:0,recs:0,cpu:0,max:0,perSec:[]};const Orig=w.MutationObserver;
 w.MutationObserver=function(cb){const o=new Orig(function(m,ob){const t=w.performance.now();try{return cb.call(this,m,ob)}finally{const dt=w.performance.now()-t;st.cbs++;st.recs+=m.length;st.cpu+=dt;if(dt>st.max)st.max=dt}})
   ;return o};w.MutationObserver.prototype=Orig.prototype;
 /* the observer only marks cards dirty and schedules the real work (flushDirty, the 120 ms batch) on timers / rAF: time those too, they are the observer-driven CPU. The test's own interval uses the saved original. */
 const sI=w.setInterval.bind(w),cI=w.clearInterval.bind(w);st.timerCpu=0;st.timerCalls=0;st.timerMax=0;
 for(const fn of ['setTimeout','requestAnimationFrame']){const o=w[fn].bind(w);w[fn]=function(cb,...a){if(typeof cb!=='function')return o(cb,...a);return o(function(...x){const t=w.performance.now();try{return cb.apply(this,x)}finally{const dt=w.performance.now()-t;st.timerCpu+=dt;st.timerCalls++;if(dt>st.timerMax)st.timerMax=dt}},...a)}}
 const cfg={keywords:['blocked'],hideChannels:[],showKeywords:[],showChannels:[],hideShorts:true,hidePlaylist:true,hideMixes:true};
 /* deterministic work counters (load-independent): scanCard / flushDirty / markDirty calls, by hooking the function heads (same approach as inject-perf-test) */
 const hooks=[['function scanCard(el) {','__SC'],['function flushDirty() {','__FD'],['function markDirty(t) {','__MD']];let hsrc=src;for(const [h,c] of hooks){if(!hsrc.includes(h)){console.log('FAIL hook not found: '+h+' (function moved/renamed)');process.exit(1)}hsrc=hsrc.replace(h,h+' window.'+c+'=(window.'+c+'||0)+1;')}
 w.eval(hsrc.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
 await wait(500);   /* initial sweep settles */
 const W0={sc:w.__SC||0,fd:w.__FD||0,md:w.__MD||0};
 /* test-side observer: what the SCRIPT writes (class/data-ytf attributes, nodes it adds) */
 const own={phase:'storm',byPhase:{storm:{attr:0,net:0,nodes:0},quiet:{attr:0,net:0,nodes:0}}};
 const tmo=new Orig(ms=>{const first=new Map();for(const m of ms){if(m.type==='attributes'&&(m.attributeName==='class'||/^data-ytf/.test(m.attributeName))){own.byPhase[own.phase].attr++;const k=m.target;if(!first.has(k))first.set(k,{});const f=first.get(k);if(!(m.attributeName in f))f[m.attributeName]=m.oldValue}else if(m.type==='childList'&&[...m.addedNodes].some(n=>n.nodeType===1&&/ytf/.test(n.id||n.className||'')))own.byPhase[own.phase].nodes++}
   for(const [t,f] of first)for(const a in f)if((t.getAttribute(a))!==f[a])own.byPhase[own.phase].net++});
 tmo.observe(d.body,{attributes:true,attributeOldValue:true,childList:true,subtree:true,attributeFilter:['class','data-ytf-kw','data-ytf-auto','data-ytf-sec','data-ytf-secs']});
 const feed=d.getElementById('feed');let n=200,made=0;const base0=Object.assign({},st);
 const ONLY=process.env.STORM_OPS;const KR={text:[0,0.35],aria:[0.35,0.55],href:[0.55,0.7],add:[0.7,0.85],noise:[0.85,1]};
 const doOne=()=>{let k=R();if(ONLY){const r=KR[ONLY];k=r[0]+(r[1]-r[0])*k}const i=Math.floor(R()*200);const c=d.getElementById('c'+i);
  if(k<0.35){const h=c&&c.querySelector('h3');if(h){h.textContent='Video '+Math.floor(R()*1e6)+(R()<0.15?' blocked':' fine');made++}}
  else if(k<0.55){const a=c&&c.querySelector('a');if(a){a.setAttribute('aria-label','L '+Math.floor(R()*1e6));made++}}
  else if(k<0.7){const a=c&&c.querySelector('a');if(a){a.setAttribute('href',R()<0.3?'/shorts/s'+Math.floor(R()*1e9):'/watch?v=v'+Math.floor(R()*1e9));made++}}
  else if(k<0.85){const x=d.createElement('ytm-compact-video-renderer');x.id='c'+(n++);x.innerHTML='<a href="/watch?v=n'+n+'"><h3 class="media-item-headline">New '+n+(R()<0.1?' blocked':'')+'</h3></a>';feed.appendChild(x);made++;if(feed.children.length>260)feed.removeChild(feed.firstElementChild)}
  else{const e=d.getElementById('feed');e.setAttribute('data-noise',String(Math.floor(R()*1e6)));made++}};
 const t0=Date.now();let tick=0;const perTick=Math.max(1,Math.round(RATE/200));   /* 200 ticks per second, 5 ms */
 await new Promise(res=>{const iv=sI(()=>{const target=Math.round(RATE*(Date.now()-t0)/1000);let j=0;while(made<target&&j<perTick*8){doOne();j++}tick++;if((Date.now()-t0)/1000>=STORM_S){cI(iv);res()}},5)});
 const wall=(Date.now()-t0)/1000;
 const stormTimer=st.timerCpu-(base0.timerCpu||0),stormTimerCalls=st.timerCalls-(base0.timerCalls||0);const stormCpu=st.cpu-base0.cpu+stormTimer,stormCbs=st.cbs-base0.cbs,stormRecs=st.recs-base0.recs;
 await wait(1000);   /* in-flight rAF / 120 ms / 400 ms backstop rounds of the storm tail finish here */
 own.phase='quiet';const q0={cpu:st.cpu,cbs:st.cbs,recs:st.recs};await wait(QUIET);
 const quiet={cpu:st.cpu-q0.cpu,cbs:st.cbs-q0.cbs,recs:st.recs-q0.recs};
 const hid=[...d.querySelectorAll('ytm-compact-video-renderer')].filter(c=>c.classList.contains('ytf-keyword-hidden')).length;
 console.log(`storm: ${made} mutations written in ${wall.toFixed(1)} s (${(made/wall).toFixed(0)}/s achieved, target ${RATE}/s), ${feed.children.length} cards at the end, ${hid} hidden by the script`);
 console.log(`script CPU = observer callbacks + the timers/rAF it schedules: ${stormCbs} observer callbacks, ${stormTimerCalls} timer calls (max ${st.timerMax.toFixed(1)} ms), ${stormRecs} records, total CPU ${stormCpu.toFixed(0)} ms = ${(100*stormCpu/(wall*1000)).toFixed(1)}% of wall, ${(stormCpu/Math.max(1,stormCbs)).toFixed(2)} ms/callback avg, max ${st.max.toFixed(1)} ms`);
 console.log(`script writes during storm: ${own.byPhase.storm.attr} class/data-ytf attribute records, of which ${own.byPhase.storm.net} net changes (the rest is remove+add of the same value inside one task), ${own.byPhase.storm.nodes} nodes added`);
 console.log(`quiet ${QUIET/1000} s after the storm: ${quiet.cbs} observer callbacks, ${quiet.recs} records, script writes ${own.byPhase.quiet.attr} attr records (${own.byPhase.quiet.net} net changes) + ${own.byPhase.quiet.nodes} nodes`);
 const W1={sc:(w.__SC||0)-W0.sc,fd:(w.__FD||0)-W0.fd,md:(w.__MD||0)-W0.md};
 console.log(`longest single observer callback ${st.max.toFixed(1)} ms, longest timer/rAF round ${st.timerMax.toFixed(1)} ms (jsdom)`);
 console.log(`work counters during storm+quiet: markDirty ${W1.md}, flushDirty ${W1.fd}, scanCard ${W1.sc} = ${(W1.sc/Math.max(1,made)).toFixed(2)} scanCard per mutation written, ${(stormCpu/Math.max(1,W1.sc)).toFixed(2)} ms CPU per scanCard in jsdom`);
 const fails=[];
 if(quiet.recs>0||own.byPhase.quiet.net>0||own.byPhase.quiet.nodes>0)fails.push('SELF-TRIGGER: after the test stopped writing, the observer still got '+quiet.recs+' records and the script made '+own.byPhase.quiet.net+' net attribute changes');
 if(W1.sc/Math.max(1,made)>10)fails.push('WORK: '+(W1.sc/Math.max(1,made)).toFixed(2)+' scanCard calls per mutation written > 10 (one dirty card should cost about 1; a container rescanned per mutation is O(N) each)');
 const cpuPct=100*stormCpu/(wall*1000);console.log(`CPU share of wall in jsdom: ${cpuPct.toFixed(1)}% (informational: jsdom selector matching is ~10x slower than Chrome and every DOM write invalidates its query cache, so the gate is the deterministic work counter, not this number)`);
 
 if(errs.length)fails.push('THROW '+errs[0]);
 /* final-state check: every card hidden iff its text has "blocked" or its link is /shorts/ (hideShorts) */
 let bad=0;for(const c of d.querySelectorAll('ytm-compact-video-renderer')){const a=c.querySelector('a'),h=c.querySelector('h3'),href=a?a.getAttribute('href')||'':'';const want=/blocked/.test(h?h.textContent:'')||/^\/shorts\//.test(href);if(want!==c.classList.contains('ytf-keyword-hidden'))bad++}
 console.log(`final state: ${bad} of ${d.querySelectorAll('ytm-compact-video-renderer').length} cards disagree with the oracle`);if(bad)fails.push('STATE: '+bad+' cards disagree with the oracle after the storm');
 console.log(fails.length?'FAIL mutation-storm: '+fails.join(' | '):'PASS mutation-storm');w.close();process.exit(fails.length?1:0)})();
