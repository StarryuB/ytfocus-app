// UX round 8 (topics-ux): preset show-only labels, topic_hint, empty-topic guard, KeywordsPage lint.
// Source-text test (gradle paused on rig-a). Fails until the lane implements the four items.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
const en=read('app/src/main/res/values/strings.xml'),vi=read('app/src/main/res/values-vi/strings.xml');
const tui=read('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),home=read('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
// (1) preset show-only label "Only show: X" EN / "Chỉ hiện: X" VI; presets default untouched
ok(/name="preset_only_show">Only show: %1\$s</.test(en),'EN preset_only_show = "Only show: %1$s"');
ok(/name="preset_only_show">Chỉ hiện: %1\$s</.test(vi),'VI preset_only_show = "Chỉ hiện: %1$s"');
ok(/if \(p\.show\) stringResource\(R\.string\.preset_only_show, name\)/.test(tui),'preset row title uses preset_only_show for show presets');
// Home Topics row "Only: N"
ok(/name="topics_only">Only: %1\$d</.test(en),'EN topics_only = "Only: %1$d"');
ok(/name="topics_only">/.test(vi),'VI topics_only present');
ok(/R\.string\.topics_only/.test(home),'HomeScreen Topics row uses topics_only');
// (2) topic_hint
ok(/name="topic_hint">Show only keeps videos matching any topic\.</.test(en),'EN topic_hint replaced');
ok(/name="topic_hint">Chỉ hiện giữ lại video khớp với bất kỳ chủ đề nào\.</.test(vi),'VI topic_hint replaced');
// (3) empty-topic guard
ok(/name="topic_empty">Empty</.test(en),'EN topic_empty = "Empty"');
ok(/name="topic_empty">Trống</.test(vi),'VI topic_empty = "Trống"');
ok(/R\.string\.topic_empty/.test(tui),'topic list row uses topic_empty');
ok(/enabled = t\.enabled \|\| t\.keywords\.isNotEmpty\(\) \|\| t\.channels\.isNotEmpty\(\)/.test(tui),'On toggle blocked when 0 keywords and 0 channels');
// (4) KeywordsPage lint, exactly one line
ok(/internal fun KeywordWarnings\(text: String, max: Int = 3, includeOver: Boolean = true\)/.test(tui),'KeywordWarnings internal with max/includeOver params');
ok(/KeywordWarnings\(kwText, max = 1, includeOver = false\)/.test(home),'KeywordsPage calls KeywordWarnings(kwText, max = 1, includeOver = false)');
const kwCalls=(home.match(/KeywordWarnings\(/g)||[]).length;
ok(kwCalls===1,'exactly one KeywordWarnings call in HomeScreen.kt, got '+kwCalls);
// no UUID ids
ok(!/uuid/i.test(tui+home),'no UUID added');
if(fail){console.log(fail+' FAILED');process.exit(1)}console.log('ALL GREEN');
