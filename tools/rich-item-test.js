/* Real mobile channel /videos card (captured on the rig 2026-12-05): ytm-rich-item-renderer > ytm-compact-video-renderer, h4.YtmCompactMediaItemHeadline. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const card=fs.readFileSync(path.join(__dirname,'fixtures','rich-item-channel.html'),'utf8');
const mk=(kw)=>JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:kw,showKeywords:[],showOnChannels:true});
(async()=>{let bad=0;
 const C=[[['overview'],1,'title word'],[['blender'],1,'channel word in channel field? (byline in subhead)'],[['kotlin'],0,'no match'],[['official overview'],1,'phrase']];
 for(const [kw,exp,n] of C){
  const dom=new JSDOM('<body>'+card+'</body>',{url:'https://m.youtube.com/@BlenderOfficial/videos',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',mk(kw)));
  await new Promise(r=>setTimeout(r,300));
  const h=dom.window.document.querySelector('ytm-rich-item-renderer').classList.contains('ytf-keyword-hidden');
  if(h!==!!exp){bad++;console.log('MISMATCH',n,kw,'hidden',h,'expected',!!exp)}
 }
 /* aria fallback: empty headline node, aria carries the title + byline + stats + duration; keyword only in the channel name must NOT hide */
 for(const [kw,exp,n] of [[['overview'],1,'aria title word'],[['blender'],1,'aria: channel name hides by channel match (not read as the title)'],[['views'],0,'aria: stats are not title'],[['hand'],1,'literal by inside title kept']]){
  const t=kw[0]==='hand'?'Made by hand tips':'Overview of things';
  const html=`<body><ytm-rich-item-renderer><ytm-compact-video-renderer><h4 class="YtmCompactMediaItemHeadline"><span aria-label="${t} by Blender 346,289 views 3 weeks ago 28 minutes" role="text"></span></h4></ytm-compact-video-renderer></ytm-rich-item-renderer></body>`;
  const dom=new JSDOM(html,{url:'https://m.youtube.com/@X/videos',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',mk(kw)));
  await new Promise(r=>setTimeout(r,300));
  const h=dom.window.document.querySelector('ytm-rich-item-renderer').classList.contains('ytf-keyword-hidden');
  if(h!==!!exp){bad++;console.log('MISMATCH',n,kw,'hidden',h,'expected',!!exp)}
 }
 console.log(bad?`FAIL rich-item ${bad}`:'PASS rich-item 8/8');process.exit(bad?1:0);})();
