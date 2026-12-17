// Topics page at the 100-topic cap: Add did nothing, silently (Settings.addTopic returns -1). Chosen fix: hide the Add row and the Presets section at the cap (no new strings).
// Source pin on TopicsUi.kt + Topics.kt (no JVM on the rig, so the Kotlin is read, not run).
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const ui=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),'utf8');
const tp=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Topics.kt'),'utf8');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
chk(/fun\s+atCap\s*\(\s*n\s*:\s*Int\s*\)\s*(:\s*Boolean\s*)?=\s*n\s*>=\s*MAX_TOPICS/.test(tp),'Topics.atCap(n) = n >= MAX_TOPICS');
chk(/val\s+full\s*=\s*Topics\.atCap\(\s*topics\.size\s*\)/.test(ui),'TopicsPage computes full from topics.size');
const presets=ui.indexOf('Section(stringResource(R.string.topics_presets))'), add=ui.indexOf('Entry(stringResource(R.string.topics_add)');
const guarded=(i)=>{const pre=ui.slice(Math.max(0,i-160),i);return /if\s*\(\s*!full\s*\)/.test(pre)};
chk(presets>0&&guarded(presets),'Presets section is behind if (!full)');
chk(add>0&&guarded(add),'Add row is behind if (!full)');
/* 2026-12-17: the owner chose the one line, so the cap now has a string; it must name the limit from MAX_TOPICS */
chk(/R\.string\.topics_full, Topics\.MAX_TOPICS/.test(ui),'the cap line names the limit from Topics.MAX_TOPICS');
const sd=fs.readFileSync(path.join(root,'app/src/main/res/values/strings.xml'),'utf8');
chk(/name="topics_full"/.test(sd),'the cap string exists in strings.xml');
// the model the UI relies on: Settings.addTopic still refuses at the cap
chk(/if \(count >= Topics\.MAX_TOPICS\) return@edit/.test(fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/data/Settings.kt'),'utf8')),'Settings.addTopic writes nothing and returns -1 at the cap (backstop; n is set only after the write, 7d73a6c5)');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
