const fs=require('fs');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(require('path').join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
async function run(path,cfg){
  const dom=new JSDOM('<body><div id="l"><ytm-compact-video-renderer id="a"><h3>Kotlin tutorial</h3></ytm-compact-video-renderer><ytm-compact-video-renderer id="b"><h3>Cooking pho</h3></ytm-compact-video-renderer></div></body>',{url:'https://m.youtube.com'+path,runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(require('../filters/filters.json').selectors)).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:['kotlin']},cfg))));
  await new Promise(r=>setTimeout(r,300));
  const d=dom.window.document, h=id=>d.getElementById(id).classList.contains('ytf-keyword-hidden');
  return [h('a'),h('b')];
}
(async()=>{
  const ch=await run('/@GoogleDevelopers/videos',{});
  const chOn=await run('/@GoogleDevelopers/videos',{showOnChannels:true});
  const search=await run('/results?search_query=x',{});
  console.log('channel(default)',ch,'channel(on)',chOn,'search',search);
  const ok=!ch[0]&&!ch[1]&&!chOn[0]&&chOn[1]&&!search[0]&&search[1];
  console.log(ok?'PASS channel':'FAIL channel');process.exit(ok?0:1);
})();
