const fs=require('fs');
const src=fs.readFileSync('injection.js','utf8');
const a=src.indexOf('function norm(s)'), b=src.indexOf('function anyOf');
const f=new Function('var CFG={keywords:[]};'+src.slice(a,b)+'; return {parseKw,kwMatches,norm};')();
const d=JSON.parse(fs.readFileSync(process.argv[2],'utf8'));
const out=d.pairs.map(([t,k])=>{const p=f.parseKw(k); return p===null?null:(f.kwMatches(p,f.norm(d.titles[t]))?1:0);});
fs.writeFileSync(process.argv[3],JSON.stringify(out));
