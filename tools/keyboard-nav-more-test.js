// a11y-ime-and-keyboard-nav-more: Setup wizard, Settings, text boxes. Every control is reachable by Tab/D-pad and activated by Enter/Space, Back closes the right layer, IME actions are set on purpose. Source model; no hardware keyboard, no IME, no device.
const fs=require('fs'),path=require('path');const app=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app');
const rd=p=>fs.readFileSync(path.join(app,p),'utf8');
const strip=s=>s.split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n');
const setup=rd('ui/SetupScreen.kt'),settings=rd('ui/SettingsScreen.kt'),topics=rd('ui/TopicsUi.kt'),home=rd('ui/HomeScreen.kt'),main=rd('MainActivity.kt'),nb=rd('NavBack.kt'),fr=rd('ui/FocusRing.kt'),pg=rd('ui/Page.kt');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
// Setup: controls per step, from the source
const view=setup.slice(setup.indexOf('when (step) {'),setup.indexOf('/** The refusal line is stale'));
const steps={};for(const m of view.matchAll(/\n\s{12}(\d|else) -> \{?([\s\S]*?)(?=\n\s{12}(?:\d|else) ->|\n\s{8}\}\n\s{4}\}\n\})/g))steps[m[1]]=m[2];
const ctl=s=>[...s.matchAll(/\b(BigButton|Action)\(stringResource\(R\.string\.(\w+)\)\)/g)].map(x=>x[1]+':'+x[2]);
const got=Object.fromEntries(Object.entries(steps).map(([k,v])=>[k,ctl(v)]));
ck('Setup has 3 steps in the source ('+Object.keys(steps).join(',')+')',['1','2','3'].every(k=>got[k])&&!got['4']);
ck('every step starts with its BigButton (first stop of Tab), then the optional skip Action',['1','2','3'].every(k=>got[k]&&got[k][0]&&got[k][0].startsWith('BigButton:')));
ck('steps 1 and 2 offer skip (the wizard can always leave; screen 2\'s key is setup_skip_cert); 3 offers retry and settings actions when refused',['1','2'].every(k=>got[k].some(x=>x==='Action:setup_skip'||x==='Action:setup_skip_cert'))&&got['3'].includes('Action:vpn_try_again'));
ck('Setup controls: '+JSON.stringify(got),true);
ck('a step change from the keyboard hands focus to the new first control (focusRequester on the column, LaunchedEffect(step), key preview)',/LaunchedEffect\(step\) \{ if \(keyUsed\) runCatching \{ primary\.requestFocus\(\) \} \}/.test(setup)&&/focusRequester\(primary\)\.onPreviewKeyEvent \{ keyUsed = true; false \}/.test(setup));
ck('Setup preview handler returns false: it never consumes Tab, Enter or Space',/onPreviewKeyEvent \{ keyUsed = true; false \}/.test(setup));
// Settings
ck('Settings rows: topics, one row per language in Languages.all, reset and the Undo row, all Entry with action (clickable, Enter and Space work)',(strip(settings).match(/Entry\(/g)||[]).length===4&&(strip(settings).match(/action = /g)||[]).length===4&&/Languages\.all\.forEachIndexed/.test(strip(settings)));
ck('Settings focus hand-offs: Undo row takes focus when it opens; Reset row when it closes; picked language after recreate',/LaunchedEffect\(undoOpen\) \{ if \(undoOpen\) runCatching \{ undoFocus\.requestFocus\(\) \} \}/.test(settings)&&/LaunchedEffect\(toReset\) \{ if \(toReset\) \{ runCatching \{ resetFocus\.requestFocus\(\) \}/.test(settings)&&/langFocus\.requestFocus/.test(settings));
// Back tiers
ck('system Back: Home and Setup are the root (no handler, Back leaves the app); every other screen has one',/BackHandler\(enabled = screen != "home" && screen != "setup"\)/.test(main));
const names=[...main.matchAll(/"(\w+)" -> /g)].map(m=>m[1]).filter(x=>!['home','setup'].includes(x));
ck('screens with a back: '+names.join(',')+' (7)',names.length>=7);
ck('NavBack tiers: topic -> topics, cert -> where it was opened, the rest -> home',/"topic" -> "topics"/.test(nb)&&/"cert" -> if \(certFrom == "status"\) "status" else "home"/.test(nb)&&/else -> "home"/.test(nb));
ck('PageScaffold registers its own BackHandler when it has a back (innermost one wins over MainActivity)',/if \(back != null\) BackHandler\(onBack = back\)/.test(pg));
ck('pages with a text box pass leave (flush, then back) to PageScaffold: Keywords and Topic editor, so system Back and Esc both save the last word',/PageScaffold\(stringResource\(R\.string\.keywords_title\), leave\) \{\n/.test(home)&&/PageScaffold\(stringResource\(R\.string\.topic_edit_title\), leave\) \{\n/.test(topics));
// IME actions
const t=strip(topics);
// the Done action also drops the saved focus slot (lane/topic-done-slot-fix): a rotation after Done must not take the cursor back
ck('Topic name box: singleLine, ImeAction.Done, Done releases focus; the 2 multi-line boxes use ImeAction.Default (Enter = new line, one keyword per line)',/imeAction = if \(singleLine\) androidx\.compose\.ui\.text\.input\.ImeAction\.Done else androidx\.compose\.ui\.text\.input\.ImeAction\.Default/.test(t)&&/onDone = \{ focus\.clearFocus\(\); if \(slot\.value == label\) slot\.value = "" \}/.test(t)&&/Field\(stringResource\(R\.string\.topic_name\), name, 1, singleLine = true\)/.test(t));
const kb=strip(home).slice(strip(home).indexOf('fun KeywordsPage'));
ck('Keywords box: multi-line (minLines 4, maxLines 12), no imeAction set on purpose (default = new line); Esc and Back release it',/minLines = 4/.test(kb)&&/maxLines = 12/.test(kb)&&!/imeAction/.test(kb));
// physical keys
ck('Tab / Shift+Tab leave a text box and Esc releases it (fieldKeys, KeyDown only)',/Key\.Tab -> \{ focus\.moveFocus\(if \(it\.isShiftPressed\) FocusDirection\.Previous else FocusDirection\.Next\); true \}/.test(fr)&&/Key\.Escape -> \{ (EscGate\.released = true; )?focus\.clearFocus\(\)/.test(fr));
ck('Enter in a multi-line box is not intercepted (no Key.Enter handler anywhere in ui)',!/Key\.(Enter|NumPadEnter)/.test(strip(fs.readdirSync(path.join(app,'ui')).filter(f=>f.endsWith('.kt')).map(f=>rd('ui/'+f)).join('\n'))));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
