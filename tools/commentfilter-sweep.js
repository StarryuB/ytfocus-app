/* commentfilter-sweep: filterComments at the JS level, with the real injection.js on a real capture that has comments.
   Config flags: filterComments plus a keyword list. injection.js reads each comment thread's own text
   (#content-text / .comment-text, not the author and not the replies) and adds ytf-keyword-hidden when a keyword matches.
   Real capture watch-comments-desktop.html.gz: https://www.youtube.com/watch?v=dQw4w9WgXcQ, signed out, 2026-12-14,
   comments loaded by scrolling to the section. Note: the app's own "video unavailable" overlay appears in this capture
   because the stored markup has no player response (scripts were stripped for the fixture); that is a fixture artifact,
   not a product finding, and it does not touch the comment filter.
   Exports run() for tools/commentfilter-sweep-test.js. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const SRC=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const FL=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const FX=path.join(root,'tests/dom-regression/fixtures/watch-comments-desktop.html.gz');
async function load(on,kws){
  const html=zlib.gunzipSync(fs.readFileSync(FX)).toString();
  const dom=new JSDOM(html,{url:'https://www.youtube.com/watch?v=dQw4w9WgXcQ',runScripts:'outside-only',pretendToBeVisual:true});
  const cfg={filterComments:on,hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:kws,showKeywords:[],showOnChannels:true};
  dom.window.eval(SRC.replace('__YTF_SELECTORS__',JSON.stringify(FL.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  await new Promise(r=>setTimeout(r,600));
  /* injection.js runs the comment filter from its sweep, which a DOM mutation triggers: one added node is the honest
     trigger here, exactly what a real page does when comments stream in. */
  dom.window.document.body.appendChild(dom.window.document.createElement('div'));
  await new Promise(r=>setTimeout(r,1500));
  const d=dom.window.document;
  const threads=[...d.querySelectorAll('ytd-comment-thread-renderer')];
  const rows=threads.map(t=>{
    const tn=t.querySelector('#content-text, .comment-text');
    const text=(tn?tn.textContent:'').replace(/\s+/g,' ').trim();
    return {text:hidden=>hidden,body:text,hidden:t.classList.contains('ytf-keyword-hidden'),
      displayNone:dom.window.getComputedStyle(t).display==='none'};
  });
  return {total:rows.length,hiddenCount:rows.filter(r=>r.hidden).length,rows};
}
async function run(){
  const KW=['rick'];
  return {kw:KW,on:await load(true,KW),off:await load(false,KW),noKw:await load(true,[])};
}
module.exports={run};
if(require.main===module)run().then(r=>console.log(JSON.stringify({kw:r.kw,total:r.on.total,onHidden:r.on.hiddenCount,offHidden:r.off.hiddenCount,noKwHidden:r.noKw.hiddenCount,sample:r.on.rows.filter(x=>x.hidden).slice(0,2).map(x=>x.body.slice(0,60))})));
