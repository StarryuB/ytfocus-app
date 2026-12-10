const fs=require('fs');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(require('path').join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
// One scenario run in a fresh JSDOM -> {behav, ms}. behav: the keyword filter hides a card whose title is
// present, hides it when the title arrives late, and keeps an unrelated card. ms: wall time of one rAF + 30ms
// setTimeout; on a loaded shared box that alone can exceed 100 ms, so only the timing assert retries.
function attempt(){
  return new Promise(res=>{
    const dom=new JSDOM('<body><div id="l"></div></body>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
    dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(JSON.parse(fs.readFileSync(require('path').join(__dirname,'..','filters','filters.json'),'utf8')).selectors)).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:['lofi']})));
    const d=dom.window.document, l=d.getElementById('l');
    // 1) card added with title present
    const a=d.createElement('ytm-compact-video-renderer'); a.innerHTML='<h3>Lofi beats</h3>'; l.appendChild(a);
    // 2) card added empty, title arrives later
    const b=d.createElement('ytm-compact-video-renderer'); l.appendChild(b);
    setTimeout(()=>{
      const h=d.createElement('h3'); h.textContent='Chill lofi mix'; b.appendChild(h);
      // 3) card that should stay
      const c=d.createElement('ytm-compact-video-renderer'); c.innerHTML='<h3>Kotlin</h3>'; l.appendChild(c);
      const t0=Date.now();
      dom.window.requestAnimationFrame(()=>setTimeout(()=>{
        const hid=x=>x.classList.contains('ytf-keyword-hidden');
        console.log('withTitle',hid(a),'lateTitle',hid(b),'keep',hid(c),'ms',Date.now()-t0);
        res({behav:hid(a)&&hid(b)&&!hid(c),ms:Date.now()-t0});
      },30));
    },5);
  });
}
(async()=>{
  for(let i=1;i<=3;i++){
    const r=await attempt();
    if(!r.behav){console.log('FAIL raf (behaviour wrong; deterministic, not retried)');process.exit(1)}
    if(r.ms<100){console.log('PASS raf');process.exit(0)}
    console.log('timing attempt '+i+' over 100 ms (loaded box); retrying');
  }
  console.log('FAIL raf (timing over 100 ms in 3 attempts)');process.exit(1);
})();
