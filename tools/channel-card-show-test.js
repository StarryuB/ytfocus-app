// Search results can contain a channel card (ytm-compact-channel-renderer, real markup from channel.html.gz).
// Show-only must hide it unless it matches; Hide must hide it when its name matches.
const fs=require('fs'),zlib=require('zlib'),path=require('path');
const root=path.join(__dirname,'..');
function req(m){try{return require(m)}catch(e){return require(require('path').join(__dirname,'..','tests','dom-regression','node_modules',m))}}
const {JSDOM,VirtualConsole}=req('jsdom');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors;
const meta=JSON.parse(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/fixture-meta.json'),'utf8'));
const base=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/search.html.gz'))).toString().replace(/<script[\s\S]*?<\/script>/gi,'');
const card=n=>`<ytm-compact-channel-renderer class="YtmCompactChannelRendererHost item" id="ch-${n.replace(/\W/g,'')}"><div class="YtmCompactMediaItemHost" data-has-subscribe-button=""><a href="/@x" class="YtmCompactMediaItemImage" aria-hidden="true"></a><div class="YtmCompactMediaItemMetadata"><a href="/@x" class="YtmCompactMediaItemMetadataContent"><h4 class="YtmCompactMediaItemHeadline"><span role="text">${n}</span></h4><div class="YtmCompactMediaItemSubhead"><div class="YtmCompactMediaItemByline"><span role="text">@handle</span></div><div class="YtmCompactMediaItemByline"><span role="text">485 subscribers</span></div></div></a></div></div></ytm-compact-channel-renderer>`;
async function run(cfg){
  const html=base.replace(/<body[^>]*>/i,m=>m+card('Denis Kitchen')+card('Python Programming Channel'));
  const dom=new JSDOM(html,{url:meta.search.url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(S)).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:false},cfg))));
  await new Promise(r=>setTimeout(r,400));
  const d=dom.window.document, hid=id=>d.getElementById(id).classList.contains('ytf-keyword-hidden');
  return {kitchen:hid('ch-DenisKitchen'),python:hid('ch-PythonProgrammingChannel')};
}
(async()=>{
  let bad=0; const ok=(c,m)=>{console.log(c?'ok  ':'FAIL',m); if(!c)bad++};
  let r=await run({showKeywords:['python','programming']});
  ok(r.kitchen===true,'show-only: non-matching channel card is hidden'); ok(r.python===false,'show-only: matching channel card stays');
  r=await run({keywords:['kitchen']});
  ok(r.kitchen===true,'hide: channel card with the keyword in its name is hidden'); ok(r.python===false,'hide: other channel card stays');
  process.exit(bad?1:0);
})();
