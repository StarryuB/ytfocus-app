const fs=require('fs');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(require('path').join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
async function run(cfg){
  const html='<body><div><ytm-compact-radio-renderer id="r"><h3>50+ Radio • Lofi</h3></ytm-compact-radio-renderer><ytm-compact-video-renderer id="v"><h3>Kotlin tutorial</h3></ytm-compact-video-renderer></div></body>';
  const dom=new JSDOM(html,{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(JSON.parse(require('fs').readFileSync(require('path').join(__dirname,'..','filters','filters.json'),'utf8')).selectors)).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[]},cfg))));
  await new Promise(r=>setTimeout(r,400));
  const d=dom.window.document;
  return [d.getElementById('r').classList.contains('ytf-keyword-hidden'),d.getElementById('v').classList.contains('ytf-keyword-hidden')];
}
(async()=>{
  const a=await run({showKeywords:['kotlin']});
  const b=await run({keywords:['lofi']});
  console.log('showOnly radio,video hidden =',a,' hideKw lofi =',b);
  const ok=a[0]===true&&a[1]===false&&b[0]===true&&b[1]===false;
  console.log(ok?'PASS radio':'FAIL radio');process.exit(ok?0:1);
})();
