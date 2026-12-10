/* Cost and effect of observing attribute changes (aria-label, title) in the page script, on the real channel-videos DOM cloned to 500 cards.
   A = current observer (childList, characterData). B = same plus attributes with attributeFilter ['aria-label','title'].
   Usage: NODE_PATH=<jsdom> node tools/mo-attr-bench.js [secs=20] */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const base=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const selObj=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors,sel=JSON.stringify(selObj),CONT=selObj.containers.join(',');
const html=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos-real.html.gz'))).toString('utf8');
const OLD='childList: true, subtree: true, characterData: true';if(base.indexOf(OLD)<0)throw new Error('observer options not found');
const SRC={A:base,B:base.replace(OLD,OLD+", attributes: true, attributeFilter: ['aria-label', 'title']")};
const SECS=+(process.argv[2]||20);
const wait=ms=>new Promise(r=>setTimeout(r,ms));
async function run(v){
  const dom=new JSDOM(html,{url:'https://m.youtube.com/@BlenderOfficial/videos',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;const cnt={mo:0,raf:0};
  const OM=w.MutationObserver;w.MutationObserver=function(cb){return new OM(function(a,b){cnt.mo++;return cb(a,b)})};w.MutationObserver.prototype=OM.prototype;
  const raf=w.requestAnimationFrame.bind(w);w.requestAnimationFrame=f=>raf(function(t){cnt.raf++;return f(t)});
  const cards=[...d.querySelectorAll(CONT)];const par=cards[0].parentNode;let i=0;
  while(d.querySelectorAll(CONT).length<500){const c=cards[i++%cards.length].cloneNode(true);c.querySelectorAll('a[href*="/watch?v="]').forEach(a=>a.setAttribute('href','/watch?v=c'+i));par.appendChild(c);}
  w.eval(SRC[v].replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzzz'],showKeywords:[],showOnChannels:true})));
  await wait(150);
  const labelled=[...d.querySelectorAll('[aria-label]')];
  const cpu0=process.cpuUsage(),t0=Date.now();let tick=0;
  await new Promise(done=>{const iv=setInterval(()=>{tick++;for(let k=0;k<5;k++){const e=labelled[(tick*5+k)%labelled.length];e.setAttribute('aria-label',(e.getAttribute('aria-label')||'').replace(/ v\d+$/,'')+' v'+tick)}
    if(Date.now()-t0>=SECS*1000){clearInterval(iv);done()}},100)});
  const cpu=process.cpuUsage(cpu0),wall=(Date.now()-t0)/1000;
  /* effect: a card whose title node has no text; its aria-label changes from harmless to the keyword */
  const eff=d.createElement('ytm-compact-video-renderer');eff.innerHTML='<h3 aria-label="calm piano"></h3><ytm-badge-and-byline-renderer><span>chan</span></ytm-badge-and-byline-renderer>';par.appendChild(eff);
  await wait(300);const before=eff.classList.contains('ytf-keyword-hidden');
  eff.querySelector('h3').setAttribute('aria-label','zzzz tutorial');await wait(700);
  const after=eff.classList.contains('ytf-keyword-hidden');
  w.close();
  return {variant:v,secs:+wall.toFixed(1),cpu_ms:Math.round((cpu.user+cpu.system)/1000),mo_callbacks:cnt.mo,rAF_flush:cnt.raf,flush_per_s:+(cnt.raf/wall).toFixed(1),hiddenBeforeLabelChange:before,hiddenAfterLabelChange:after};
}
(async()=>{for(const v of ['A','B','A','B'])console.log(JSON.stringify(await run(v)));process.exit(0)})();
