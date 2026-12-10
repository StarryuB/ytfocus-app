// Rotation focus restore: each text box (Home keywords; Topics name, keywords, channels via the shared Field)
// sits inside a Box(Modifier.focusRestorer()) group so focus and the IME survive a recreate (rotation).
// focusRestorer is allowed at exactly these two spots and nowhere else (keyboard-complete-test bans the other
// focus-hijack APIs). Run from repo root: node tools/rotation-focus-restore-test.js. Text only.
const fs=require('fs');const rd=f=>fs.readFileSync(f,'utf8');let f=0,ok=0;const ck=(n,c,d)=>{if(c)ok++;else{f++;console.log('FAIL '+n+(d?': '+d:''));}};
const hs=rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const kw=hs.slice(hs.indexOf('fun KeywordsPage('));
const bx=kw.indexOf('Box(Modifier.focusRestorer()) {');
ck('keywords box sits in a focusRestorer group', bx>=0 && bx<kw.indexOf('BasicTextField('));
const tp=rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
const fld=tp.slice(tp.indexOf('private fun Field('));
const fb=fld.indexOf('Box(Modifier.focusRestorer()) {');
ck('the shared Topics Field sits in a focusRestorer group', fb>=0 && fb<fld.indexOf('BasicTextField('));
const ed=tp.slice(tp.indexOf('fun TopicEditPage('), tp.indexOf('private fun Field('));
const sites=[...ed.matchAll(/Card \{ Field\(stringResource\(R\.string\.(topic_name|topic_keywords|topic_channels)\)/g)].map(m=>m[1]);
ck('Field serves exactly the three boxes: name, keywords, channels', sites.length===3 && new Set(sites).size===3, sites.join(','));
let all=0; for(const f of fs.readdirSync('app/src/main/java/com/ytfocus/app/ui')) if(f.endsWith('.kt')) all+=(rd('app/src/main/java/com/ytfocus/app/ui/'+f).match(/focusRestorer\(/g)||[]).length;
ck('focusRestorer stays at exactly the two groups', all===2, 'found '+all);
console.log((f?'FAILED':'PASSED')+' '+ok+' ok, '+f+' fail');process.exit(f?1:0);
