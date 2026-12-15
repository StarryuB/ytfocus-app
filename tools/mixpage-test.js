/* mixpage: hideMixes only works if <html> carries ytf-mix-page, because the shipped rule is
   `html.ytf-hide-mixes.ytf-mix-page ytd-playlist-panel-renderer { display:none }`. On the tip of 2026-12-14 the class was
   never added (the string did not appear in injection.js at all), so hideMixes did nothing on a real Mix: panel 344x458,
   25 items, still visible.
   Proof on the real page (youtube.com/watch?v=dQw4w9WgXcQ&list=RDdQw4w9WgXcQ&start_radio=1, 2026-12-14, signed out,
   panel open): no class -> display flex, 25 items; ytf-hide-mixes only -> display flex (the bug); ytf-hide-mixes +
   ytf-mix-page -> display none; class removed again -> display flex.
   The display half is reproduced here too: the committed capture stores the panel COLLAPSED (it carries the hidden
   attribute), so the test drops that attribute first, exactly like opening the panel on the real page, and then walks the
   same four cases with the shipped filters.json CSS. The class logic (which the tip got wrong) is pinned separately by
   running the real injection.js on the same markup. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const SRC=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const FL=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const FX=path.join(root,'tests/dom-regression/fixtures/watch-mix-real-desktop.html.gz');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
async function classes(url,hideMixes){
  const html=zlib.gunzipSync(fs.readFileSync(FX)).toString();
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true});
  const st=dom.window.document.createElement('style');st.textContent=FL.css;dom.window.document.head.appendChild(st);
  const cfg={hideMixes,hideShorts:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:true,filterComments:false};
  dom.window.eval(SRC.replace('__YTF_SELECTORS__',JSON.stringify(FL.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  await new Promise(r=>setTimeout(r,400));
  const R=dom.window.document.documentElement;
  return {mix:R.classList.contains('ytf-mix-page'),mixes:R.classList.contains('ytf-hide-mixes')};
}
function openPanel(){
  const html=zlib.gunzipSync(fs.readFileSync(FX)).toString();
  const dom=new JSDOM(html,{url:'https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk',pretendToBeVisual:true});
  const d=dom.window.document;
  const st=d.createElement('style');st.textContent=FL.css;d.head.appendChild(st);
  const p=d.querySelector('ytd-playlist-panel-renderer');
  p.removeAttribute('hidden');   /* the capture stores the panel collapsed; opening it is what the real page does */
  return {dom,d,p,disp:()=>dom.window.getComputedStyle(p).display};
}
(async()=>{
  ck('injection.js mentions ytf-mix-page at all', SRC.includes('ytf-mix-page'));
  const mix=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk',true);
  ck('Mix URL (list=RD) -> ytf-mix-page on <html>', mix.mix===true);
  ck('Mix URL + hideMixes -> both classes present', mix.mix&&mix.mixes);
  const plain=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk',true);
  ck('plain watch URL -> no ytf-mix-page', plain.mix===false);
  const off=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk',false);
  ck('hideMixes off -> no ytf-hide-mixes (and the class alone would hide nothing)', off.mixes===false);
  /* the four display cases, on the shipped CSS with the panel opened */
  {
    const {d,p,disp}=openPanel();
    ck('capture really has a panel to judge', !!p);
    ck('case 1: no class -> the panel is visible', disp()!=='none', disp());
    d.documentElement.classList.add('ytf-hide-mixes');
    ck('case 2: ytf-hide-mixes alone -> still visible (this is the bug)', disp()!=='none', disp());
    d.documentElement.classList.add('ytf-mix-page');
    ck('case 3: both classes -> display:none', disp()==='none', disp());
    d.documentElement.classList.remove('ytf-mix-page');
    ck('case 4: class removed again -> visible', disp()!=='none', disp());
  }
  ck('the CSS rule still requires BOTH classes', /html\.ytf-hide-mixes\.ytf-mix-page\s+ytd-playlist-panel-renderer/.test(FL.css)&&/html\.ytf-hide-mixes\.ytf-mix-page\s+ytm-playlist-panel-renderer/.test(FL.css));
  ck('no rule hides the panel from ytf-hide-mixes alone', !/html\.ytf-hide-mixes\s+ytd-playlist-panel-renderer/.test(FL.css));
  console.log(bad?`FAIL mixpage ${bad}`:'PASS mixpage: the class comes from injection.js on a list=RD URL only, and the rule still needs both classes (real page: panel flex -> none -> flex)');
  process.exit(bad?1:0);
})();
