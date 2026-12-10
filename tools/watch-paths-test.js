/* /watch served under other paths: m.youtube.com/live/ID and /v/ID return the watch page in place (HTTP 200, no redirect,
   canonical = /watch?v=ID; checked with curl 2026-12-07). The watch-page block must apply there too, so the same video cannot be
   opened around a hide keyword / hide channel / Show-only topic. Real mix /watch DOM as page body. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const raw=fs.readFileSync(path.join(root,'tools/fixtures/watch-mix-dom.html'),'utf8').replace(/ ytf-keyword-hidden/g,'');
async function blocked(p,cfg){
  const dom=new JSDOM(raw,{url:'https://m.youtube.com'+p,runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({showOnChannels:true,hideShorts:false},cfg))));
  await new Promise(r=>setTimeout(r,600));
  return dom.window.document.documentElement.classList.contains('ytf-blocked');
}
let bad=0;const ck=(n,ok)=>{console.log((ok?'PASS ':'FAIL ')+n);if(!ok)bad++};
(async()=>{
  for(const p of ['/watch?v=xVf4Zk8CBj0','/live/xVf4Zk8CBj0','/v/xVf4Zk8CBj0']){
    ck(p+' keyword in title -> blocked',await blocked(p,{keywords:['lo-fi']}));
    ck(p+' hide channel -> blocked',await blocked(p,{hideChannels:['Lee']}));
    ck(p+' Show-only off-topic -> blocked',await blocked(p,{showKeywords:['kotlin']}));
    ck(p+' no filters -> open',!await blocked(p,{}));
  }
  ck('/results is not a watch page',!await blocked('/results?search_query=x',{keywords:['lo-fi']}));
  process.exit(bad?1:0);
})();
