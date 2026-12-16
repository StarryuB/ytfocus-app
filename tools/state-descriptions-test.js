// a11y-state-descriptions: role + state of Entry / Toggle / Radio rows, and their spoken strings in EN and VI. Source model; no TalkBack run, no comparison on a device against a Material Switch.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const ui=path.join(root,'app/src/main/java/com/ytfocus/app/ui'),res=path.join(root,'app/src/main/res');
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
const raw=Object.fromEntries(files.map(f=>[f,fs.readFileSync(path.join(ui,f),'utf8')]));
const ha=raw['HexAtoms.kt'];
const all=files.map(f=>raw[f].split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n')).join('\n');
const S=['values','values-vi'].map(d=>fs.readFileSync(path.join(res,d,'strings.xml'),'utf8'));
const str=(k,i)=>{const m=new RegExp('<string name="'+k+'">([^<]*)</string>').exec(S[i]);return m&&m[1];};
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
// model of entrySelected, read from the source
const m=/internal fun entrySelected\(role: Role, value: String\): Boolean\? =\s*if \(role == Role\.RadioButton\) value == "✓" else if \(value == "✓"\) true else null/.test(ha);
ck('entrySelected is: radio -> value == tick, other -> true only on a tick, else no state',m);
const sel=(radio,v)=>radio?v==='✓':(v==='✓'?true:null);
ck('model: radio row without tick is selected=false (TalkBack says "not selected"), with tick true',sel(true,'')===false&&sel(true,'✓')===true);
ck('model: plain button rows carry no selected state; a ticked one says selected',sel(false,'›')===null&&sel(false,'19')===null&&sel(false,'✓')===true);
// roles
ck('Entry: clickable(role = role) with default Role.Button, and selected set from entrySelected',/role: Role = Role\.Button/.test(ha)&&/clickable\(role = role, onClick = action\)\.semantics \{ entrySelected\(role, value\)\?\.let \{ selected = it \} \}/.test(ha));
ck('the single-choice rows are Role.RadioButton: Topics show/hide in the source plus one Settings row drawn once per Languages.all entry',(all.match(/role = Role\.RadioButton/g)||[]).length===3&&/Languages\.all\.forEachIndexed/.test(all));
ck('Toggle: toggleable(on, role = Role.Switch) so the system speaks Switch and On/Off in the device language',/toggleable\(on, enabled = enabled, role = Role\.Switch, onValueChange = change\)/.test(ha));
ck('every other tap target is Role.Button (BigButton, Action, Back, notification row)',(all.match(/clickable\(role = Role\.Button/g)||[]).length===4);
// value reading: name, value, then role
ck('Entry value is read as text: clearAndSetSemantics with the spoken text, glyphs (› ✓ + − !) filtered out',/val spoken = state \?: value\.filter \{ it\.isLetterOrDigit\(\) \|\| it == ' ' \}\.trim\(\)/.test(ha)&&/clearAndSetSemantics \{ if \(spoken\.isNotEmpty\(\)\) text = AnnotatedString\(spoken\) \}/.test(ha));
ck('the value Label comes after the title in the Row (title, value, then the role the system adds)',ha.indexOf('RowTitle(title, note)')>0&&ha.indexOf('RowTitle(title, note)')<ha.indexOf('valueLabel()',ha.indexOf('RowTitle(title, note)')));
ck('the value label comes after the title in both Entry branches (title, value, then the role the system adds); the valueLabel lambda is only defined earlier, called later',/Label\(title, weight = FontWeight\.Medium[\s\S]*?valueLabel\(\)/.test(ha)&&/\} else Row\(Modifier\.fillMaxWidth\(\)[\s\S]*?RowTitle\(title, note\)[\s\S]*?valueLabel\(\)/.test(ha));
// Toggle states
ck('disabled Toggle speaks its reason as stateDescription; enabled Toggle leaves the system On/Off',/if \(!enabled && disabledReason != null\) stateDescription = disabledReason/.test(ha));
// strings
for(const k of ['a11y_expanded','a11y_collapsed','preset_state_add','preset_state_added','topic_on_named','t_ignored_reason','topic_on_disabled','topic_undo','back_label'])
  ck('string '+k+': EN "'+str(k,0)+'" / VI "'+str(k,1)+'"',!!str(k,0)&&!!str(k,1)&&str(k,0)!==str(k,1));
ck('topic_on_named takes the topic name (%1$s) in EN and VI',/%1\$s/.test(str('topic_on_named',0))&&/%1\$s/.test(str('topic_on_named',1)));
ck('expanded/collapsed and added/add are 4 different words (a state is never ambiguous)',new Set(['a11y_expanded','a11y_collapsed','preset_state_add','preset_state_added'].map(k=>str(k,0))).size===4);
// state strings used where a state is spoken
ck('the 3 state= call sites: nav state in Home (:259), syntax fold in Home and Topics, preset row',(all.match(/\bstate = stringResource\(/g)||[]).length===4);
// custom click labels are new spoken text: none, like a Material Switch
ck('no onClickLabel (default action word is spoken by the system; a custom one would be new text)',!/onClickLabel|onLongClickLabel/.test(all));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
