// Home "Block by keyword" page (KeywordsPage): what shows in each state, with and without the keyboard, pinned to the source text.
// Source model only, no device. Usage: node tools/home-keywords-box-states.js [--write docs/HOME_KEYWORDS_BOX_STATES.md]
const fs=require('fs'),p=require('path');const R=p.join(__dirname,'..','app/src/');const A=R+'main/java/com/ytfocus/app/';
const flat=f=>fs.readFileSync(f,'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const home=flat(A+'ui/HomeScreen.kt'),set=flat(A+'data/Settings.kt'),page=flat(A+'ui/Page.kt'),kt=flat(A+'inject/KeywordText.kt'),ime=flat(A+'ui/ImeCommit.kt');
const btw=(x,a,b)=>{const i=x.indexOf(a);if(i<0)throw Error('marker '+a);const j=x.indexOf(b,i+a.length);if(j<0)throw Error('end '+b);return x.slice(i,j)};
const kp=btw(home,'funKeywordsPage(','internalfunHomeNoticeLabel(');
let bad=0;const L=[];const ck=(n,ok)=>{L.push((ok?'ok   ':'FAIL ')+n);if(!ok)bad++;};
// reading
ck('first read: frame and Back only until the store answers',kp.includes('if(rawKw==null){')&&kp.includes('PageScaffold(stringResource(R.string.keywords_title),leave){}'));
ck('an unreadable store reads as an empty box (safe() emits empty prefs)',set.includes('emptyPreferences()')&&set.includes('rawKeywordsFlow(ds:DataStore<Preferences>):Flow<List<String>>=ds.data.safe().map'));
ck('nothing typed means nothing written on leave (keywords stays null)',kp.includes('keywords?.let{if(!Settings.setKeywords(ctx,it))kwSaveFailed=true};back()'));
// saving
ck('typing writes after a 300 ms debounce, committed IME text only',kp.includes('delay(300)')&&kp.includes('if(c)kwCommitted=t')&&ime.includes('v.composition==null'));
ck('Back and app stop flush the latest text; stop cancels the pending debounce',kp.includes('Lifecycle.Event.ON_STOP){kwCommitted=null;scope.launch(kotlinx.coroutines.NonCancellable){keywords?.let{if(!Settings.setKeywords(ctx,it))kwSaveFailed=true}}}'));
ck('write is clamped to 2000 lines x 200 chars (empty lines dropped)',kt.includes('funclamp(s:String):String=lines(s).joinToString("\\n")')&&kt.includes('MAX_LINES=2000')&&kt.includes('MAX_LINE_CHARS=200'));
// what the page can show
const strs=[...new Set((kp.match(/R\.string\.[a-z_0-9]+/g)||[]).map(x=>x.replace(/else$/,'')))].sort();
ck('strings the page can show: '+strs.join(', '),strs.join()==['R.string.a11y_collapsed','R.string.a11y_expanded','R.string.keywords_help','R.string.keywords_hint','R.string.keywords_save_failed','R.string.keywords_title','R.string.kw_truncated','R.string.topic_syntax_title'].sort().join());
ck('KeywordWarnings: lint capped at 1 line, over-limit note not repeated there',kp.includes('KeywordWarnings(kwText,max=1,includeOver=false)'));
ck('over-limit note is one polite live region above the lint line',kp.includes('if(kwOver)Label(')&&/if\(kwOver\)Label\([^\n]*liveRegion=androidx\.compose\.ui\.semantics\.LiveRegionMode\.Polite/.test(kp));
ck('no Undo, saving, saved or error element on this page',!/Undo|undo|saving|Saving|saved|Saved|topic_undo|Toast|Snackbar|Dialog/.test(kp));
// failure
const g=btw(set,'privatesuspendfunguarded(','privatefun');
const go=btw(set,'privatesuspendfunguardedOr(','privatefun');
ck('setKeywords answers whether the write landed (guardedOr), and guarded still swallows for every other caller',set.includes('suspendfunsetKeywords(ds:DataStore<Preferences>,text:String):Boolean=guardedOr("edit")')&&g.includes('catch(e:java.io.IOException){com.ytfocus.app.proxy.SwallowLog.w(')&&g.includes('catch(e:Exception){com.ytfocus.app.proxy.SwallowLog.w(')&&!g.includes('):Boolean')&&go.includes('returnfalse')&&go.includes('returntrue'));
ck('KeywordsPage reads the result of every write and shows one line when it did not land',(kp.match(/!Settings\.setKeywords\(ctx,/g)||[]).length===3&&kp.includes('if(kwSaveFailed)Label(stringResource(R.string.keywords_save_failed)')&&kp.includes('liveRegion=androidx.compose.ui.semantics.LiveRegionMode.Polite'));
// keyboard
ck('keyboard: the page column scrolls inside the frame that already carries the keyboard inset; the box scrolls inside from 12 lines',page.includes('.verticalScroll(androidx.compose.runtime.saveable.rememberSaveable(saver=androidx.compose.foundation.ScrollState.Saver){androidx.compose.foundation.ScrollState(0)})')&&kp.includes('minLines=4')&&kp.includes('maxLines=12'));
ck('Esc in the box releases focus; Tab moves on (fieldKeys)',kp.includes('.fieldKeys(androidx.compose.ui.platform.LocalFocusManager.current)'));
// RED check for the proposal
const closed=(kp.match(/!Settings\.setKeywords\(ctx,/g)||[]).length===3;
L.push((closed?'GREEN (closed 2026-12-17)':'RED (as intended)')+' proposal: the page must read whether the write worked');if(!closed)bad++;
console.log(L.join('\n'));
if(process.argv[2]==='--write'){
const T=(a)=>a.map(r=>'| '+r.join(' | ')+' |').join('\n');
const rows=[
['empty box','hint "skibidi / =game / ^review" in muted text, no note, no lint','same; the page column shrinks and scrolls above the keyboard','nothing to save'],
['typing, IME composing','text shown; the latest text is held for Back and stop; nothing is written yet','same','not saved until the word is committed, or Back, or the app stops'],
['typing, committed','text shown, lint line may appear','same','written 300 ms after the last committed change; no sign on screen'],
['"saving" (the 300 ms window and the write)','nothing: no saving or saved text exists on this page','same','the user cannot know; Back and app stop flush it, so no loss on a normal exit. Not a hole in normal use'],
['lint problem (any of the 3 kinds)','one warning line under the box (cap 1), polite live region, not a Tab stop; the rest are hidden','the line sits below the box; with a tall box and the keyboard open the page must scroll to reach it (not measured)','line text: see TOPICS_SCREEN_STATES.md'],
['2000 lines or a line over 200 characters','one note under the box: only the first 2000 lines are kept, 200 characters each, the rest is cut when saved; polite live region; no repeat in the lint block','same position rule','the box keeps showing the full text; the stored text is clamped'],
['Undo','does not exist on this page (the Undo row is on the Topics list and for Reset filter list)','n/a','n/a'],
['store unreadable at open','empty box, no message','same','typing works; a write that cannot land is said in one line'],
['write fails (read-only file, full disk, any exception)','one line under the box: "Could not save the keywords." in the polite live region; the text stays in the box','the line sits below the box, so the page scrolls to it','SAID. setKeywords answers false, the page shows the line, and the stored list is still the old one'],
];
const md=`# Home keywords box: what shows in each state

Page "Block by keyword" (KeywordsPage). Source model, no device. Generated by tools/home-keywords-box-states.js, which pins each statement to the source text.

| state | what is on screen | keyboard open | saving |
|---|---|---|---|
${T(rows)}

## Answers

- Does "saving" tell the user? No. There is no saving or saved text on the page: the only strings it can show are the title, the hint, the over-limit note, the lint line, the syntax row and its help, plus the one failure line below. Because nothing claims "saved", the page never says something false.
- Does a failed save tell the user? Yes, since 2026-12-17. setKeywords answers whether the write landed; the page shows one short line, "Could not save the keywords.", in the same polite live region the over-limit note uses, and the line goes away on the next write that lands. No dialog, no toast, no new screen. This closes the keyword-box case of "SILENT 2" in EMPTY_ERROR_STATES.md.
- Loading and an unreadable store look the same as an empty list, so a failed read is also silent. Nothing is written unless the user types, so a read failure alone cannot erase the stored text.
- No dead end: the box, Back and the syntax row are always reachable. Tab order is box then syntax row; Esc leaves the box.

## Not measured

Whether the warning line is visible with the keyboard open on a small screen, and the 300 ms window on a slow disk. Both need a device. Kotlin Unicode edge cases of the lint are not run.

## Closed

The failed write says so in one line (string keywords_save_failed, EN and VI). The test is proposal/HomeKeywordsSaveFailureRedTest.kt, which now runs green: it pins that all three write sites read the answer, that the line is a polite live region, and that every other mutator still goes through the swallowing guarded. data/SettingsStoreHostileTest pins the store side: a refused write returns false and never throws.
`;
fs.writeFileSync(process.argv[3],md);}
process.exit(bad?1:0);
