/* watchmeta-sweep: hideDescription and disableAnnotations on the real desktop watch captures (jsdom; Kotlin not run).
   Classes under test: ytf-hide-description, ytf-disable-annotations.
   Selectors come from filters.json itself (every rule whose selector carries that class), so a node that stays visible
   is a real leak of a shipped rule, not a guess of mine. Nodes are counted once however many rules match them, and each
   node is measured twice: with the toggle on and with it off, so "hidden" can never mean "YouTube already hid it".
   Exports run() for tools/watchmeta-sweep-test.js. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const dir=path.join(root,'tests/dom-regression/fixtures');
const CLASS={hideDescription:'ytf-hide-description',disableAnnotations:'ytf-disable-annotations'};
const SEL={};
const CSSNOC=fl.css.replace(/\/\*[\s\S]*?\*\//g,'');
for(const t of Object.keys(CLASS)){
  const c=CLASS[t];const sels=[];
  for(const part of CSSNOC.split('}')){
    if(!part.includes('html.'+c))continue;
    for(const one of part.split('{')[0].split(',')){
      const s=one.trim();
      // strip the gate (html.<class>) so the same node is found with the toggle on and off
      if(s.includes('html.'+c)&&!s.includes(':has('))sels.push(s.replace('html.'+c+' ','').trim());
    }
  }
  SEL[t]=sels;
}
function nodes(dom,toggle){
  const seen=new Set();const els=[];
  for(const s of SEL[toggle]){let ns;try{ns=dom.window.document.querySelectorAll(s)}catch(e){console.warn('skip invalid selector',s);continue}for(const e of ns)if(!seen.has(e)){seen.add(e);els.push(e)}}
  return els;
}
function state(html,on,toggle){
  const dom=new JSDOM(html,{url:'https://www.youtube.com/watch?v=x',runScripts:'outside-only',pretendToBeVisual:true});
  const d=dom.window.document;
  const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  if(on)d.documentElement.classList.add(CLASS[toggle]);
  const els=nodes(dom,toggle);
  return els.map(e=>({tag:e.tagName.toLowerCase(),hidden:dom.window.getComputedStyle(e).display==='none',
    text:(e.textContent||'').replace(/\s+/g,' ').trim().slice(0,30)}));
}
function run(){
  const rows=[];
  for(const f of fs.readdirSync(dir)){
    if(!/^watch.*\.html\.gz$/.test(f))continue;
    const html=zlib.gunzipSync(fs.readFileSync(path.join(dir,f))).toString();
    const row={page:f};
    for(const t of Object.keys(CLASS)){
      const on=state(html,true,t),off=state(html,false,t);
      row[t]={selectors:SEL[t],found:on.length,
        hiddenOn:on.filter(x=>x.hidden).length,
        hiddenOff:off.filter(x=>x.hidden).length,
        // the real effect: visible before, hidden after
        newlyHidden:on.filter((x,i)=>x.hidden&&!off[i].hidden).length,
        leaked:on.filter((x,i)=>!x.hidden&&!off[i].hidden).map(x=>x.tag+':'+x.text),
        nodes:on};
    }
    rows.push(row);
  }
  return rows;
}
module.exports={run};
if(require.main===module)for(const r of run())console.log(r.page,JSON.stringify({desc:{f:r.hideDescription.found,on:r.hideDescription.hiddenOn,off:r.hideDescription.hiddenOff,new:r.hideDescription.newlyHidden,leak:r.hideDescription.leaked},ann:{f:r.disableAnnotations.found,new:r.disableAnnotations.newlyHidden,leak:r.disableAnnotations.leaked}}));
