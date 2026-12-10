/* Blocked direct link on real watch DOM (mobile + desktop): a title or channel keyword must replace the page with "Video unavailable";
   a non-matching keyword must leave it intact. Run: NODE_PATH=tests/dom-regression/node_modules node tools/watch-blocked-test.js */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const S=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const FX=[
 ['watch-live-mobile','https://m.youtube.com/watch?v=jfKfPfyJRdk','lofi hip hop','Lofi Girl'],
 ['watch-mix-mobile','https://m.youtube.com/watch?v=aqz-KE-bpKQ&list=RDaqz-KE-bpKQ','big buck bunny','Blender'],
 ['watch-live-desktop','https://www.youtube.com/watch?v=jfKfPfyJRdk','lofi hip hop','Lofi Girl'],
 ['watch-mix-desktop','https://www.youtube.com/watch?v=aqz-KE-bpKQ&list=RDaqz-KE-bpKQ','big buck bunny','Blender'],
];
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
async function run(fx,url,cfg,bareTitle){let h=zlib.gunzipSync(fs.readFileSync(path.join(__dirname,'fixtures',fx+'.html.gz'))).toString('utf8');if(bareTitle)h=h.replace(/<title[^>]*>[\s\S]*?<\/title>/i,'<title>YouTube</title>').replace(/<(ytm-slim-video-metadata-section-renderer|yt-channel-bar-header-view-model)/g,'<div data-x');
 const dom=new JSDOM(h,{url,runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 dom.window.eval(src.replace('__YTF_SELECTORS__',S).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({keywords:[],hideChannels:[],showKeywords:[],showChannels:[]},cfg))));
 await sleep(500);const w=dom.window;const t=w.document.body.textContent||'';
 return {unavail:/Video unavailable/.test(w.document.title)&&/This video isn't available anymore/.test(t),bodyKids:w.document.body.children.length};}
(async()=>{let fail=0;const chk=(n,c,d)=>{if(!c)fail++;console.log((c?'PASS ':'FAIL ')+n+(c?'':' '+JSON.stringify(d)))};
 for(const [fx,url,tk,ck] of FX){
  const a=await run(fx,url,{keywords:[tk]});chk(fx+' title keyword blocks',a.unavail,a);
  const b=await run(fx,url,{keywords:[ck]});chk(fx+" channel keyword blocks",b.unavail,b);
  const c=await run(fx,url,{keywords:['zzqqxx nomatch']});chk(fx+' unrelated keyword leaves page',!c.unavail&&c.bodyKids>0,c);
  const e1=await run(fx,url,{hideChannels:[ck]});chk(fx+' topic Hide channel blocks direct link',e1.unavail,e1);
  const e2=await run(fx,url,{showKeywords:['zzqqxx nomatch']});chk(fx+' topic Show-only (no match) blocks direct link',e2.unavail,e2);
  const e3=await run(fx,url,{showKeywords:[tk]});chk(fx+' topic Show-only (title match) allows',!e3.unavail&&e3.bodyKids>0,e3);
  const e4=await run(fx,url,{showChannels:[ck]});chk(fx+' topic Show-only (channel match) allows',!e4.unavail&&e4.bodyKids>0,e4);
  const e5=await run(fx,url,{showKeywords:['zzqqxx nomatch']},true);chk(fx+' Show-only with title/channel not loaded yet does not block',!e5.unavail,e5);
  const d=await run(fx,url,{});chk(fx+' no keywords leaves page',!d.unavail,d);
 }
 console.log(fail?fail+' FAILED':'ALL PASS');process.exit(fail?1:0)})();
