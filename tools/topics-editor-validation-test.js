// Topic editor validation at the edges (empty name, duplicate name, empty keyword lines, the 100 boundary). Source pins: no JVM on the rig.
// Real defect: delete at 100 -> list is 99 -> Add one (100) -> Undo: Topics.insertAt refuses at the cap, TopicsUi cleared the Undo row anyway,
// so the deleted topic was dropped silently (TopicUndoPersistModelTest.gapUndoAtTheTopicCapDropsTheDeletedTopicSilently pins the model side).
// Chosen fix, same as the Add/Presets cap fix: the Undo row is not offered while the list is full (no new string); nothing is lost silently.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),kt=R('app/src/main/java/com/ytfocus/app/inject/KeywordText.kt');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
// --- the defect
const undoAt=ui.indexOf('undo?.let { u ->');
chk(/if\s*\(\s*!full\s*\)\s*undo\?\.let/.test(ui)||/Topics\.canRestore\(topics, it\.topic\)/.test(ui),'Undo row is not offered while the list is full');
const fullAt=ui.indexOf('val full = Topics.atCap(topics.size)');
chk(fullAt>0&&fullAt<undoAt,'full is computed before the Undo row');
// --- pins of behaviour that already holds (what the app does today)
chk(/fun displayName\(name: String, default: String\): String = KeywordText\.cleanName\(name\)\.ifEmpty \{ default \}/.test(tp),'empty/blank name: rows show the default name (Topics.kt displayName)');
chk(/fun lines\(s: String\)[^\n]*\.filter \{ it\.isNotEmpty\(\) \}/.test(kt),'empty keyword lines are dropped on save (KeywordText.lines)');
chk(/fun append\(json: String\?, t: Topic\)[^\n]*l\.size >= MAX_TOPICS\) return toJson\(l\)/.test(tp),'append refuses at the cap');
chk(/fun insertAt\([^\n]*\n[^\n]*\n\s*if \(!canRestore\(l, t\)\) return toJson\(l\)/.test(tp)&&/fun canRestore\(l: List<Topic>, t: Topic\): Boolean = !atCap\(l\.size\)/.test(tp),'insertAt refuses at the cap (via canRestore)');
chk(!/equals\(ignoreCase = true\)/.test(tp.slice(tp.indexOf('fun append'),tp.indexOf('private fun fresh'))),'duplicate custom names are allowed on append (only ids are made unique; addPreset renames "X 2")');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
