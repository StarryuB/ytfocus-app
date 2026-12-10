/* Worst cases for injection.js (jsdom). (1) 2000 keywords x 500 cards, mixed contains / =word / ^start and exclusions, cold and warm sweep; limit 50 ms (jsdom is slower than Chrome).
   (2) memory: 10000 simulated mutations (a card replaced per mutation, constant DOM size), heap after GC every 1000, script vs control without script. Fails when the script adds more than 8 MB between 2000 and 10000 mutations.
   Usage: NODE_PATH=<jsdom> node --expose-gc tools/worst-case-bench.js [mutations=10000] */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
if(!global.gc){console.log('run with node --expose-gc');process.exit(2)}
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const card=(i,t)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+(t||'calm piano lofi video number '+i+' relaxing study music for deep focus')+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span><span>'+(i*37)+' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const wait=ms=>new Promise(r=>setTimeout(r,ms));
function kws(n){const out=[];for(let i=0;i<n;i++){const w='zq'+i.toString(36)+'kw'+(i*7919%1000);out.push(i%3===0?w:i%3===1?'='+w:'^'+w+(i%9===1?' !other'+i:''))}return out}
async function sweep(nKw,nCards,reps){
  const cold=[],warm=[];
  for(let r=0;r<reps;r++){
    const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
    const w=dom.window;let t0=process.hrtime.bigint();
    w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kws(nKw),showKeywords:[],showOnChannels:true})));
    const init=Number(process.hrtime.bigint()-t0)/1e6;
    await wait(50);
    w.document.getElementById('c').innerHTML=Array.from({length:nCards},(_,i)=>card(i)).join('');
    const ev=()=>w.dispatchEvent(new w.Event('yt-page-data-updated'));
    let t=process.hrtime.bigint();ev();cold.push(Number(process.hrtime.bigint()-t)/1e6);
    await wait(30);t=process.hrtime.bigint();ev();warm.push(Number(process.hrtime.bigint()-t)/1e6);
    if(r===0)console.log('  script init with '+nKw+' keywords: '+init.toFixed(1)+' ms');
    w.close();
  }
  const med=a=>[...a].sort((x,y)=>x-y)[Math.floor(a.length/2)];
  return {cold:med(cold),warm:med(warm),coldMax:Math.max(...cold)};
}
async function mem(inject,N){
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document,c=d.getElementById('c');
  if(inject)w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi','minecraft','=fortnite','^roblox'],showKeywords:[],showOnChannels:true})));
  await wait(50);
  c.innerHTML=Array.from({length:200},(_,i)=>card(i)).join('');
  const pts=[];let n=200;
  for(let m=1;m<=N;m++){
    const k=m%200;const old=c.children[k];
    if(m%3===0){const h=old&&old.querySelector('h3');if(h)h.textContent=(m%7===0?'minecraft ':'calm ')+'rewritten '+m;}
    else{const nw=d.createElement('div');nw.innerHTML=card(n++,m%11===0?'skibidi toilet '+m:null);if(old)c.replaceChild(nw.firstChild,old);}
    if(m%50===0)await wait(20);
    if(m%1000===0){await wait(150);global.gc();global.gc();pts.push(Math.round(process.memoryUsage().heapUsed/1048576*10)/10)}
  }
  w.close();return pts;
}
(async()=>{
  let ok=true;
  const r=await sweep(2000,500,5);
  const pass=r.coldMax<50;ok=ok&&pass;
  console.log((pass?'PASS ':'FAIL ')+'2000 keywords x 500 cards: cold median '+r.cold.toFixed(1)+' ms (max '+r.coldMax.toFixed(1)+'), warm '+r.warm.toFixed(1)+' ms (limit 50)');
  const N=+(process.argv[2]||10000);
  const ctl=await mem(false,N);const inj=await mem(true,N);
  console.log('heap MB after GC every 1000 mutations, control (no script): '+ctl.join(' '));
  console.log('heap MB after GC every 1000 mutations, with script:         '+inj.join(' '));
  const growth=(a)=>a[a.length-1]-a[1];const g=growth(inj)-growth(ctl);
  const pass2=g<8;ok=ok&&pass2;
  console.log((pass2?'PASS ':'FAIL ')+'script-attributable heap growth from 2000 to '+N+' mutations: '+g.toFixed(1)+' MB (limit 8)');
  process.exit(ok?0:1);
})();
