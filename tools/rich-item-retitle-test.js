// RED/GREEN: real channel-grid card <ytm-rich-item-renderer><ytm-compact-video-renderer> (fixture channel-videos-real). YouTube rewrites the title of the recycled card in place; the OUTER rich-item must be re-judged, not only the innermost container.
// Usage: NODE_PATH=<jsdom> node tools/rich-item-retitle-test.js   (INJ=<injection.js>)
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');const src=fs.readFileSync(process.env.INJ||path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const h=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos-real.html.gz'))).toString();
const card=new JSDOM(h).window.document.querySelector('ytm-rich-item-renderer').outerHTML;
const w8=ms=>new Promise(r=>setTimeout(r,ms));let bad=0;
async function run(kw,startTitle,newTitle,wantBefore,wantAfter){
  const dom=new JSDOM('<!doctype html><body><div id=a>'+card+'</div></body>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;const c=d.querySelector('ytm-rich-item-renderer');const sp=c.querySelector('h4 span');
  sp.firstChild.data=startTitle;sp.setAttribute('aria-label',startTitle);
  const cfg={keywords:[kw],hideChannels:[],showKeywords:[],showChannels:[],showOnChannels:true,hideShorts:false,hidePlaylist:false};
  w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));await w8(300);
  const a=c.classList.contains('ytf-keyword-hidden');sp.firstChild.data=newTitle;sp.setAttribute('aria-label',newTitle);await w8(700);
  const b=c.classList.contains('ytf-keyword-hidden');w.close();
  const ok=a===wantBefore&&b===wantAfter;if(!ok)bad++;console.log((ok?'ok  ':'FAIL')+' "'+startTitle+'" -> "'+newTitle+'" kw='+kw+': hidden before='+a+' (want '+wantBefore+') after='+b+' (want '+wantAfter+')');
}
(async()=>{await run('blender','Blender tips','Plain cooking video',true,false);await run('blender','Plain cooking video','Blender tips',false,true);await run('blender','Blender tips','Blender again',true,true);
console.log(bad?'FAIL rich-item-retitle: '+bad:'PASS rich-item-retitle');process.exit(bad?1:0)})();
