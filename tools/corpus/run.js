const fs=require('fs'),path=require('path');
const root=process.argv[2];
const inj=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=inj.indexOf('function norm(s)'), b=inj.indexOf('function anyKw');
if(a<0||b<a)throw new Error('injection.js layout changed: norm/anyKw markers not found');
const f=new Function('CFG','function arr(x){return Array.isArray(x)?x:[];}'+inj.slice(a,b)+';return {norm:norm,parseKw:parseKw,kwMatches:kwMatches};')({keywords:[],hideChannels:[],showKeywords:[],showChannels:[]});
const pk=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const presets=[...pk.matchAll(/Preset\("(\w+)",\s*(true|false),\s*listOf\(([\s\S]*?)\)\)/g)].map(m=>({id:m[1],show:m[2]==='true',kws:[...m[3].matchAll(/"([^"]*)"/g)].map(x=>f.parseKw(x[1]))}));
const C=require(process.env.CORPUS||'./corpus.js');
const stripAcc=s=>s.normalize('NFD').replace(/\p{M}+/gu,'').replace(/[đĐ]/g,'d');
const match=(p,t)=>{const n=f.norm(t);return p.kws.find(k=>f.kwMatches(k,n))};
const verbose=process.argv.includes('-v');
let tot={};
for(const p of presets){
  let tp=0,fn=0,fp=0,tn=0,miss=[],fpl=[],inv=0;
  for(const [t,labels] of C){
    const want=labels.includes(p.id), k=match(p,t), got=!!k;
    if(got!==!!match(p,stripAcc(t))) inv++;
    if(want&&got)tp++; else if(want&&!got){fn++;miss.push(t)} else if(!want&&got){fp++;fpl.push(t+'  <= '+(k.mode+':'+k.text))} else tn++;
  }
  console.log(`${p.id.padEnd(6)} ${p.show?'SHOW':'HIDE'} recall ${(100*tp/(tp+fn)).toFixed(1)}% (${tp}/${tp+fn})  false-pos ${fp}/${fp+tn} = ${(100*fp/(fp+tn)).toFixed(2)}%  accent-invariance-breaks ${inv}`);
  if(verbose){miss.forEach(m=>console.log('   MISS',m));fpl.forEach(m=>console.log('   FP  ',m))}
}
console.log('titles',C.length);
