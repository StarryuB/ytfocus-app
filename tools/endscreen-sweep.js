// endscreen-sweep: do hideEndscreen and hideEndcards really take the end-of-video screen off the player?
// Independent detector (separate from the rules under test):
//   endscreen = .html5-endscreen, .ytp-endscreen-content, .videowall-endscreen, .ytp-videowall-still,
//               .ytp-modern-videowall-still, .ytp-autonav-endscreen-countdown-container,
//               .ytp-autonav-endscreen-upnext-container, .ytp-autonav-endscreen-link-container, .ytp-pause-overlay
//   endcards  = .ytp-ce-element, .ytp-ce-covering-overlay, .ytp-cards-teaser, .ytp-cards-button
// Per page: how many such elements exist, how many the rule itself matches (onTarget, independent of any CSS the page
// already applies), how many stay visible, and the control run with the toggle off.
const fs=require('fs'),zlib=require('zlib'),path=require('path');
const root=path.join(__dirname,'..');
const {JSDOM}=require('jsdom');
const raw=f=>{let b=fs.readFileSync(f);if(f.endsWith('.gz'))b=zlib.gunzipSync(b);return b.toString();};
const DET={
  hideEndscreen:'.html5-endscreen, .ytp-endscreen-content, .videowall-endscreen, .ytp-videowall-still, .ytp-modern-videowall-still, .ytp-autonav-endscreen-countdown-container, .ytp-autonav-endscreen-upnext-container, .ytp-autonav-endscreen-link-container, .ytp-pause-overlay',
  hideEndcards:'.ytp-ce-element, .ytp-ce-covering-overlay, .ytp-cards-teaser, .ytp-cards-button'
};
const CLS={hideEndscreen:'ytf-hide-endscreen',hideEndcards:'ytf-hide-endcards'};
const wait=ms=>new Promise(r=>setTimeout(r,ms));
function fixtures(){
  const out=[];
  for(const d of ['tests/dom-regression/fixtures','tests/dom-regression/fixtures/wire','tools/fixtures']){
    const p=path.join(root,d);if(!fs.existsSync(p))continue;
    for(const f of fs.readdirSync(p).sort())if(/\.html(\.gz)?$/.test(f))out.push({dir:d,file:f,path:path.join(p,f)});
  }
  return out;
}
function urlOf(fx){
  let url=/desk/.test(fx.file)?'https://www.youtube.com/':'https://m.youtube.com/';
  try{const meta=JSON.parse(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/fixture-meta.json'),'utf8'));const k=fx.file.replace(/\.html(\.gz)?$/,'');if(meta[k]&&meta[k].url)url=meta[k].url;}catch(e){}
  return url;
}
function selectors(cls){
  const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'');
  const head='html.'+cls;const s=new Set();
  for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const p of m[1].split(',')){const q=p.trim();if(q.startsWith(head)&&/[ .:[>]/.test(q.charAt(head.length)))s.add(q.slice(head.length).trim());}
  return [...s];
}
async function page(fx,toggle,on,sels,src,sel,cfgBase){
  const url=urlOf(fx);
  const dom=new JSDOM(raw(fx.path),{url,runScripts:'outside-only',pretendToBeVisual:true});
  const {window}=dom,d=window.document;
  const st=d.createElement('style');st.textContent=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');d.head.appendChild(st);
  const cfg=Object.assign({},cfgBase);cfg[toggle]=on;
  try{window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));}catch(e){}
  await wait(250);
  const matched=new Set();
  if(on)for(const s of sels){try{for(const e of d.querySelectorAll(s))matched.add(e);}catch(e){}}
  const els=[...d.querySelectorAll(DET[toggle])];
  const isMatched=e=>{for(let n=e;n&&n.nodeType===1;n=n.parentElement)if(matched.has(n))return true;return false;};
  const vis=els.filter(e=>!isMatched(e)&&(()=>{try{return window.getComputedStyle(e).display!=='none';}catch(x){return true;}})());
  dom.window.close();
  return {found:els.length,hidden:els.length-vis.length,visible:vis.length,onTarget:els.filter(isMatched).length};
}
async function run(){
  const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
  const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
  const cfgBase={hideInapt:false,hideSidebar:false,hideRecommended:false,keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};
  const out=[];
  for(const toggle of ['hideEndscreen','hideEndcards']){
    const sels=selectors(CLS[toggle]);
    for(const fx of fixtures()){
      const on=await page(fx,toggle,true,sels,src,sel,cfgBase);
      const off=await page(fx,toggle,false,sels,src,sel,cfgBase);
      out.push({page:fx.file,toggle,sels:sels.length,...on,offVisible:off.visible});
    }
  }
  return out;
}
module.exports={run,fixtures,selectors,DET,CLS};
if(require.main===module){
  run().then(r=>{
    if(process.argv.includes('--json')){process.stdout.write(JSON.stringify(r,null,1));return;}
    console.log('page'.padEnd(34)+'toggle'.padEnd(16)+'sels  found  hidden  visible  onTarget  off');
    for(const x of r)if(x.found||x.onTarget)console.log(x.page.padEnd(34)+x.toggle.padEnd(16)+String(x.sels).padEnd(6)+String(x.found).padEnd(7)+String(x.hidden).padEnd(8)+String(x.visible).padEnd(9)+String(x.onTarget).padEnd(10)+x.offVisible);
  });
}
