/* Real channel-videos DOM (60 cards, @BlenderOfficial/videos, m.youtube.com 1.38): cold sweep time, and per-function time of the 120 ms batch
   (killAutoplay, filterComments, checkSearchPage, checkEmptyNotice, checkWatchPage, checkShortsPage) at 60 real cards and at ~500 (cards cloned).
   Usage: NODE_PATH=<jsdom> node tools/sweep-real-test.js [fixture.html.gz]   Fails if cold sweep at 500 cards >= 30 ms or any batch function >= 5 ms/call at 500. */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const CAL=require('./calib');CAL.log('sweep-real');
const fx=process.argv[2]||path.join(root,'tests/dom-regression/fixtures/channel-videos-real.html.gz');
const html=zlib.gunzipSync(fs.readFileSync(fx)).toString('utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const FUNCS=['killAutoplay','filterComments','checkSearchPage','checkEmptyNotice','checkWatchPage','checkShortsPage','hideMoreFromYouTube','scanNode','canary','scheduleFill','redirectShorts'];
let src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
for(const f of FUNCS){const re=new RegExp('function '+f+'\\(([^)]*)\\) \\{');if(!re.test(src)){console.log('FAIL function not found in injection.js: '+f);process.exit(1)}
  src=src.replace(re,(m,a)=>'function '+f+'('+a+'){var __s=performance.now();try{return '+f+'__o.apply(this,arguments)}finally{var T=window.__T=window.__T||{};var e=T["'+f+'"]=T["'+f+'"]||[0,0];e[0]+=performance.now()-__s;e[1]++}} function '+f+'__o('+a+') {');}
src=src.replace('scan: for (i = 0; i < hayNorm.length; i++) {','scan: for (i = 0; i < hayNorm.length; i++) { window.__W=(window.__W||0)+1;').replace('ytfStats.verif++;','ytfStats.verif++; window.__V=(window.__V||0)+1;');
if(!src.includes('window.__V')||!src.includes('window.__W')){console.log('FAIL injection.js hooks not found (scan loop / verif counter moved)');process.exit(1)}
const CONT=sel.containers.join(',');
const MAX_CHARS=2000,MAX_VERIF=0;   /* clean fixture sweep: chars 1585, verif 0, identical on every run (the cloned cards hit the text memo) */
async function run(target){
  const dom=new JSDOM(html,{url:'https://m.youtube.com/@BlenderOfficial/videos',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  const cards=[...d.querySelectorAll(CONT)];
  if(target>cards.length){const par=cards[0].parentNode;let i=0;while(d.querySelectorAll(CONT).length<target){const c=cards[i++%cards.length].cloneNode(true);c.querySelectorAll('a[href*="/watch?v="]').forEach(a=>a.setAttribute('href','/watch?v=c'+i));par.appendChild(c);}}
  const n=d.querySelectorAll(CONT).length;
  w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi','minecraft','fortnite','roblox'],showKeywords:[],showOnChannels:true})));
  await new Promise(x=>setTimeout(x,150));
  w.__T={};
  let t=process.hrtime.bigint();w.dispatchEvent(new w.Event('yt-page-data-updated'));const cold=Number(process.hrtime.bigint()-t)/1e6;
  const work={chars:w.__W||0,verif:w.__V||0};const sw=JSON.parse(JSON.stringify(w.__T));w.__T={};
  for(let k=0;k<5;k++){d.body.appendChild(d.createElement('i'));await new Promise(x=>setTimeout(x,200));}
  const per={};for(const f of Object.keys(w.__T)){const [ms,c]=w.__T[f];per[f]={ms_per_call:+(ms/c).toFixed(2),calls:c}}
  w.close();return {work,cards:n,cold_sweep_ms:+cold.toFixed(1),sweep_inner:Object.fromEntries(Object.entries(sw).map(([k,v])=>[k,+v[0].toFixed(1)])),batch:per};
}
(async()=>{
  let ok=true;
  for(const t of [60,500]){const r=await run(t);console.log(JSON.stringify(r));
    if(t===500){console.log('work chars='+r.work.chars+' verif='+r.work.verif+' (max chars '+MAX_CHARS+', verif '+MAX_VERIF+')');if(r.work.chars>MAX_CHARS||r.work.verif>MAX_VERIF){console.log('FAIL keyword work over bound (deterministic counter)');ok=false}
     if(r.cold_sweep_ms>=30*CAL.slow){console.log('FAIL cold sweep 500 >= '+(30*CAL.slow).toFixed(0)+'ms (30 x '+CAL.slow.toFixed(2)+')');ok=false}
      for(const [f,v] of Object.entries(r.batch))if(v.ms_per_call>=5*CAL.slow){console.log('FAIL batch '+f+' '+v.ms_per_call+' ms/call >= '+(5*CAL.slow).toFixed(1)+' (5 x '+CAL.slow.toFixed(2)+')');ok=false}}}
  console.log(ok?'PASS real-sweep fence':'(fence failed)');process.exit(ok?0:1);
})();
