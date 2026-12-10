// The /results hero card (ytm-universal-watch-card-renderer: "Lo-Fi Beats", a YouTube Mix with its own title/channel)
// must follow Show-only and Hide like any other result card. Real search.html.gz fixture, no synthetic markup.
const fs=require('fs'),zlib=require('zlib'),path=require('path');
function req(m){try{return require(m)}catch(e){return require(require('path').join(__dirname,'..','tests','dom-regression','node_modules',m))}}
const {JSDOM,VirtualConsole}=req('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const meta=JSON.parse(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/fixture-meta.json'),'utf8'));
const base=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/search.html.gz'))).toString().replace(/<script[\s\S]*?<\/script>/gi,'');
async function hero(cfg){
  const dom=new JSDOM(base,{url:meta.search.url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(S)).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:false},cfg))));
  await new Promise(r=>setTimeout(r,400));
  const u=dom.window.document.querySelector('ytm-universal-watch-card-renderer');
  return !!u.closest('.ytf-keyword-hidden');
}
(async()=>{
  let bad=0; const ok=(c,m)=>{console.log(c?'ok  ':'FAIL',m); if(!c)bad++};
  ok(await hero({showKeywords:['zzzzqq']})===true,'show-only: hero card without a matching word is hidden');
  ok(await hero({showKeywords:['lo-fi']})===false,'show-only: hero card whose title matches stays');
  ok(await hero({keywords:['lo-fi']})===true,'hide: hero card whose title has the keyword is hidden');
  ok(await hero({keywords:['zzzzqq']})===false,'hide: hero card stays when nothing matches');
  process.exit(bad?1:0);
})();
