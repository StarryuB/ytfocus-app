(function(CSS_TEXT){
  const st=document.createElement('style'); st.textContent=CSS_TEXT; document.head.appendChild(st);
  const out={}; const root=document.documentElement;
  function splitCompounds(sel){ // returns [{comb,text}]
    const toks=[]; let cur='',depth=0,inq=null;
    for(const ch of sel){
      if(inq){cur+=ch; if(ch===inq)inq=null; continue}
      if(ch==='"'||ch==="'"){inq=ch;cur+=ch;continue}
      if(ch==='['){depth++} if(ch===']'){depth--}
      if(depth===0&&(ch===' '||ch==='>')){ if(cur){toks.push(cur);cur=''} if(ch==='>')toks.push('>'); continue}
      cur+=ch;
    }
    if(cur)toks.push(cur); return toks;
  }
  function parseCompound(c){
    if(/:|\*/.test(c.replace(/\[[^\]]*\]/g,''))) return null;
    const m=c.match(/^([a-zA-Z][a-zA-Z0-9-]*)?/); const tag=m[1]||'div'; let rest=c.slice((m[1]||'').length);
    const attrs=[],classes=[]; let id=null;
    const re=/(#[\w-]+)|(\.[\w-]+)|(\[[^\]]+\])/g; let x; let consumed='';
    while((x=re.exec(rest))){ consumed+=x[0];
      if(x[1])id=x[1].slice(1); else if(x[2])classes.push(x[2].slice(1));
      else { const a=x[3].slice(1,-1).match(/^([\w-]+)(?:([~|^$*]?=)["']?([^"']*)["']?)?$/); if(!a)return null; attrs.push([a[1],a[3]===undefined?'':a[3]]); } }
    if(consumed!==rest) return null;
    return {tag,id,classes,attrs};
  }
  function mk(p){const e=document.createElement(p.tag); if(p.id)e.id=p.id; p.classes.forEach(c=>e.classList.add(c)); p.attrs.forEach(a=>e.setAttribute(a[0],a[1])); return e}
  function hidden(e){const s=getComputedStyle(e); return s.display==='none'||s.visibility==='hidden'}
  const flagOf=s=>{const m=s.match(/^html\.(ytf-[a-z-]+)/);return m?m[1]:null};
  const rules=[...st.sheet.cssRules].filter(r=>r.selectorText);
  for(const r of rules) for(const sel0 of r.selectorText.split(/,(?![^\[]*\])/)){
    const sel=sel0.trim(); const flag=flagOf(sel); if(!flag) continue;
    out[flag]=out[flag]||{ok:0,fail:[],skip:[]};
    const toks=splitCompounds(sel);
    const htmlP=parseCompound(toks[0]); const rest=toks.slice(1);
    if(!htmlP||!rest.length){out[flag].skip.push(sel);continue}
    const parsed=[];let bad=false; let comb=' ';
    for(const t of rest){ if(t==='>'){comb='>';continue}
      let hm=t.match(/^(.*):has\((.*)\)$/); let hasP=null;
      if(hm){ hasP=parseCompound(hm[2]); if(!hasP){bad=true;break} }
      const p=parseCompound(hm?hm[1]:t); if(p&&hasP) p.has=hasP; if(!p){bad=true;break} parsed.push({p,comb}); comb=' '}
    if(bad){out[flag].skip.push(sel);continue}
    // build chain
    const wrap=document.createElement('div'); document.body.appendChild(wrap);
    let parent=wrap,last=null;
    for(const {p,comb:c} of parsed){ if(c===' '&&last){ /* descendant: add a neutral div between */ const mid=document.createElement('div'); parent.appendChild(mid); parent=mid }
      const e=mk(p); if(p.has) e.appendChild(mk(p.has)); parent.appendChild(e); parent=e; last=e }
    // html state
    const saveC=root.className, saveA=[...root.attributes].map(a=>[a.name,a.value]);
    htmlP.classes.forEach(c=>root.classList.remove(c)); htmlP.attrs.forEach(a=>root.removeAttribute(a[0]));
    const before=hidden(last);
    htmlP.classes.forEach(c=>root.classList.add(c)); htmlP.attrs.forEach(a=>root.setAttribute(a[0],a[1]));
    const after=hidden(last);
    root.className=saveC; wrap.remove();
    if(!before&&after) out[flag].ok++; else out[flag].fail.push(sel+' before='+before+' after='+after);
  }
  return JSON.stringify(out);
})
