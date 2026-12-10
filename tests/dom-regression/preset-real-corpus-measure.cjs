const fs=require('fs'),path=require('path');
const {build}=require(path.join(__dirname,'vi-keyword-model.cjs'));
const f=JSON.parse(fs.readFileSync(path.join(__dirname,'..','..','filters','filters.json'),'utf8'));
const rd=n=>fs.readFileSync(path.join(__dirname,'corpus',n),'utf8').split('\n').slice(1).filter(Boolean).map(l=>l.split('\t'));
const rows=[...rd('en-titles-20261207.tsv'),...rd('vi-titles-20261207.tsv')];
const seen=new Set(), T=[]; for(const r of rows){const k=r[4]; if(!seen.has(k)){seen.add(k);T.push({t:k,lang:r[1],ch:r[5]})}}
console.log('titles',T.length);
const all=new Set();
for(const p of f.presets){
  const per=[]; let hits=new Set();
  for(const k of p.keywords){const M=build([k]); let c=0; for(let i=0;i<T.length;i++) if(M.decide(T[i].t)){c++;hits.add(i)} per.push([k,c])}
  for(const i of hits) all.add(i);
  console.log('\n== preset',p.id,'show='+!!p.show,'keywords',p.keywords.length,'-> titles matched',hits.size,'('+(100*hits.size/T.length).toFixed(1)+'%) en',[...hits].filter(i=>T[i].lang==='en').length,'vi',[...hits].filter(i=>T[i].lang==='vi').length);
  console.log(per.filter(x=>x[1]>0).sort((a,b)=>b[1]-a[1]).slice(0,12).map(x=>x[0]+':'+x[1]).join(' | '));
  if(process.argv[2]==='list'){ const M=build(p.keywords); const kws=M.kws; // which keyword hit
    const out=[]; for(const i of hits){const t=T[i].t; const m=p.keywords.filter(k=>build([k]).decide(t)); out.push(p.id+" ["+m.map(x=>x.split(" !")[0]).join("/")+"] "+t.slice(0,95))} console.log(out.join('\n')) }
}
const hide=f.presets.filter(p=>!p.show), show=f.presets.filter(p=>p.show);
const hs=new Set(); for(const p of hide){for(const k of p.keywords){const M=build([k]);T.forEach((x,i)=>{if(M.decide(x.t))hs.add(i)})}}
const ss=new Set(); for(const p of show){for(const k of p.keywords){const M=build([k]);T.forEach((x,i)=>{if(M.decide(x.t))ss.add(i)})}}
console.log('\nunion of all presets hits',all.size,'hide presets',hide.map(p=>p.id).join(','),'->',hs.size,'; show-only presets',show.map(p=>p.id).join(',')||'none','->',ss.size);
