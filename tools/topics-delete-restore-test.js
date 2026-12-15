// Topic delete / restore lifecycle. Source pins (no JVM on the rig: NOT COMPILED, NOT RUN) plus the delete-cascade/Undo pins already in topics-delete-cascade-test.js (run it too).
// Answers: (1) a topic OWNS its keywords and channels (fields of Topic, stored in the one TOPICS json): delete removes them with it, nothing is orphaned; the global Block-by-keyword box (KEYWORDS pref) is a separate key and is never touched.
// (2) recreating a topic with the same name starts EMPTY: no name-keyed store exists, only Undo (5 s, memory, one slot) brings the old lists back. Names are not unique (canRestore looks at preset id only).
// (3) the live filter is compile(base, stored topics) on every prefs change: deleting the last Show-only topic removes showKeywords/showChannels at once, so Show-only stops filtering (no leftover state).
// (4) no default topic is seeded: a fresh install has none, any topic (preset or not) deletes the same way, zero topics is a normal state (empty list, Add and Presets rows, filter = global keywords only).
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),st=R('app/src/main/java/com/ytfocus/app/data/Settings.kt'),ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
chk(/data class Topic\([\s\S]*?val keywords: List<String>[\s\S]*?val channels: List<String>/.test(tp),'keywords and channels are fields of Topic (owned, no orphans)');
chk((st.match(/stringPreferencesKey\("/g)||[]).length>0&&/val TOPICS = stringPreferencesKey\("topics"\)/.test(st)&&/val KEYWORDS = stringPreferencesKey\(/.test(st),'topics and the global keyword box are two separate prefs keys');
const rb=tp.slice(tp.indexOf('fun removeById'),tp.indexOf('fun removeById')+260);
chk(!/KEYWORDS/.test(rb)&&!/KEYWORDS/.test(tp),'Topics.* never touches the global keyword box');
chk(!/KEYWORDS/.test(st.slice(st.indexOf('fun removeTopicById'),st.indexOf('fun removeTopicById')+500)),'removeTopicById writes TOPICS only');
chk(/it\.show\b/.test(tp.slice(tp.indexOf('fun compile'),tp.indexOf('fun compile')+300))&&/showKeywords = cap\(show\.asSequence\(\)/.test(tp)&&/showChannels = cap\(show\.asSequence\(\)/.test(tp),'show lists are built only from the enabled Show-only topics present in the list');
chk(/Topics\.compile\(c\.copy\(keywords = kw, whitelist = wl\), Topics\.fromJson\(p\.str\(TOPICS\)\)\)/.test(st),'the filter config is recompiled from the stored list on each prefs change (a delete takes effect at once)');
chk(!/fun canRestore[^\n]*name/.test(tp),'canRestore ignores the name (same-name topics allowed; only a repeated preset id blocks Undo)');
chk(!/seed|defaultTopics|DEFAULT_TOPICS|firstRun/i.test(tp+st.slice(st.indexOf('TOPICS')-200,st.indexOf('TOPICS')+4000)),'no default topic is seeded into TOPICS');
chk(!/preset[^\n]*cannot be deleted|if \(t\.preset\.isNotEmpty\(\)\)[^\n]*return/.test(ui.slice(ui.indexOf('topic_delete')-300,ui.indexOf('topic_delete')+400)),'the Delete row has no preset-only guard (a preset topic deletes like any other)');
chk(/internal object TopicUndo/.test(ui)&&/private var last: DeletedTopic\? = null/.test(ui),'Undo: one slot, in memory');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
