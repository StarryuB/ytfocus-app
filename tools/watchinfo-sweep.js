// watchinfo-sweep: does hideVideoInfo really take the video's own info block (title, channel, actions) off the watch page?
// Independent detector, separate from the rules under test:
//   mobile  = ytm-slim-video-metadata-section-renderer, ytm-slim-video-information-renderer, .slim-video-information-title
//   desktop = ytd-watch-metadata #title, ytd-video-primary-info-renderer #title, h1.ytd-watch-metadata
// Per page: how many such elements exist, how many the shipped rules hide, how many stay visible, and the control run with
// hideVideoInfo off (every element has to be visible again).
const fs=require('fs'),zlib=require('zlib'),path=require('path');
const root=path.join(__dirname,'..');
const {JSDOM}=require('jsdom');
const raw=f=>{let b=fs.readFileSync(f);if(f.endsWith('.gz'))b=zlib.gunzipSync(b);return b.toString();};
const MOB='ytm-slim-video-metadata-section-renderer, ytm-slim-video-information-renderer, .slim-video-information-title';
const DESK='ytd-watch-metadata #title, ytd-video-primary-info-renderer #title, h1.ytd-watch-metadata';
const wait=ms=>new Promise(r=>setTimeout(r,ms));
function fixtures(){
  const out=[];
  for(const d of ['tests/dom-regression/fixtures','tests/dom-regression/fixtures/wire','tools/fixtures']){
    const p=path.join(root,d);if(!fs.existsSync(p))continue;
    for(const f of fs.readdirSync(p).sort())if(/\.html(\.gz)?$/.test(f)&&/watch/.test(f))out.push({dir:d,file:f,path:path.join(p,f)});
  }
  return out;
}
function selectors(){
  const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'');
  const s=new Set();
  for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const p of m[1].split(',')){const q=p.trim();if(q.startsWith('html.ytf-hide-videoinfo '))s.add(q.slice('html.ytf-hide-videoinfo '.length));}
  return [...s];
}
async function page(fx,on,sels,src,sel,cfgBase){
  const url=/desk/.test(fx.file)?'https://www.youtube.com/':'https://m.youtube.com/';
  const dom=new JSDOM(raw(fx.path),{url,runScripts:'outside-only',pretendToBeVisual:true});
  const {window}=dom,d=window.document;
  const det=/desk/.test(fx.file)?DESK:MOB;
  const st=d.createElement('style');st.textContent=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');d.head.appendChild(st);
  try{window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({},cfgBase,{hideVideoInfo:on}))));}catch(e){}
  await wait(250);
  const matched=new Set();
  if(on)for(const s of sels){try{for(const e of d.querySelectorAll(s))matched.add(e);}catch(e){}}
  const els=[...d.querySelectorAll(det)];
  const vis=els.filter(e=>{for(let n=e;n&&n.nodeType===1;n=n.parentElement)if(matched.has(n))return false;try{return window.getComputedStyle(e).display!=='none';}catch(x){return true;}});
  dom.window.close();
  return {found:els.length,hidden:els.length-vis.length,visible:vis.length};
}
async function run(){
  const sels=selectors();
  const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
  const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
  const cfgBase={hideInapt:false,hideSidebar:false,hideRecommended:false,keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};
  const out=[];
  for(const fx of fixtures()){
    const on=await page(fx,true,sels,src,sel,cfgBase);
    const off=await page(fx,false,sels,src,sel,cfgBase);
    out.push({page:fx.file,sels:sels.length,...on,offVisible:off.visible});
  }
  return out;
}
module.exports={run,fixtures,selectors,MOB,DESK};
if(require.main===module){
  run().then(r=>{
    if(process.argv.includes('--json')){process.stdout.write(JSON.stringify(r,null,1));return;}
    console.log('page'.padEnd(34)+'sels  found  hidden  visible  offVisible');
    for(const x of r)console.log(x.page.padEnd(34)+String(x.sels).padEnd(6)+String(x.found).padEnd(7)+String(x.hidden).padEnd(8)+String(x.visible).padEnd(9)+x.offVisible);
  });
}
