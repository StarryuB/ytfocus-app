/* VPN started without MainActivity: selectors may be "{}" or have an empty group. injection.js must never die before the keyword scan. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const real=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const cfg=JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:['lofi'],showKeywords:[],showOnChannels:true});
async function run(name,sel,expectHidden){
  const dom=new JSDOM('<body><ytm-compact-video-renderer id="c0"><h3>lofi beats</h3></ytm-compact-video-renderer><ytm-compact-video-renderer id="c1"><h3>kotlin course</h3></ytm-compact-video-renderer></body>',{url:'https://m.youtube.com/watch?v=x',runScripts:'outside-only',pretendToBeVisual:true});
  const errs=[];dom.window.addEventListener('error',e=>errs.push(e.message));
  let thrown=null;try{dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',cfg));}catch(e){thrown=e.message}
  await new Promise(r=>setTimeout(r,500));
  const h=dom.window.document.getElementById('c0').classList.contains('ytf-keyword-hidden');
  const ok=!thrown&&errs.length===0&&(!expectHidden||h);
  console.log((ok?'PASS ':'FAIL ')+name,'thrown='+thrown,'errs='+errs.length,'hidden='+h);return ok;
}
(async()=>{
  const r=[];
  r.push(await run('empty {}',{},false));
  const partial=Object.assign({},real,{searchResults:[],guideTitle:[''],autonav:[]});
  r.push(await run('empty groups + real rest',partial,true));
  r.push(await run('real selectors',real,true));
  process.exit(r.every(Boolean)?0:1);
})();
