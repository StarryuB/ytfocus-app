/* Scroll continuation: 20 batches of 20 cards (every 5th matches keyword 1) appended to a page that already has 20 judged cards. STAND-IN: jsdom on node, not Chrome, not a phone.
   Per matching card: hide latency = time from the insertAdjacentHTML call that added it to the moment its class change is delivered to a MutationObserver of this bench (a microtask after the change).
   "Visible at a frame": the bench runs a 60 Hz rAF loop in the window; from each rAF callback it schedules setTimeout(0), which runs after every rAF callback of that frame (stand-in for the paint).
   A matching card that is connected and not hidden at such a check counts as visible for that frame. Counts cards that were visible at least once, and the most frames one card was visible.
   jsdom's rAF is a 16 ms timer, not a display; a real device paints on vsync.
   Usage: NODE_PATH=<jsdom> node tools/scroll-continuation-bench.js <git-rev> [pages=home,search,watch] [keywords=200,2000] [reps=5] [gap_ms=300] */
const cp=require('child_process'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');const rev=process.argv[2];
if(!rev){console.log('usage: node tools/scroll-continuation-bench.js <git-rev> [pages] [keywords] [reps] [gap_ms]');process.exit(2)}
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',sha+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
const src=get('app/src/main/assets/injection.js'),sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const pages=(process.argv[3]||'home,search,watch').split(','),kwl=(process.argv[4]||'200,2000').split(',').map(Number),REPS=+(process.argv[5]||5),GAP=+(process.argv[6]||300);
const URLS={home:'https://m.youtube.com/',search:'https://m.youtube.com/results?search_query=x',watch:'https://m.youtube.com/watch?v=abc123'};
const WORDS=['skibidi','minecraft','fortnite','roblox','mrbeast','asmr','unboxing','prank','shorts','tiktok'];
const kws=n=>Array.from({length:n},(_,i)=>i<WORDS.length?WORDS[i]:'zzword'+i).slice(0,n);
const card=(i,m)=>'<ytm-video-with-context-renderer data-i="'+i+'"><a href="/watch?v=v'+i+'"><h3>'+(m?'skibidi toilet ':'calm piano lofi ')+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const ns=()=>Number(process.hrtime.bigint())/1e6,sleep=ms=>new Promise(r=>setTimeout(r,ms));
const pct=(a,p)=>{if(!a.length)return null;const s=[...a].sort((x,y)=>x-y);return +s[Math.min(s.length-1,Math.floor(p*s.length))].toFixed(1)};
(async()=>{
  let totalFlash=0;
  console.log('tree '+sha+' reps '+REPS+' gap '+GAP+' ms');
  for(const page of pages)for(const nk of kwl){
    const lat=[],vis=[],maxf=[];let notHidden=0,overHidden=0,total=0,visTotal=0;
    for(let r=0;r<REPS;r++){
      const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:URLS[page],runScripts:'outside-only',pretendToBeVisual:true});const w=dom.window;
      const c=w.document.getElementById('c');
      w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:kws(nk),showKeywords:[],showOnChannels:true})));
      await sleep(50);
      c.innerHTML=Array.from({length:20},(_,i)=>card(i,i%5===0)).join('');await sleep(600);   /* first screen, judged */
      const added=new Map(),hiddenAt=new Map(),frames=new Map();let run=true;
      const mo=new w.MutationObserver(recs=>{const t=ns();for(const m of recs){const el=m.target;if(el.dataset&&el.dataset.i!==undefined&&el.classList.contains('ytf-keyword-hidden')&&!hiddenAt.has(el.dataset.i))hiddenAt.set(el.dataset.i,t)}});
      mo.observe(c,{subtree:true,attributes:true,attributeFilter:['class']});
      const loop=()=>{if(!run)return;w.requestAnimationFrame(()=>{const ft=ns();setTimeout(()=>{for(const [id,el] of added){if(id[0]!=='n'&&el.__t<=ft&&el.isConnected&&!el.classList.contains('ytf-keyword-hidden')&&!hiddenAt.has(id))frames.set(id,(frames.get(id)||0)+1)}},0);loop()})};
      loop();
      for(let b=0;b<20;b++){
        const base=100+b*20;const html=Array.from({length:20},(_,i)=>card(base+i,i%5===0)).join('');
        const t=ns();c.insertAdjacentHTML('beforeend',html);
        for(let i=0;i<20;i++){const id=String(base+i);const el=c.querySelector('[data-i="'+id+'"]');if(i%5===0){added.set(id,el);added.get(id).__t=t}else added.set('n'+id,el)}
        await sleep(GAP);
      }
      await sleep(600);run=false;
      for(const [id,el] of added){if(id[0]==='n'){if(el.classList.contains('ytf-keyword-hidden'))overHidden++;continue}
        total++;if(hiddenAt.has(id))lat.push(hiddenAt.get(id)-el.__t);else notHidden++;const f=frames.get(id)||0;maxf.push(f);if(f>0)visTotal++;vis.push(f)}
      w.close();
    }
    totalFlash+=visTotal;if(visTotal)console.log('FAIL flash: '+visTotal+' matching cards visible at a frame ('+page+', '+nk+' kw)');
    console.log(JSON.stringify({page,keywords:nk,batches:20,cards_per_batch:20,reps:REPS,matching_cards:total,not_hidden_at_end:notHidden,non_matching_hidden:overHidden,
      hide_latency_ms_p50:pct(lat,.5),hide_latency_ms_p95:pct(lat,.95),hide_latency_ms_max:pct(lat,1),
      cards_visible_at_a_frame:visTotal,share_visible_at_a_frame:+(visTotal/total).toFixed(3),frames_visible_max:Math.max(0,...maxf),frames_visible_p95:pct(vis,.95)}));
  }
  process.exit(totalFlash?1:0);
})();
