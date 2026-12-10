// Code preset: "=react" and "=code" over-match in real titles (corpus 1929 unique titles): reaction videos ("Tom Holland React Viral Video", "Foreigners React to X"), chemistry ("Does CuSO4 react with NaCl"), "IELTS Speaking CHEAT CODE".
const fs=require('fs'),path=require('path');const {build}=require('./vi-keyword-model.cjs');
const root=path.join(__dirname,'..','..');
const code=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).presets.find(p=>p.id==='code').keywords;
const kt=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const ktCode=[...kt.matchAll(/"([^"]*)"/g)].map(m=>m[1]);
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
const NO=['Tom Holland React Viral Video #tomholland #funny','Foreigners React to JAILER 2 | Part 3','Brits React to the US National Anthem','Indians React to ALL TRENDING SONGS','International Students React To Filipino Karaoke','Does CuSO4 react with NaCl? | Complex Chemistry','Walking a fish in public challenge: How do passersby react?','who did it best? #funny #reaction #react #meme','IELTS Speaking CHEAT CODE | Speak Fluently'];
const YES=['React JS Explained In 10 Minutes','React Crash Course','React in 100 Seconds','Learn React in 2 hours','Code review tips','Learn to code in 10 minutes'];
for(const [name,kws] of [['filters.json',code],['Presets.kt',ktCode.filter(k=>/^=(react|code)( |$)/.test(k)||/^=reactjs/.test(k))]]){
  const e=build(kws);
  for(const t of NO)chk(!e.decide(t),name+': does not hit "'+t+'"');
  for(const t of YES)chk(e.decide(t),name+': still hits "'+t+'"');
}
const pick=(a,re)=>a.filter(k=>re.test(k)).join('|');
chk(pick(ktCode,/^=react /)===pick(code,/^=react /)&&pick(ktCode,/^=code /)===pick(code,/^=code /),'Presets.kt and filters.json react/code entries identical');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
