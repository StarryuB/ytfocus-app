// setup-focus: (1) the Setup wizard hands keyboard focus to the new step's first button when the step was changed from the keyboard (touch users get no ring); (2) Space only activates a row that saw the Space KeyDown (focus moving away while Space is held does not fire the next row). Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const ui=path.join(R,'app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const su=rd('SetupScreen.kt');
const body=su.slice(su.indexOf('internal fun SetupBody('));
ck('SetupBody keeps one FocusRequester',/FocusRequester\(\)/.test(body));
ck('focus is requested when the step changes',/LaunchedEffect\(step\)\s*\{[^}]*runCatching\s*\{[^}]*\.requestFocus\(\)/.test(body));
ck('only after a key event inside the wizard (touch: no ring)',/onPreviewKeyEvent\s*\{[^}]*(keys|keyUsed)\s*=\s*true/.test(body)&&/LaunchedEffect\(step\)\s*\{\s*if\s*\((keys|keyUsed)\)/.test(body));
ck('the requester sits on the block that holds the step buttons',/Column\(Modifier[^\n]*focusRequester\([^\n]*\n?[^\n]*\)[\s\S]{0,400}when \(step\) \{/.test(body)||/focusRequester\([a-zA-Z]+\)[\s\S]{0,300}when \(step\) \{/.test(body));
const fr=rd('FocusRing.kt');
const sp=fr.slice(fr.indexOf('fun Modifier.spaceActivates('),fr.indexOf('fun Modifier.fieldKeys('));
ck('spaceActivates found',sp.length>0);
ck('Space KeyDown arms the row',/KeyEventType\.KeyDown[\s\S]{0,80}armed\s*=\s*true/.test(sp));
ck('Space KeyUp fires only when armed',/KeyEventType\.KeyUp[\s\S]{0,120}if\s*\(armed\)\s*onClick\(\)/.test(sp));
ck('losing focus disarms',/onFocusChanged[\s\S]{0,80}armed\s*=\s*false/.test(sp));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
