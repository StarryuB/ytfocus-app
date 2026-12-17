// Topic toggles: `enabled` (editor switch "On", Toggle topic_on) and `show` (mode radio: Show only = true, Hide = false). Source pins (no JVM on the rig).
// Findings, each pinned below: both fields feed the LIVE filter (Topics.compile via Settings.configFlow -> YtVpnService.followConfig -> FilterConfig), not only the UI;
// enabled=false: the topic contributes nothing; show=true: its lines go to the show-only lists, show=false: to hide lists; both are stored in the topics JSON and survive restart;
// a toggle writes by id (replaceById), so it cannot land on another topic, and an Undo snapshot of a deleted topic is a separate copy that a toggle never touches.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),st=R('app/src/main/java/com/ytfocus/app/data/Settings.kt'),ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),vpn=R('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
const comp=tp.slice(tp.indexOf('fun compile('));
chk(/val on = topics\.filter \{ it\.enabled \}/.test(comp),'compile: disabled topics are dropped before any list is built (enabled=false stops filtering at once)');
chk(/val hide = on\.filter \{ !it\.show \}/.test(comp)&&/val show = on\.filter \{ it\.show \}/.test(comp),'compile: show=false -> hide lists, show=true -> show-only lists');
chk(/keywords = cap\(base\.keywords\.asSequence\(\) \+ hide\.asSequence\(\)\.flatMap \{ it\.keywords/.test(comp)&&/hideChannels = cap\(hide[^\n]*channels/.test(comp)&&/showKeywords = cap\(show[^\n]*keywords/.test(comp)&&/showChannels = cap\(show[^\n]*channels/.test(comp),'compile: keywords AND channels of a topic follow its mode');
chk(/Topics\.compile\(c\.copy\(keywords = kw, whitelist = wl\), Topics\.fromJson\(p\.str\(TOPICS\)\)\)/.test(st),'the effective Config is recompiled from the stored topics on every DataStore change (no restart, no manual rebuild)');
chk(/followConfig\(sc, Settings\.configFlowStrict\(this@YtVpnService\)\)/.test(vpn),'the running VPN service follows that flow: the proxy filter is updated live');
chk(/put\("show", t\.show\)\.put\("enabled", t\.enabled\)/.test(tp),'show and enabled are written to the stored JSON (persist across restart)');
chk(/o\.optBoolean\("show", false\), o\.optBoolean\("enabled", true\)/.test(tp),'read back from JSON; a missing field means Hide and On');
chk(/patch \{ it\.copy\(show = true \)\}|patch \{ it\.copy\(show = true\) \}/.test(ui)&&/patch \{ it\.copy\(show = false\) \}/.test(ui)&&/patch \{ s -> s\.copy\(enabled = it\) \}/.test(ui),'editor toggles patch only their own field');
chk(/fun patch\(f: \(Topic\) -> Topic\) = scope\.launch \{ if \(!Settings\.updateTopicById\(ctx, tid, f\)\) saveFailed = true \}/.test(ui)&&/replaceById\(cur, id, f\)/.test(st),'toggles write by topic id (cannot hit another topic after delete/Undo/add)');
chk(/enabled = t\.enabled \|\| t\.keywords\.isNotEmpty\(\) \|\| t\.channels\.isNotEmpty\(\)/.test(ui),'an empty topic cannot be switched On (it could only mean "show only nothing")');
chk(/fun replaceById[\s\S]{0,200}if \(i >= 0\) l\[i\] = f\(l\[i\]\)\.copy\(id = l\[i\]\.id\)/.test(tp),'a toggle for a gone id (deleted, Undo pending) changes nothing');
chk(/val gone = Topics\.mergeText\(t,/.test(ui)&&/TopicUndo\.push\(gone, at/.test(ui),'the Undo slot holds a snapshot taken at delete time: later toggles elsewhere do not alter it, and Undo restores its enabled/show as they were');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
