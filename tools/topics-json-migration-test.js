// Topics JSON in prefs: what the 55 scenarios in tests/fixtures/topics-store-vectors.json (Kotlin TopicsStoreVectorsTest, NOT RUN: no JVM) do not say in words. Source pins (NOT COMPILED, NOT RUN).
// Already covered by the vectors: unreadable (torn / not json / object / deep nesting) never overwritten, missing fields default, unknown fields ignored, BOM, ids, 200-cp name cut (1000 chars -> 200, never inside a ZWJ emoji), NFD and emoji round trip.
// Pinned here: (1) unreadable JSON does not crash: parse catches Throwable, fromJson = no topics, the filter fails open for topics (global keywords stay); nothing is deleted, but the screen looks like zero topics and Add / preset "+" do nothing (writers return -1 / skip), with no notice.
// (2) downgrade: a newer app's extra fields are ignored on read and DROPPED on the next write (toJson writes exactly name, show, enabled, keywords, channels, preset, id). (3) there is no format version and no migration: the format is the 7 keys with defaults.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),st=R('app/src/main/java/com/ytfocus/app/data/Settings.kt'),ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
chk(/catch \(_: Throwable\) \{ null \}/.test(tp),'parse catches Throwable (deep nesting StackOverflowError too): no crash');
chk(/fun fromJson\(s: String\?\): List<Topic> = parse\(s\) \?: emptyList\(\)/.test(tp),'display and filter read unreadable JSON as no topics');
chk(/private fun unreadable\(cur: String\?\): Boolean = Topics\.parse\(cur\) == null/.test(st)&&(st.match(/if \(unreadable\(cur\)\) return@edit|if \(!unreadable\(cur\)\)/g)||[]).length>=8,'every topic writer checks unreadable first and leaves the stored text alone');
chk(/if \(i >= 0\) \{ addFailed = false; open\(i\) \} else addFailed = true/.test(ui),'Add with an unreadable store (-1) opens nothing, no crash, and says so in one line');
chk(!/topics_unreadable|topics_corrupt|topics_broken|topics_repair/.test(R('app/src/main/res/values/strings.xml')),'no notice string for an unreadable store (proposal)');
const tj=tp.slice(tp.indexOf('fun toJson'),tp.indexOf('fun toJson')+420);
const keys=[...tj.matchAll(/\.put\("(\w+)"/g)].map(m=>m[1]).join(',');
chk(keys==='name,show,enabled,keywords,channels,preset,id','toJson writes exactly the 7 keys (unknown newer fields are dropped on the next write): '+keys);
chk(!/"version"|"v"\b|schema|migrat/i.test(tp),'no format version or migration in Topics.kt');
chk(/o\.optBoolean\("show", false\), o\.optBoolean\("enabled", true\)/.test(tp),'missing show = Hide (false), missing enabled = On (true)');
chk(/fun str\(k: String, n: Int\): String = capCp\(\(o\.opt\(k\) as\? String\) \?: "", n\)/.test(tp),'non-string name/preset/id read as empty; name cut at MAX_NAME_CHARS (200)');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
