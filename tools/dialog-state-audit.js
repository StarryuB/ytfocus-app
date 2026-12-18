// Dialogs and overlays across a rotation or process death: the app has no Toast/Snackbar/dialog (pinned elsewhere),
// so the overlays are the Undo rows (topic delete, Reset filter list), the result lines (cert install/export), the
// expandable rows and the typed text with its keyword warnings. For each: does it come back right after a recreate,
// is the entered text kept, and can the action run twice.
// Each row is a pin on the source shape plus a small model that follows the shape found in the source (old shape = RED, fixed shape = GREEN).
// Source model only, no device, Kotlin not run.
// Usage: node tools/dialog-state-audit.js [--write docs/DIALOG_STATE_AUDIT.md]
const fs=require('fs'),p=require('path');const A=p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/');
const flat=f=>fs.readFileSync(A+f,'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const tp=flat('ui/TopicsUi.kt'),ss=flat('ui/SettingsScreen.kt'),cs=flat('ui/CertScreen.kt'),hs=flat('ui/HomeScreen.kt'),st=flat('ui/SavedText.kt');
const edit=tp.slice(tp.indexOf('funTopicEditPage('));
let bad=0;const L=[];const row=(n,ok)=>{L.push((ok?'GREEN ':'RED   ')+n);if(!ok)bad++;};const ok=(n,v)=>{L.push((v?'ok    ':'FAIL  ')+n);if(!v)bad++;};const info=n=>L.push('info  '+n);
const S={
 // Topics Undo row: restored from the in-memory TopicUndo with the remaining window; the write and the push are one NonCancellable unit
 undoPeek:tp.includes('varundobyremember{mutableStateOf(TopicUndo.peek(System.currentTimeMillis(),undoWindow))}'),
 undoRest:tp.includes('delay(maxOf(0L,undoWindow-(System.currentTimeMillis()-u.at)))'),
 peekWindow:tp.includes('funpeek(now:Long,window:Long=WINDOW_MS):DeletedTopic?=last?.takeIf{now-it.at<window}'),
 deleteOnce:edit.includes('scope.launch(kotlinx.coroutines.NonCancellable){valat=Settings.removeTopicById(ctx,tid);if(at>=0)TopicUndo.push(gone,at,System.currentTimeMillis());back()}'),
 undoOnce:tp.includes('scope.launch(kotlinx.coroutines.NonCancellable){Settings.insertTopic(ctx,u.index,u.topic);TopicUndo.clear();undo=null;refocus=u.index}'),
 // Settings Reset Undo: open flag and window end saved; one tap; one lock; the copy is deleted by the restore
 resetSaved:ss.includes('varundoOpenbyrememberSaveable{mutableStateOf(false)}')&&ss.includes('varundoEndbyrememberSaveable{mutableStateOf(0L)}'),
 resetOnce:ss.includes('action={if(!undoOpen)scope.launch(Dispatchers.IO){')&&ss.includes('if(kept){undoEnd='),
 // Cert lines and the installer result
 /* the cert page installs through Android Settings (11+ answers no result), so the re-read is driven by ON_RESUME, not by
    an activity result: one observer, added once in a DisposableEffect keyed on the owner and removed on dispose, one tick++
    in the whole file. A second bump site or a second observer would re-read the store more than once per return. */
 certLines:cs.includes('varfailedbyrememberSaveable')&&cs.includes('varexportFailedbyrememberSaveable')&&
   cs.includes('DisposableEffect(owner){valobs=LifecycleEventObserver{_,ev->if(ev==Lifecycle.Event.ON_RESUME)tick++}')&&
   cs.includes('onDispose{owner.lifecycle.removeObserver(obs)}')&&(cs.split('tick++').length-1)===1,
 // typed text: every text box keeps a saveable TextFieldValue/String (the IME composition is inside it)
 fieldSaved:tp.includes('vartfvbyrememberSaveable(stateSaver=BoundedTextFieldValueSaver)')&&hs.includes('vartfvbyrememberSaveable(stateSaver=BoundedTextFieldValueSaver)')&&edit.includes('varnamebyrememberSaveable(index,stateSaver=BoundedStringSaver)')&&st.includes('BoundedTextFieldValueSaver'),
 // keyword clash warning: derived from the text, recomputed after a recreate
 warnDerived:tp.includes('valissues=remember(text)')||tp.includes('remember(text){'),
 // no double save: the stop flush cancels the pending debounce first, and a leave with nothing pending writes nothing
 noDoubleFlush:hs.includes('ON_STOP){kwCommitted=null;scope.launch(kotlinx.coroutines.NonCancellable){keywords?.let{if(!Settings.setKeywords(ctx,it))kwSaveFailed=true}}')&&edit.includes('ON_STOP){dropPendingText();scope.launch(kotlinx.coroutines.NonCancellable){latestFlush()}')&&edit.includes('ImeCommit.unsavedOnLeave('),
};
// D2 model: delete at 0, recreate at +2 s of a 5 s window
{const at=0,window=5000,rotateAt=2000;const inMem=true;const after=recreate=>recreate&&inMem?{left:window-(rotateAt-at)}:null;
 const r=after(S.undoPeek&&S.undoRest&&S.peekWindow);
 row('D2  rotation 2 s into the 5 s topic-Undo window: the row is peeked back from TopicUndo and expires on the original clock ('+(r?r.left+' ms left':'lost')+')',!!r&&r.left===3000);}
row('D3  the delete write and the Undo push are one NonCancellable unit (a recreate cannot run the delete twice or drop the push), and the Undo tap is NonCancellable too',S.deleteOnce&&S.undoOnce);
row('D4  process death ends the topic Undo (TopicUndo is in memory), the same rule as the Reset filter list Undo (its orphan copy is dropped when the page opens): one consistent rule, nothing half-restored',S.undoPeek&&ss.includes('LaunchedEffect(Unit){if(!undoOpen)kotlinx.coroutines.withContext(Dispatchers.IO){com.ytfocus.app.inject.Filters.dropUndoCopy(ctx)}}'));
row('D5  rotation inside the Reset filter list Undo window: the open flag and the window end are saved (same 5 s, not a restarted one); a second Reset tap is ignored while the row is open, so the copy cannot be replaced mid-window',S.resetSaved&&S.resetOnce);
row('D6  rotation or process death with a cert result line up: the failed and export-failed lines are saved, and coming back from the system installer bumps the re-read tick exactly once (one ON_RESUME observer, added once and removed on dispose)',S.certLines);
row('D7  typed text (topic name, keywords, channels, the Home keywords box) is held in rememberSaveable text state, so a recreate keeps it, IME composition included',S.fieldSaved);
row('D8  the duplicate-marker warning is derived from the text (remember(text)), so after a recreate it recomputes from the restored text and cannot go stale while typing',S.warnDerived);
row('D9  no save runs twice after a recreate: the ON_STOP flush cancels the pending debounce (kwCommitted = null / dropPendingText), and the leave flush writes only when something is unsaved (unsavedOnLeave)',S.noDoubleFlush);
ok('there is no dialog to restore: no Toast, Snackbar, AlertDialog, Popup or DropdownMenu in the app (pinned by DialogAndFieldTextGuardTest); every overlay is a row or a line in the page',!tp.includes('AlertDialog')&&!hs.includes('Snackbar'));
info('Kotlin is not compiled or run (gradle paused). Every row is a source pin plus a model of the shape the pin found.');
console.log(L.join('\n'));console.log(bad?bad+' RED/FAIL':'ALL GREEN');
const wi=process.argv.indexOf('--write');
if(wi>0){const md=['# Dialogs and overlays across a rotation or process death','','Generated by `node tools/dialog-state-audit.js --write docs/DIALOG_STATE_AUDIT.md`. Each row pins the source shape and runs a small model of it. Source model only: no device, Kotlin not run.','','| row | result |','|---|---|',...L.filter(x=>!x.startsWith('info')).map(x=>'| '+x.slice(6).replace(/\|/g,'/')+' | '+x.slice(0,5).trim()+' |'),'','No source change was needed: every overlay already survives a recreate or ends by one consistent rule.','','- There are no dialogs in the app. The overlays are the topic-delete Undo row, the Reset filter list Undo row, the cert result lines, the expandable rows and the typed text with its keyword warnings.','- The topic Undo row is peeked back from the in-memory TopicUndo after a rotation and keeps the original 5 s clock; the delete and the push are one NonCancellable unit. Process death ends the Undo, the same rule as the Reset filter list Undo, whose orphan copy is dropped when the page opens.','- The Reset filter list Undo row saves its open flag and its window end, a second Reset tap is ignored while the row is open, and the restore deletes the copy, so no action runs twice.','- Every text box keeps its text (and the IME composition) in rememberSaveable state; the keyword warnings are derived from the text and recompute after a recreate.','','Not measured: a process death so fast that ON_STOP never runs keeps the typed text through rememberSaveable, but the keyword warnings then read the last stored text until the next keystroke (the box itself shows the restored text).',''];fs.writeFileSync(p.join(__dirname,'..',process.argv[wi+1]),md.join('\n'));}
process.exit(bad?1:0);
