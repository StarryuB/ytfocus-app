/* MutationObserver budget: a feed that scrolls for SECS seconds (default 60). Every 100 ms: 2 cards appended and one title text rewritten
   (YouTube recycles nodes); every 5 s a batch of 20 cards (continuation). Counts how often the page script runs its scan work and the CPU it costs
   over a control run with no script. Usage: NODE_PATH=<jsdom> node tools/mo-budget.js [secs] [inj|none] */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const SECS=+(process.argv[2]||60),MODE=process.argv[3]||'inj';
const card=i=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>calm piano lofi video number '+i+' relaxing study music</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span><span>'+(i*37)+' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
(async()=>{
  const dom=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,cnt={mo:0,raf:0,t16:0,t120:0,t400:0};
  if(MODE==='inj'){
    const OM=w.MutationObserver;w.MutationObserver=function(cb){return new OM(function(a,b){cnt.mo++;return cb(a,b)})};w.MutationObserver.prototype=OM.prototype;
    const raf=w.requestAnimationFrame.bind(w);w.requestAnimationFrame=f=>raf(function(t){cnt.raf++;return f(t)});
    const st=w.setTimeout.bind(w);w.setTimeout=(f,d,...a)=>st(function(){if(d===120)cnt.t120++;else if(d===400)cnt.t400++;else if(d===16)cnt.t16++;return f(...a)},d,...a);
    w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi','minecraft','fortnite','roblox'],showKeywords:[],showOnChannels:true})));
  }
  await new Promise(x=>setTimeout(x,100));
  const c=w.document.getElementById('c');let n=0;
  c.innerHTML=Array.from({length:60},(_,i)=>card(n++)).join('');
  const cpu0=process.cpuUsage(),t0=Date.now();let tick=0;
  await new Promise(done=>{const iv=setInterval(()=>{
    tick++;
    const batch=(tick%50===0)?20:2;
    c.insertAdjacentHTML('beforeend',Array.from({length:batch},()=>card(n++)).join(''));
    const h=c.querySelector('h3:not([data-x])');const idx=(tick*7)%Math.max(1,c.children.length);const t=c.children[idx]&&c.children[idx].querySelector('h3');if(t&&t.firstChild)t.firstChild.data='calm piano lofi video number '+tick+' relaxing study music';
    if(Date.now()-t0>=SECS*1000){clearInterval(iv);done();}
  },100)});
  const cpu=process.cpuUsage(cpu0),wall=(Date.now()-t0)/1000;
  const flush=cnt.raf+cnt.t16+cnt.t400;
  console.log(JSON.stringify({mode:MODE,secs:wall.toFixed(1),cards:n,cpu_ms:Math.round((cpu.user+cpu.system)/1000),cpu_pct:+(((cpu.user+cpu.system)/1000)/(wall*10)).toFixed(2),mo_callbacks:cnt.mo,mo_per_s:+(cnt.mo/wall).toFixed(1),rAF_flush:cnt.raf,flush400:cnt.t400,t120_batches:cnt.t120,t120_per_s:+(cnt.t120/wall).toFixed(1),flush_total_per_s:+(flush/wall).toFixed(1)}));
  /* fence (inj mode): at most one scan flush per mutation callback (10/s here) and the 120 ms batch no more often than every 200 ms */
  let bad=false;
  if(MODE==='inj'){const f=flush/wall,b=cnt.t120/wall;
    if(f>12){console.log('FAIL flush '+f.toFixed(1)+'/s > 12/s');bad=true}
    if(b>5.5){console.log('FAIL 120ms batch '+b.toFixed(1)+'/s > 5.5/s');bad=true}
    if(!bad)console.log('PASS flush '+f.toFixed(1)+'/s, batch '+b.toFixed(1)+'/s');}
  w.close();process.exit(bad?1:0);
})();
