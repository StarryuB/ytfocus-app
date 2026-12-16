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
async function page(url,hideMixes){
  const html=zlib.gunzipSync(fs.readFileSync(FX)).toString();
  const dom=new JSDOM(html,{url,runScripts:'outside-only',pretendToBeVisual:true});
  const st=dom.window.document.createElement('style');st.textContent=FL.css;dom.window.document.head.appendChild(st);
  const cfg={hideMixes,hideShorts:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:true,filterComments:false};
  dom.window.eval(SRC.replace('__YTF_SELECTORS__',JSON.stringify(FL.selectors)).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
  dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
  await new Promise(r=>setTimeout(r,400));
  return {dom,R:dom.window.document.documentElement};
}
const cls=(R,n)=>R.classList.contains(n);
async function classes(url,hideMixes){
  const {R}=await page(url,hideMixes);
  return {mix:cls(R,'ytf-mix-page'),mixes:cls(R,'ytf-hide-mixes')};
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
  const mix=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk',true);
  ck('Mix URL (list=RD) -> ytf-mix-page on <html>', mix.mix===true);
  ck('Mix URL + hideMixes -> both classes present', mix.mix&&mix.mixes);
  /* the URL YouTube actually serves a Mix on carries start_radio=1 as well */
  const radio=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk&start_radio=1',true);
  ck('Mix URL with start_radio=1 -> ytf-mix-page on <html>', radio.mix===true);
  const plain=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk',true);
  ck('plain watch URL -> no ytf-mix-page', plain.mix===false);
  /* a saved playlist is not a Mix: its panel must stay, and the regexp must not answer on any list= it meets */
  const pl=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk&list=PLrAXtmErZgOeiKm4sgNOknGvNjby9efdf',true);
  ck('saved playlist URL (list=PL) -> no ytf-mix-page', pl.mix===false);
  const decoy=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk&mylist=RDjfKfPfyJRdk',true);
  ck('a parameter that merely ends in list=RD (mylist=RD...) -> no ytf-mix-page', decoy.mix===false);
  const off=await classes('https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk',false);
  ck('hideMixes off -> no ytf-hide-mixes (and the class alone would hide nothing)', off.mixes===false);
  /* the class must follow the URL, not be written once: a Mix that turns into a plain watch page drops it */
  {
    const {dom,R}=await page('https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk',true);
    const onMix=cls(R,'ytf-mix-page');
    dom.window.history.pushState({},'','/watch?v=jfKfPfyJRdk');
    dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
    await new Promise(r=>setTimeout(r,400));
    ck('the page starts as a Mix (ytf-mix-page present)', onMix===true);
    ck('navigating from the Mix to a plain watch page removes ytf-mix-page', cls(R,'ytf-mix-page')===false);
  }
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
  console.log(bad?`FAIL mixpage ${bad}`:'PASS mixpage: injection.js puts ytf-mix-page on <html> only for a list=RD URL (not list=PL, not mylist=RD), drops it again when the page leaves the Mix, and the rule still needs both classes (real page: panel flex -> none -> flex)');
  process.exit(bad?1:0);
})();
