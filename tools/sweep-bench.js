/* Time of one injection.js sweep (cold: N new cards; warm: same cards again) for 0/4/200 keywords and 200/2000 cards.
   jsdom is slower than Chrome: the numbers rank and compare, they are not phone numbers. Usage: node tools/sweep-bench.js [out.json] [reps] */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const WORDS=['skibidi','minecraft','fortnite','roblox','mrbeast','asmr','unboxing','prank','shorts','tiktok'];
const kws=n=>Array.from({length:n},(_,i)=>i<WORDS.length?WORDS[i]:'zzword'+i).slice(0,n);
const pct=(a,p)=>{const s=[...a].sort((x,y)=>x-y);return s[Math.min(s.length-1,Math.floor(p*s.length))]};
function card(i){return '<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>calm piano lofi video number '+i+' relaxing study music</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span><span>'+(i*37)+' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>'}
async function run(nKw,nCards,reps){
  const cold=[],warm=[];
  for(let r=0;r<reps;r++){
    const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
    const w=dom.window;
    w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kws(nKw),showKeywords:[],showOnChannels:true})));
    await new Promise(x=>setTimeout(x,50));
    w.document.getElementById('c').innerHTML=Array.from({length:nCards},(_,i)=>card(i)).join('');
    const ev=()=>w.dispatchEvent(new w.Event('yt-page-data-updated'));
    let t=process.hrtime.bigint();ev();cold.push(Number(process.hrtime.bigint()-t)/1e6);
    await new Promise(x=>setTimeout(x,30));
    t=process.hrtime.bigint();ev();warm.push(Number(process.hrtime.bigint()-t)/1e6);
    w.close();
  }
  return {keywords:nKw,cards:nCards,cold_p50:+pct(cold,.5).toFixed(1),cold_p95:+pct(cold,.95).toFixed(1),warm_p50:+pct(warm,.5).toFixed(1),warm_p95:+pct(warm,.95).toFixed(1)};
}
(async()=>{
  const reps=+(process.argv[3]||7),out=[];
  for(const c of [200,500,2000])for(const k of [0,4,200]){const r=await run(k,c,c===2000?Math.min(reps,5):reps);out.push(r);console.log(JSON.stringify(r))}
  if(process.argv[2])fs.writeFileSync(process.argv[2],JSON.stringify(out,null,1));
})();
