// Adding a preset. Source pins (NOT COMPILED, NOT RUN: no JVM on the rig).
// Answers: (1) a preset is ONE topic (Preset = id, show, keywords), added by append: it never merges into or replaces another topic, and never touches the global keyword box (KEYWORDS) or any user topic; it cannot lose user keywords.
// (2) same name: addPreset renames to "Name 2", "Name 3" (case-insensitive) so it never collides with a custom topic; only a repeated preset id blocks it. A manual Add (append) does not check names: duplicate names are allowed.
// (3) at the cap: addPreset returns the list unchanged (nothing partial: a preset is one topic, 99 -> 100 works, 100 refuses); the UI hides the Presets and Add rows at the cap, so no tap that does nothing.
// (4) overlap with the global box: compile puts both in kws; dedupeSeq keeps the first spelling (global box first), the preset line counts once. Hide preset: same effect as the global line. Show-only preset line also in the global box: Hide wins (cardBlocked).
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),st=R('app/src/main/java/com/ytfocus/app/data/Settings.kt'),ps=R('app/src/main/java/com/ytfocus/app/inject/Presets.kt'),inj=R('app/src/main/assets/injection.js');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
const ap=tp.slice(tp.indexOf('fun addPreset'),tp.indexOf('fun addPreset')+700);
chk(/data class Preset\(val id: String, val show: Boolean, val keywords: List<String>\)/.test(ps),'a Preset is one topic: id, mode, keywords');
chk(/return toJson\(l \+ fresh\(l, Topic\(n, p\.show, true, p\.keywords, preset = p\.id\)\)\)/.test(ap)&&!/replaceAt|replaceById|map \{/.test(ap),'addPreset only appends one new topic; existing topics are not edited');
chk(!/KEYWORDS/.test(ap)&&/Topics\.addPreset\(cur, name, p\)/.test(st)&&!/KEYWORDS/.test(st.slice(st.indexOf('fun addPreset'),st.indexOf('fun addPreset')+300)),'addPreset does not touch the global keyword box');
chk(/l\.any \{ it\.preset == p\.id \} \|\| l\.size >= MAX_TOPICS\) return toJson\(l\)/.test(ap),'blocked by repeated preset id or the cap: list returned unchanged (no partial add)');
chk(/while \(l\.any \{ it\.name\.equals\(n, ignoreCase = true\) \}\) n = "\$base \$\{\+\+k\}"/.test(ap),'name clash with any topic: " 2", " 3" suffix, case-insensitive');
const apd=tp.slice(tp.indexOf('fun append'),tp.indexOf('fun append')+330);
chk(!/name/.test(apd.replace(/fun append[^\n]*stored/,'')),'manual Add (append) has no name uniqueness check');
chk(/val full = Topics\.atCap\(topics\.size\)/.test(ui)&&/if \(!full\)/.test(ui),'UI: Presets and Add rows are shown only when not at the cap');
chk(/val have = topics\.any \{ it\.preset == p\.id \}/.test(ui)&&/action = if \(have\) null/.test(ui),'a preset already present shows the tick and its row does nothing');
chk(/KeywordText\.dedupeSeq\(src\)/.test(tp)&&/base\.keywords\.asSequence\(\) \+ hide\.asSequence/.test(tp),'compile: global box lines first, then Hide topics; repeats count once');
const cb=inj.slice(inj.indexOf('function cardBlocked'),inj.indexOf('function cardBlocked')+500);
/* The accent rule moved both halves to anyOf2 (folded + exact forms); only the names change, the order it watches is
   the same: a hide keyword is decided before Show-only. */
chk(cb.indexOf('anyOf2(kws')>0&&cb.indexOf('anyOf2(kws')<cb.indexOf('anyOf2(showKw'),'a hide keyword (global or Hide topic) is judged before Show-only');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
