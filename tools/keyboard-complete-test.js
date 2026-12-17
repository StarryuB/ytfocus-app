// a11y-keyboard-complete: Tab / Shift+Tab / Enter / Space / Esc / system Back reach and leave every screen; no focus trap. Source model, no hardware keyboard run.
const fs=require('fs'),path=require('path');
const app=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app');
const rd=p=>fs.readFileSync(path.join(app,p),'utf8');
const ui=fs.readdirSync(path.join(app,'ui')).filter(f=>f.endsWith('.kt'));
const src=Object.fromEntries(ui.map(f=>[f,rd('ui/'+f)]));
const all=Object.values(src).map(s=>s.split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n')).join('\n');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
/* A page has a back when it passes one: named (back = ...) or as the second positional argument, which is what the
   scaffold's signature makes it. The title may be followed by other named arguments (the slot the status line draws
   in), and that is not a back. */
const topArgs=s=>{const o=[];let d=0,c='';for(const ch of s){if('([{'.includes(ch))d++;if(')]}'.includes(ch))d--;if(ch===','&&d===0){o.push(c);c='';}else c+=ch;}if(c.trim())o.push(c);return o.map(x=>x.trim());};
const hasBack=s=>{const a=topArgs(String(s).replace(/\)\s*\{?\s*$/,'').trim());return a.some(x=>/^back\s*=/.test(x))||(a.length>=2&&!/^[A-Za-z_]\w*\s*=/.test(a[1]));};
// every page except Home and Setup has a back; those two are exactly the screens MainActivity does not intercept
const calls=[];for(const f of ui)for(const m of src[f].matchAll(/PageScaffold\(([^\n]*)/g))calls.push({f,a:m[1]});
const noBack=calls.filter(c=>!hasBack(c.a));
const sites=calls.filter(c=>!/^title:/.test(c.a));
ck('PageScaffold calls read: '+calls.length+' (0 means the scan read nothing, not that no page has a back)',calls.length>0);ck('PageScaffold call sites: '+sites.length+' (15, declaration excluded)',sites.length===15);
ck('exactly 2 sites without back: Home and Setup ('+noBack.map(c=>c.f).join(',')+')',noBack.length===2&&noBack.some(c=>c.f==='HomeScreen.kt')&&noBack.some(c=>c.f==='SetupScreen.kt'));
ck('MainActivity intercepts system Back on every screen except home and setup',/BackHandler\(enabled = screen != "home" && screen != "setup"\)/.test(rd('MainActivity.kt')));
const nb=rd('NavBack.kt');
ck('NavBack: topic to topics, cert to its origin, everything else to home',/"topic" -> "topics"/.test(nb)&&/"cert" -> if \(certFrom == "status"\) "status" else "home"/.test(nb)&&/else -> "home"/.test(nb));
ck('PageScaffold: BackHandler when back is set',/if \(back != null\) BackHandler\(onBack = back\)/.test(src['Page.kt']));
ck('PageScaffold: Esc (KeyUp) = back, only when back is set',/Key\.Escape\) \{[\s\S]{0,260}KeyEventType\.KeyUp\) \{ if \(EscGate\.released\) \{ EscGate\.released = false; true \} else \{ back\(\); true \} \}/.test(src['Page.kt']));
// activation keys
ck('Enter / D-pad centre come from clickable; Space from spaceActivates on all 6 tap targets',(all.match(/spaceActivates\(/g)||[]).length===7); // 6 sites + the definition
ck('Space fires on KeyUp only, armed by its own KeyDown',/KeyEventType\.KeyDown\) armed = true/.test(src['FocusRing.kt'])&&/KeyEventType\.KeyUp\) \{ if \(armed\) onClick\(\)/.test(src['FocusRing.kt']));
// text boxes: Tab leaves, Esc releases
ck('all three text boxes use fieldKeys (3 uses + the declaration)',(all.match(/\.fieldKeys\(/g)||[]).length===4&&(all.match(/BasicTextField\(/g)||[]).length===3);
const fk=src['FocusRing.kt'].split('fun Modifier.fieldKeys')[1];
ck('fieldKeys: preview, KeyDown only, Tab/Shift+Tab move focus, Esc clears focus and raises EscGate',/onPreviewKeyEvent/.test(fk)&&/it\.type != KeyEventType\.KeyDown\) false/.test(fk)&&/Key\.Tab -> \{ focus\.moveFocus\(if \(it\.isShiftPressed\) FocusDirection\.Previous else FocusDirection\.Next\); true \}/.test(fk)&&/Key\.Escape -> \{ EscGate\.released = true; focus\.clearFocus\(\); true \}/.test(fk));
// Done also gives up the saved focus slot (lane/topic-done-slot-fix): without that, a rotation right after Done put the cursor
// back in the box the user had just left. The pin still names the whole action, both halves, so dropping either one fails.
ck('IME Done releases focus and drops the saved focus slot on the Topics field',/KeyboardActions\(onDone = \{ focus\.clearFocus\(\); if \(slot\.value == label\) slot\.value = "" \}\)/.test(src['TopicsUi.kt']));
// nothing removes an element from the Tab order or captures Tab elsewhere
ck('no canFocus=false / focusable(false) / focusProperties',!/canFocus\s*=\s*false|focusable\(\s*(enabled\s*=\s*)?false|focusProperties|focusGroup/.test(all)); /* focusRestorer is allowed: only the two text-box groups (rotation-focus-restore-test) */
ck('Tab is handled in exactly one place (fieldKeys)',(all.match(/Key\.Tab/g)||[]).length===1);
ck('key observers are exactly 4: Page Esc, spaceActivates, fieldKeys, Setup step-focus preview',(all.match(/onKeyEvent|onPreviewKeyEvent/g)||[]).length===4);
// focus handed on when the focused control leaves
ck('focus restore sites present: Topics (undo, row, add), Settings (undo, reset, language), Home back row, Setup step',['TopicsUi.kt:undoFocus.requestFocus','TopicsUi.kt:rowFocus.requestFocus','TopicsUi.kt:addFocus.requestFocus','SettingsScreen.kt:undoFocus.requestFocus','SettingsScreen.kt:resetFocus.requestFocus','SettingsScreen.kt:langFocus.requestFocus','HomeScreen.kt:backFocus.requestFocus','SetupScreen.kt:primary.requestFocus'].every(s=>{const[f,k]=s.split(':');return src[f].includes(k);}));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
