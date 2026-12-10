
const fs=require('fs');const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const src0=fs.readFileSync(require('path').join(__dirname,'../main/assets/injection.js'),'utf8');
const BASE={hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[]};
async function run(cfg){
  const html=require('zlib').gunzipSync(fs.readFileSync(require('path').join(__dirname,'../../../tests/dom-regression/fixtures/m-search.html.gz'))).toString('utf8');
  const dom=new JSDOM(html,{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src0.replace('__YTF_SELECTORS__',JSON.stringify(JSON.parse(require('fs').readFileSync(require('path').join(__dirname,'../../..','filters','filters.json'),'utf8')).selectors)).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({},BASE,cfg))));
  await new Promise(r=>setTimeout(r,500));
  const d=dom.window.document;
  return [d.querySelectorAll('ytm-video-with-context-renderer').length,d.querySelectorAll('ytm-video-with-context-renderer.ytf-keyword-hidden').length];
}
(async()=>{
  const none=await run({}); const hide=await run({keywords:['lofi']});
  const show=await run({showKeywords:['lofi']});
  const showNo=await run({showKeywords:['zzzqqq']});
  const hch=await run({hideChannels:['zzzqqq']});
  console.log('none',none,'hideKw',hide,'show',show,'showNoMatch',showNo,'hideChanNoMatch',hch);
  const ok = none[1]===0 && hide[1]>0 && show[1]===none[0]-hide[1] && showNo[1]===none[0] && hch[1]===0;
  console.log(ok?'PASS topics DOM':'FAIL topics DOM'); process.exit(ok?0:1);
})();
