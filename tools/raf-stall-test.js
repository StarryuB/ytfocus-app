const fs=require('fs');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(require('path').join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
(async()=>{
  /* hidden tab: requestAnimationFrame exists but its callback never runs */
  const dom=new JSDOM('<body><div id="l"></div></body>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only'});
  dom.window.requestAnimationFrame=function(cb){ return 1; }; /* stalled: never invokes cb */
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(JSON.parse(require('fs').readFileSync(require('path').join(__dirname,'..','filters','filters.json'),'utf8')).selectors)).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:['lofi']})));
  const d=dom.window.document, l=d.getElementById('l');
  const a=d.createElement('ytm-compact-video-renderer'); a.innerHTML='<h3>Lofi beats</h3>'; l.appendChild(a);
  const c=d.createElement('ytm-compact-video-renderer'); c.innerHTML='<h3>Kotlin</h3>'; l.appendChild(c);
  await new Promise(r=>setTimeout(r,700));
  const hid=x=>x.classList.contains('ytf-keyword-hidden');
  const ok=hid(a)&&!hid(c);
  console.log('stalled-rAF: blockedHidden',hid(a),'keepVisible',!hid(c));
  console.log(ok?'PASS raf-stall':'FAIL raf-stall');process.exit(ok?0:1);
})();
