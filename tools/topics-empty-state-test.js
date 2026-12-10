// Topics screen with zero topics (fresh install, or all deleted). Source pins (NOT COMPILED, NOT RUN: no JVM on the rig).
// Answers: no topic -> no list card and no empty-text string exists; the screen shows the Presets section (4 rows, "+") and the "Add topic" card, so it is never blank. The first add (preset or Add) makes the list card appear on the next topics emission
// (the empty state is just "no card": nothing to dismiss). Deleting the last topic goes back to it, Undo row on top for 5 s (focus moves to the Add row when the Undo row expires with an empty list). "Empty" / "Trống" is the per-ROW label of a topic with no keywords/channels.
// Glossary parity: Topic=Chủ đề, Preset=Mẫu có sẵn, Show only=Chỉ hiện, Undo=Hoàn tác (docs/GLOSSARY.vi.md) against both strings.xml.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),en=R('app/src/main/res/values/strings.xml'),vi=R('app/src/main/res/values-vi/strings.xml'),gl=R('docs/GLOSSARY.vi.md');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
const s=(x,k)=>{const m=x.match(new RegExp('<string name="'+k+'">([^<]*)</string>'));return m&&m[1]};
chk(/if \(topics\.isNotEmpty\(\)\) Card \{/.test(ui),'the list card is drawn only when there are topics');
chk(/if \(!full\) Section\(stringResource\(R\.string\.topics_presets\)\)/.test(ui)&&/if \(!full\) Card \{\s*Entry\(stringResource\(R\.string\.topics_add\)/.test(ui),'Presets and Add rows are drawn whenever not at the cap (so zero topics is not blank)');
chk(/if \(topicsState == null\) return@PageScaffold/.test(ui),'frame (title, back) stays while the store is still reading');
chk(/if \(topics\.isEmpty\(\)\) addFocus\.requestFocus\(\)/.test(ui),'Undo row expiry with an empty list moves focus to Add');
chk(!/topics_empty|no_topics|topics_none/.test(en+vi+ui),'no dedicated "no topics" string exists (by design: Presets + Add are the empty state)');
chk(/t\.keywords\.isEmpty\(\) && t\.channels\.isEmpty\(\)\) stringResource\(R\.string\.topic_empty\)/.test(ui),'"Empty" is the row label of a topic without lines');
for(const k of ['topics_title','topics_add','topics_presets','topic_empty','topic_off','topic_deleted','topic_undo','topic_mode_show','topic_mode_hide','topic_hint','preset_state_add','preset_state_added']){
  const e=s(en,k),v=s(vi,k);chk(e&&v&&e!==v,'EN and VI both present and translated: '+k);
  chk((e||'').split('%').length===(v||'').split('%').length,'same number of format args: '+k);}
const row=(k)=>new RegExp('\\| '+k+' \\| ([^|]+) \\|').exec(gl);
chk(row('Topic')&&row('Topic')[1].trim()===s(vi,'topics_title'),'glossary Topic = VI topics_title');
chk(row('Preset')&&row('Preset')[1].trim()===s(vi,'topics_presets'),'glossary Preset = VI topics_presets');
chk(row('Show only')&&row('Show only')[1].trim()===s(vi,'topic_mode_show'),'glossary Show only = VI topic_mode_show');
chk(row('Undo')&&row('Undo')[1].trim()===s(vi,'topic_undo'),'glossary Undo = VI topic_undo');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
