// a11y-process-death: text a user types is saved twice, in the store (flushed on ON_STOP) and in the saved-instance Bundle. The Bundle is one binder transaction (about 1 MB for the whole app, text is UTF-16, 2 bytes a char). The keyword box held 3 copies of up to 2000 lines x 200 chars (2.4 MB), so a huge list could throw TransactionTooLargeException when the app goes to the background. Every large-text saver is bounded: above the limit nothing is saved and the page reloads from the store.
const fs=require('fs'),path=require('path');const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const st=fs.existsSync(path.join(ui,'SavedText.kt'))?rd('SavedText.kt'):'';
const lim=+((st.match(/SAVED_TEXT_MAX_CHARS = ([\d_]+)/)||[])[1]||'0').replace(/_/g,'');
ck('SavedText.kt defines SAVED_TEXT_MAX_CHARS',lim>0);
ck('limit keeps 3 copies of the largest saved text under 400 KB (UTF-16): '+lim*2*3+' bytes',lim>0&&lim*2*3<=400*1024);
ck('BoundedString (non-null) saver',/val BoundedStringSaver\b/.test(st));
ck('BoundedString? saver',/val BoundedNullableStringSaver\b/.test(st));
ck('BoundedTextFieldValue saver wraps TextFieldValue.Saver',/val BoundedTextFieldValueSaver\b[\s\S]{0,400}TextFieldValue\.Saver/.test(st));
ck('a saver returns null above the limit',(st.match(/> SAVED_TEXT_MAX_CHARS/g)||[]).length>=3);
const hs=rd('HomeScreen.kt'),tu=rd('TopicsUi.kt');
ck('Home keywords: keywords uses the bounded saver',/var keywords by rememberSaveable\(stateSaver = BoundedNullableStringSaver\)/.test(hs));
ck('Home keywords: kwCommitted uses the bounded saver',/var kwCommitted by rememberSaveable\(stateSaver = BoundedNullableStringSaver\)/.test(hs));
ck('Home keywords: the text box value uses the bounded saver',/var tfv by rememberSaveable\(stateSaver = BoundedTextFieldValueSaver\)/.test(hs));
ck('Topic editor: kw and ch use the bounded saver',/var kw by rememberSaveable\(index, stateSaver = BoundedStringSaver\)/.test(tu)&&/var ch by rememberSaveable\(index, stateSaver = BoundedStringSaver\)/.test(tu));
ck('Topic editor: Field text box uses the bounded saver',/var tfv by rememberSaveable\(stateSaver = BoundedTextFieldValueSaver\)/.test(tu));
// every user-typed text state is also flushed to the store when the app stops (the other half of the guarantee)
ck('Home keywords flush on ON_STOP, through NonCancellable so a recreate cannot cut it',/ON_STOP\) \{ kwCommitted = null; scope\.launch\(kotlinx\.coroutines\.NonCancellable\) \{ keywords\?\.let \{ if \(!Settings\.setKeywords/.test(hs));
ck('Topic editor flushes on ON_STOP',/ON_STOP\) \{ dropPendingText\(\); scope\.launch\(kotlinx\.coroutines\.NonCancellable\) \{ latestFlush\(\) \} \}/.test(tu));
// no unbounded saved string of typed text anywhere in ui/
for(const f of fs.readdirSync(ui).filter(f=>f.endsWith('.kt')&&f!=='SavedText.kt')){rd(f).split('\n').forEach((l,i)=>{if(/rememberSaveable(\(index\))? \{ mutableStateOf(<String\?>)?\((null|t\.(keywords|channels)\.joinToString)/.test(l))ck(f+':'+(i+1)+' unbounded saved text: '+l.trim().slice(0,90),false);});}
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
