/* Real mobile Shorts overlay (captured on the rig 2026-12-05): title only in yt-shorts-video-title-view-model h1; document.title is "YouTube". */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const ov=fs.readFileSync(path.join(__dirname,'fixtures','shorts-overlay.html'),'utf8');
(async()=>{let bad=0;
 for(const [kw,exp,n] of [[['frenchie'],1,'title word (and channel is dylan)'],[['behindthescenes'],1,'hashtag in title'],[['kotlin'],0,'no match'],[['itsdylannovak'],1,'channel handle'] ]){
  const dom=new JSDOM('<head><title>YouTube</title></head><body>'+ov+'</body>',{url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,keywords:kw,showKeywords:[],showOnChannels:true})));
  await new Promise(r=>setTimeout(r,1900));
  const blocked=/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(dom.window.document.title);
  if(blocked!==!!exp){bad++;console.log('MISMATCH',n,kw,'blocked',blocked,'expected',!!exp)}
 }
 console.log(bad?`FAIL shorts-overlay ${bad}`:'PASS shorts-overlay 4/4');process.exit(bad?1:0);})();
