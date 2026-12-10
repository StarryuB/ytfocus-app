/* hideEndscreen/hideEndcards pref -> html class (injection.js) -> display:none (injection.css); defaults in FilterConfig.kt are true. Synthetic DOM, not live YouTube. */
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const kt=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt'),'utf8');
const HTML='<body><div id="movie_player"><div class="ytp-endscreen-content" id="es">e</div><div class="ytp-ce-element" id="ce">c</div><div class="ytp-ce-covering-overlay" id="co">o</div><div class="ytp-videowall-still" id="v1">v</div><div class="ytp-modern-videowall-still" id="v2">v</div><div class="videowall-endscreen" id="v3">v</div><div class="ytp-ce-bottom-left-quad" id="q1">q</div><div class="ytp-ce-bottom-right-quad" id="q2">q</div><div class="ytp-chrome-bottom" id="keep">k</div></div></body>';
function run(cfg){
  const dom=new JSDOM(HTML,{runScripts:'outside-only'});
  const st=dom.window.document.createElement('style');st.textContent=css;dom.window.document.head.appendChild(st);
  dom.window.eval(src.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({keywords:[],showKeywords:[],showOnChannels:true},cfg))));
  const d=dom.window.document,h=i=>dom.window.getComputedStyle(d.getElementById(i)).display==='none',c=d.documentElement.classList;
  return {es:c.contains('ytf-hide-endscreen'),ec:c.contains('ytf-hide-endcards'),esHid:h('es'),ceHid:h('ce')&&h('co'),keep:!h('keep'),wall:h('v1')&&h('v2')&&h('v3'),quad:h('q1')&&h('q2')};
}
let ok=true;const t=(n,v)=>{console.log((v?'PASS ':'FAIL ')+n);if(!v)ok=false};
t('FilterConfig default hideEndscreen=true',/val hideEndscreen: Boolean = true/.test(kt));
t('FilterConfig default hideEndcards=true',/val hideEndcards: Boolean = true/.test(kt));
let r=run({hideEndscreen:true,hideEndcards:true});
t('both on: classes + hidden + controls kept',r.es&&r.ec&&r.esHid&&r.ceHid&&r.keep&&r.wall&&r.quad);
r=run({hideEndscreen:true,hideEndcards:false});
t('endscreen only: es class, endcards not hidden',r.es&&!r.ec&&r.esHid&&!r.ceHid&&r.wall&&!r.quad);
r=run({hideEndscreen:false,hideEndcards:true});
t('endcards only: ec class, endscreen not hidden',!r.es&&r.ec&&!r.esHid&&r.ceHid&&!r.wall&&r.quad);
r=run({hideEndscreen:false,hideEndcards:false});
t('both off: nothing hidden',!r.es&&!r.ec&&!r.esHid&&!r.ceHid&&!r.wall&&!r.quad);
process.exit(ok?0:1);
