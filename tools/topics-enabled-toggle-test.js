// Enabled toggle: what topics-toggle-semantics-test.js (compile drops disabled topics, by-id writes) does not say. Source pins + JS port of compile for the flip sequence (SIMULATION). Kotlin NOT COMPILED, NOT RUN.
// Answers: (1) the switch writes the ABSOLUTE new value (patch { copy(enabled = it) }), never "flip", so 20 fast taps end on the last value whatever the order of concurrent edits would otherwise suggest; each tap is ONE DataStore edit (no debounce: only text has one, 300 ms) = 20 taps, 20 writes of the prefs file.
// (2) every write re-emits the Config (Settings.toConfig reads the stored list) and followConfig applies each one: Show-only off takes effect on the next emission, no restart. (3) the list screen has no switch (rows show "Off" read from the stored topic), so editor and list cannot disagree: both read topicsFlow.
// (4) the cap does not lock a toggle (replaceById has no cap check; a cap only blocks adds). The only lock is "turn ON an empty topic" (disabled with topic_on_disabled; an On topic can always be turned off).
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const tp=R('app/src/main/java/com/ytfocus/app/inject/Topics.kt'),ui=R('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),st=R('app/src/main/java/com/ytfocus/app/data/Settings.kt');
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
chk(/patch \{ s -> s\.copy\(enabled = it\) \}/.test(ui),'the switch writes the absolute new value, not a flip');
chk(/fun patch\(f: \(Topic\) -> Topic\) = scope\.launch \{ if \(!Settings\.updateTopicById\(ctx, tid, f\)\) saveFailed = true \}/.test(ui),'one launch = one by-id edit per tap, no debounce on mode / On-Off');
const rb=tp.slice(tp.indexOf('fun replaceById'),tp.indexOf('fun replaceById')+420);
chk(!/atCap|MAX_TOPICS/.test(rb),'replaceById has no cap check: a toggle works at 100 topics');
chk(/enabled = t\.enabled \|\| t\.keywords\.isNotEmpty\(\) \|\| t\.channels\.isNotEmpty\(\)/.test(ui),'switch is locked only for turning ON a topic with no lines (can always turn off)');
chk(/Topics\.compile\(c\.copy\(keywords = kw, whitelist = wl\), Topics\.fromJson\(p\.str\(TOPICS\)\)\)/.test(st)&&/flow\.collect \{ pause = 250L; apply\(it\) \}/.test(st),'each stored change re-compiles and is applied by followConfig (no restart)');
chk(!/Switch|Toggle\(/.test(ui.slice(ui.indexOf('fun TopicsPage'),ui.indexOf('fun TopicEditPage'))),'the list screen has no switch; it shows "Off" from the stored topic');
chk(/if \(t\.enabled\) "›" else stringResource\(R\.string\.topic_off\)/.test(ui),'list row reads enabled from the same stored list as the editor');
// flip sequence: final state equals the last absolute write, filter lists follow
const compile=ts=>{const on=ts.filter(t=>t.enabled);return {show:[].concat(...on.filter(t=>t.show).map(t=>t.keywords)),hide:[].concat(...on.filter(t=>!t.show).map(t=>t.keywords))}};
let t={show:true,enabled:true,keywords:['python']};let s=[];for(let i=0;i<20;i++){t={...t,enabled:i%2===1};s.push(compile([t]).show.length)}
chk(t.enabled===true&&s[18]===0&&s[19]===1,'20 absolute writes end on the last value; Show-only lines present only while enabled');
chk(compile([{...t,enabled:false}]).show.length===0&&compile([{...t,enabled:false}]).hide.length===0,'disabled Show-only topic: no show lines, so Show-only is off');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
