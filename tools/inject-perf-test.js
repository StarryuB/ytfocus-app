/* Per-capture cost of the page script in jsdom (numbers rank and compare; Chrome is faster). For each capture in tests/dom-regression/fixtures, REPS fresh loads
   (default 50, env REPS) under 3 flag sets: all off, defaults (Config() defaults from FilterConfig.kt), all on. Two timings per load, in ms:
   init = eval of injection.js on the parsed page (includes its first synchronous pass), sweep = one yt-page-data-updated dispatch afterwards.
   Reports median and p95 of init+sweep. Budget: median of init+sweep under 40 ms x calib (calib = this run's jsdom speed vs base, see tools/calib.js). Over budget -> prints the 3 costliest
   filters.json selectors on that page (querySelectorAll cost). Usage: NODE_PATH=<jsdom> node tools/inject-perf-test.js */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src0=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
/* work counters (deterministic, load-independent): characters walked by the keyword automaton and keyword verifications */
function hook(s){const o=s.replace('scan: for (i = 0; i < hayNorm.length; i++) {','scan: for (i = 0; i < hayNorm.length; i++) { window.__W=(window.__W||0)+1;').replace('ytfStats.verif++;','ytfStats.verif++; window.__V=(window.__V||0)+1;');
  if(!o.includes('window.__W')||!o.includes('window.__V')){console.log('FAIL injection.js hooks not found (scan loop / verif counter moved)');process.exit(1)}return o}
const src=hook(src0);
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const FLAGS=[...src0.match(/var FLAGS = \{([\s\S]*?)\};/)[1].matchAll(/(\w+):\s*'/g)].map(m=>m[1]);
const kt=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt'),'utf8');
const DEF={};for(const m of kt.matchAll(/val (hide\w+|disableAnnotations): Boolean = (true|false)/g))DEF[m[1]]=m[2]==='true';
/* Budget floor: CAL.slow below 3.4 is treated as 3.4. Insurance for SLOW environments, not what keeps this test green on a fast box: as of Dec 2026 the fixtures' init+sweep medians are ~2-20 ms on rig-a, far under even an unfloored budget (~43 ms at calib x1.1), so a 50% regression is not red here either way. The floor exists for slow/shared boxes, where the same fixtures measured 85-114 ms while calib drew near base (x1.1) and an unfloored budget collapsed to ~43 ms, failing when the box was merely slow, not regressed (RED Dec 9, lane inject-perf-slow-floor). Floor 3.4 = 109 ms (max quiet median then) x1.25 headroom / 40 ms base -> budget >=136 ms there; a 50% regression in that environment (~156-170 ms) still exceeds it. Loaded boxes (slow 3.5+) are unaffected. */
const CAL=require('./calib');CAL.log('inject-perf');const LIMIT=40*Math.max(CAL.slow,3.4),REPS=+process.env.REPS||50,DIR=path.join(root,'tests/dom-regression/fixtures');
const PAGES=[['home.html.gz','/'],['subscriptions.html.gz','/feed/subscriptions'],['shorts.html.gz','/shorts/abc'],['watch.html.gz','/watch?v=abc'],['watch-playlist-hydrated.html.gz','/watch?v=abc&list=PLx'],['search.html.gz','/results?search_query=x'],['m-search.html.gz','/results?search_query=x'],['channel.html.gz','/@chan'],['channel-shorts.html.gz','/@chan/shorts'],['channel-videos.html.gz','/@chan/videos'],['channel-videos-real.html.gz','/@chan/videos']];
const SETS={off:k=>false,defaults:k=>!!DEF[k],on:k=>true};
const BOUND=JSON.parse(fs.readFileSync(path.join(__dirname,'inject-perf-work.json'),'utf8'));   /* per fixture/flag set: max [chars, verif] over the REPS loads, measured on the clean script */
const vc=new VirtualConsole();
const q=(a,p)=>a[Math.min(a.length-1,Math.floor(a.length*p))];
const ms=h=>Number(process.hrtime.bigint()-h)/1e6;
async function one(html,url,setf){
  const dom=new JSDOM(html,{url:'https://m.youtube.com'+url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:vc});const w=dom.window;
  const cfg={keywords:['skibidi','minecraft','fortnite','roblox'],showKeywords:[],showOnChannels:true};for(const k of FLAGS)cfg[k]=setf(k);
  const code=src.replace('__YTF_SELECTORS__',JSON.stringify(fl.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg));
  let t=process.hrtime.bigint();let ee=null;try{w.eval(code)}catch(e){ee=e}const init=ms(t);if(ee){console.log('FAIL injection.js threw on eval: '+String(ee&&ee.message).slice(0,120));process.exit(1)}
  t=process.hrtime.bigint();w.dispatchEvent(new w.Event('yt-page-data-updated'));const sweep=ms(t);
  const W=w.__W||0,V=w.__V||0;w.close();return [init+sweep,W,V];
}
function costly(html,url){
  const w=new JSDOM(html,{url:'https://m.youtube.com'+url,virtualConsole:vc}).window;const out=[];
  for(const [g,arr] of Object.entries(fl.selectors))for(const s of arr){if(!s.trim())continue;const ts=[];for(let i=0;i<5;i++){const t=process.hrtime.bigint();try{w.document.querySelectorAll(s)}catch(e){}ts.push(ms(t))}ts.sort((a,b)=>a-b);out.push([ts[2],g+': '+s])}
  out.sort((a,b)=>b[0]-a[0]);return out.slice(0,3).map(x=>x[0].toFixed(2)+'ms '+x[1].slice(0,100));
}
(async()=>{
  let bad=0;
  if(process.argv[2]===undefined){ /* one child per page: jsdom windows are not fully freed, 50x3 loads of a large capture ran out of heap in one process */
    console.log('reps='+REPS+' (init+sweep ms, jsdom)');
    for(let i=0;i<PAGES.length;i++){const r=require('child_process').spawnSync(process.execPath,['--max-old-space-size=3072','--no-warnings',__filename,String(i)],{encoding:'utf8'});process.stdout.write(r.stdout||'');if(r.status!==0){bad++;if(r.stderr)console.log('child '+PAGES[i][0]+' failed: '+r.stderr.slice(0,200))}}
    console.log(bad?'FAILED (median over '+LIMIT+' ms or error)':'ALL PASS (all medians under '+LIMIT+' ms)');process.exit(bad?1:0);
  }
  for(const [f,url] of [PAGES[+process.argv[2]]]){
    const p=path.join(DIR,f);if(!fs.existsSync(p)){console.log('FAIL missing '+f);bad++;continue}
    const html=zlib.gunzipSync(fs.readFileSync(p)).toString();
    const row=[],wk=[];let over=false;
    for(const [n,sf] of Object.entries(SETS)){const a=[];let W=0,V=0;for(let i=0;i<REPS;i++){const r=await one(html,url,sf);a.push(r[0]);W=Math.max(W,r[1]);V=Math.max(V,r[2])}a.sort((x,y)=>x-y);const bk=f+'/'+n,bw=BOUND[bk];if(process.env.DUMP)console.log('WORK '+JSON.stringify(bk)+': ['+W+','+V+']');if(!bw||W>bw[0]||V>bw[1]||(bw[0]>0&&W===0)){over=true;bad++;wk.push(bk+(bw?' chars='+W+' (max '+bw[0]+(bw[0]>0&&W===0?', 0 means the script did no keyword work':'')+') verif='+V+' (max '+bw[1]+')':' no work bound recorded'))}const m=q(a,0.5);if(m>=LIMIT){over=true;bad++}row.push(n+' med '+m.toFixed(1)+' p95 '+q(a,0.95).toFixed(1))}
    console.log((over?'FAIL ':'PASS ')+f.padEnd(34)+row.join(' | '));
    if(wk.length)console.log('   FAIL keyword work over bound (deterministic counter): '+wk.join('; '));
    if(over&&!wk.length)console.log('   costliest selectors: '+costly(html,url).join('; '));
  }
  process.exit(bad?1:0);
})();
