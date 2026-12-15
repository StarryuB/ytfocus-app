/* Real mobile Shorts overlay (captured on the rig 2026-12-05): title only in yt-shorts-video-title-view-model h1; document.title is "YouTube". */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const ov=fs.readFileSync(path.join(__dirname,'fixtures','shorts-overlay.html'),'utf8');
(async()=>{let bad=0;
 /* Real mobile Shorts overlay (captured on the rig 2026-12-05): title only in yt-shorts-video-title-view-model h1;
    document.title is "YouTube". The Shorts feed has no end state, so this path never shows the unavailable page: a blocked
    Short is pre-hidden, skipping is tried, and if nothing arrives the page is given back to YouTube (no overlay, no
    navigation back). What is pinned here: a blocked Short is pre-hidden, it never ends on the unavailable page, and it is
    never un-hidden while its own title still matches a keyword (the rule the real page needs: hidden at 1.44 s, Next at
    2.30 s, give-up at 3.28 s had shown the blocked Short). A Short that does not match is still revealed. */
 for(const [kw,blocked,n] of [[['frenchie'],1,'title word (and channel is dylan)'],[['behindthescenes'],1,'hashtag in title'],[['kotlin'],0,'no match'],[['itsdylannovak'],1,'channel handle'] ]){
  const dom=new JSDOM('<head><title>YouTube</title></head><body>'+ov+'</body>',{url:'https://m.youtube.com/shorts/y_MTloyXmKc',runScripts:'outside-only',pretendToBeVisual:true});
  const cl=dom.window.document.documentElement.classList;
  dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,keywords:kw,showKeywords:[],showOnChannels:true})));
  const preHidden=cl.contains('ytf-shorts-check');
  await new Promise(r=>setTimeout(r,2500));
  const overlay=/unavailable|kh\u00f4ng kh\u1ea3 d\u1ee5ng/i.test(dom.window.document.title);
  const skipping=cl.contains('ytf-skipping');
  if(blocked&&!preHidden){bad++;console.log('MISSING pre-hide',n)}
  if(overlay){bad++;console.log('OVERLAY on the Shorts path',n,kw)}
  if(blocked&&!skipping){bad++;console.log('UN-HIDDEN while the title still matches',n,kw)}
  if(!blocked&&skipping){bad++;console.log('ALLOWED Short left hidden',n,kw)}
 }
 console.log(bad?`FAIL shorts-overlay ${bad}`:'PASS shorts-overlay 4/4');process.exit(bad?1:0);})();