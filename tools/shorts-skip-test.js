/* Blocked Short with a reel "next" button is skipped (button pressed, player hidden), not replaced by the unavailable page. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const ov=fs.readFileSync(path.join(__dirname,'fixtures','shorts-overlay.html'),'utf8');
(async()=>{let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
 for(const withBtn of [true,false]){
  const dom=new JSDOM('<head><title>YouTube</title></head><body><shorts-page>'+ov+(withBtn?'<button aria-label="Next video" id="nx"></button>':'')+'</shorts-page></body>',{url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
  let clicks=0; const nx=dom.window.document.getElementById('nx'); if(nx) nx.addEventListener('click',()=>{clicks++;dom.window.history.pushState({}, '', '/shorts/NEXTSHORT01');});
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,keywords:['frenchie'],showKeywords:[],showOnChannels:true})));
  await new Promise(r=>setTimeout(r,withBtn?700:1900));
  const d=dom.window.document, unavailable=/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(d.title);
  if(withBtn){ chk(clicks===1,'next pressed once, got '+clicks); chk(!unavailable,'no unavailable page when next exists'); chk(d.documentElement.classList.contains('ytf-skipping')||dom.window.location.pathname!=='/shorts/y_MTloyXmKc','player hidden or navigated'); }
  else chk(unavailable,'no next button: unavailable page stays');
 }
 console.log(bad?'FAIL shorts-skip '+bad:'PASS shorts-skip');process.exit(bad?1:0);})();
