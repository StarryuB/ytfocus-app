// Delete + Undo of a topic with many keywords/channels: what comes back, preset origin, restart. Source pins (no JVM on the rig).
// Answers pinned: (1) the deleted copy is the editor's text through Topics.mergeText (id, show, enabled, preset kept; keyword/channel ORDER kept, trimmed + deduped by KeywordText) and goes back at the index removeTopicById returned (Topics.insertAt, clamped);
// (2) deleting a preset topic frees the preset: the Presets row reads "+" again (TopicsUi `have`), no other topic is touched (no cascade);
// (3) Undo is in memory only (TopicUndo), a process restart drops it, by design (5 s window, one slot);
// (4) DEFECT: delete preset topic -> tap the preset "+" -> Undo = two topics with the same preset id (addPreset refuses that, insertAt did not), the same silent-drop class as the cap.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
chk(/val gone = Topics\.mergeText\(t, TopicText\(name, lines\(kw\), lines\(ch\)\)\)/.test(ui),'delete keeps the editor text via mergeText(stored topic, text): id, show, enabled, preset come from the stored topic');
chk(/TopicUndo\.push\(gone, at, System\.currentTimeMillis\(\)\)/.test(ui)&&/val at = Settings\.removeTopicById/.test(ui),'Undo remembers the index removeTopicById returned');
chk(/private var last: DeletedTopic\? = null/.test(ui)&&!/DataStore|SharedPreferences|rememberSaveable/.test(ui.slice(ui.indexOf('internal object TopicUndo'),ui.indexOf('internal object LastEdited'))),'Undo is in memory only (lost on process restart, 5 s window, one slot)');
chk(/val have = topics\.any \{ it\.preset == p\.id \}/.test(ui),'deleting a preset topic makes the Presets row offer "+" again');
chk(/fun removeById\(json: String\?, id: String\)[^\n]*filter \{ it\.id != id \}/.test(tp),'delete removes only that topic (no cascade)');
// the defect
chk(/fun canRestore\(l: List<Topic>, t: Topic\): Boolean\s*=\s*!atCap\(l\.size\)\s*&&\s*\(t\.preset\.isEmpty\(\)\s*\|\|\s*l\.none \{ it\.preset == t\.preset \}\)/.test(tp),'Topics.canRestore: not at the cap and no topic with the same preset id');
chk(/if \(!canRestore\(l, t\)\) return toJson\(l\)/.test(tp.slice(tp.indexOf('fun insertAt'),tp.indexOf('fun removeAt'))),'insertAt refuses a restore that canRestore refuses (backstop)');
chk(/if \(undo\?\.let \{ Topics\.canRestore\(topics, it\.topic\) \} == true\) undo\?\.let \{ u ->/.test(ui),'Undo row is offered only when canRestore');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
