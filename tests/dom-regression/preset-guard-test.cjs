// Regression guard for preset false-positives fixed in 2c79c5d4 (algorithm), 34e927a5 (react, cheat code).
// Table: tests/dom-regression/preset-guard-titles.tsv  preset<TAB>hit|miss<TAB>title. Runs on filters.json AND Presets.kt keywords.
// --mutate: strips every "!" exclusion from those two sources and requires the table to go RED (proves the guard bites).
const fs=require('fs'),path=require('path');const {build}=require('./vi-keyword-model.cjs');
const root=path.join(__dirname,'..','..');
const J=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).presets;
const kt=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const K={};for(const m of kt.matchAll(/Preset\("(\w+)",\s*(true|false),\s*listOf\(([\s\S]*?)\)\)/g))K[m[1]]=[...m[3].matchAll(/"([^"]*)"/g)].map(x=>x[1]);
const rows=fs.readFileSync(path.join(__dirname,'preset-guard-titles.tsv'),'utf8').split('\n').filter(l=>l&&l[0]!='#').map(l=>l.split('\t'));
const mutate=process.argv.includes('--mutate');
const strip=k=>k.split(' ').filter(w=>!w.startsWith('!')).join(' ');
let bad=0;
for(const [name,get] of [['filters.json',id=>J.find(p=>p.id===id).keywords],['Presets.kt',id=>K[id]]]){
  const cache={};
  for(const [id,want,title] of rows){
    const kws=get(id).map(k=>mutate?strip(k):k);
    const e=cache[id]||(cache[id]=build(kws));
    if(e.decide(title)!==(want==='hit')){bad++;if(!mutate)console.log('FAIL',name,id,want,title)}
  }
}
if(mutate){console.log('mutation (exclusions stripped): '+bad+' rows red');process.exit(bad>=10?0:1)}
console.log(bad?'FAILED '+bad:'PASS ('+rows.length+' rows x2 sources)');process.exit(bad?1:0);
