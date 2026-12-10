// Code preset: "algorithm"/"algorithms" must not hide or keep social-media "algorithm" talk, but must still catch programming algorithms.
// RED source: Kotlin PresetCorpusTest/PresetCorpusLargeTest ("The YouTube algorithm explained for creators" want=[] got=[code]) after 8d895fa7 added the bare entry.
const fs=require('fs'),path=require('path');const {build}=require('./vi-keyword-model.cjs');
const root=path.join(__dirname,'..','..');
const code=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).presets.find(p=>p.id==='code').keywords;
const kt=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const ktAlg=[...kt.matchAll(/"(algorithms?[^"]*)"/g)].map(m=>m[1]);
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
for(const [name,kws] of [['filters.json',code],['Presets.kt',[...kt.matchAll(/"([^"]*)"/g)].map(m=>m[1]).filter(k=>code.includes(k)||/^algorithm/.test(k))]]){
  const e=build(kws);
  for(const t of ['The YouTube algorithm explained for creators','The YouTube algorithms explained','Instagram algorithm explained: grow followers','TikTok algorithm 2026 how it works'])chk(!e.decide(t),name+': does not hit "'+t+'"');
  for(const t of ['Sorting algorithm tutorial','Why learn Data Structures and Algorithms?','Dijkstra algorithm explained step by step','Graph algorithms full course'])chk(e.decide(t),name+': still hits "'+t+'"');
}
chk(ktAlg.length>=2,'Presets.kt has the algorithm entries ('+ktAlg.join(' | ')+')');
chk(JSON.stringify(ktAlg.slice(0,2))===JSON.stringify(code.filter(k=>/^algorithm/.test(k)).slice(0,2)),'Presets.kt and filters.json algorithm entries are identical');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
