/* Live gate for the home CSS: injection.js (real, unmodified) on a home capture at path "/" must set data-ytf-page="home" on <html>, and the
   filters.json rules gated on html.ytf-hide-home[data-ytf-page="home"] must then compute display:none on ytm-rich-grid / feed-nudge / rich-section.
   Same page at /results or with hideHome off: nothing hidden. Covers the 3 locks in selector-locks.json that selector-live-test can only match with the gate removed. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/home.html.gz'))).toString();
let bad=0;const t=(n,ok,x)=>{if(!ok)bad++;console.log((ok?'PASS ':'FAIL ')+n+(x?' '+x:''))};
const TAGS=['ytm-rich-grid-renderer','ytm-feed-nudge-renderer','ytm-rich-section-renderer'];
async function load(url,hideHome){
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true});
  const d=dom.window.document;
  const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  const cfg=JSON.stringify({hideHome,hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:true});
  dom.window.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(fl.selectors)).replace('__YTF_CONFIG__',cfg));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  await new Promise(r=>setTimeout(r,300));
  return dom.window;
}
const shown=(w,tag)=>{const els=[...w.document.querySelectorAll(tag)];return {n:els.length,hidden:els.filter(e=>w.getComputedStyle(e).display==='none').length}};
(async()=>{
  const w=await load('https://m.youtube.com/',true);
  const R=w.document.documentElement;
  t('path "/" -> data-ytf-page=home',R.getAttribute('data-ytf-page')==='home',R.getAttribute('data-ytf-page'));
  t('hideHome on -> html.ytf-hide-home',R.classList.contains('ytf-hide-home'));
  let present=0;
  for(const tag of TAGS){const s=shown(w,tag);if(s.n){present++;t(tag+' computed display:none',s.hidden===s.n,s.hidden+'/'+s.n)}else console.log('NOTE '+tag+' not in home capture (gate shown only by attribute+class)')}
  t('home capture has at least one of the 3 tags',present>0);
  const w2=await load('https://m.youtube.com/results?search_query=x',true);
  t('/results -> data-ytf-page=other',w2.document.documentElement.getAttribute('data-ytf-page')==='other',w2.document.documentElement.getAttribute('data-ytf-page'));
  for(const tag of TAGS){const s=shown(w2,tag);t(tag+' not hidden on /results',s.hidden===0,s.hidden+'/'+s.n)}
  const w3=await load('https://m.youtube.com/',false);
  for(const tag of TAGS){const s=shown(w3,tag);t(tag+' not hidden with hideHome off',s.hidden===0,s.hidden+'/'+s.n)}
  console.log(bad?'FAILED':'ALL PASS');process.exit(bad?1:0);
})();
