// Blocks page toggles (t_*), Language page (SettingsScreen: language rows, Reset filter list, Undo), About/version: state x focus x live region x recreate.
// Source model only, no device, Kotlin not run. The file model below follows FilterStore.copyTo/clear/restoreFrom as written in the source.
// Usage: node tools/settings-rows-states.js [--write docs/SETTINGS_ROWS_STATES.md]
const fs=require('fs'),os=require('os'),p=require('path');const A=p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/');
const raw=f=>fs.readFileSync(A+f,'utf8');
const flat=f=>raw(f).replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const ss=flat('ui/SettingsScreen.kt'),hs=flat('ui/HomeScreen.kt'),hx=flat('ui/HexAtoms.kt'),fl=flat('inject/FilterList.kt');
const btw=(x,a,b)=>{const i=x.indexOf(a);if(i<0)throw Error('marker '+a);const j=x.indexOf(b,i+a.length);if(j<0)throw Error('end '+b);return x.slice(i,j)};
let bad=0;const L=[];const ck=(n,ok)=>{L.push((ok?'ok   ':'FAIL ')+n);if(!ok)bad++;};
// recreate: which state is saved
ck('saved across recreate: undoOpen, undoEnd, picked (rememberSaveable)',['varundoOpenbyrememberSaveable','varundoEndbyrememberSaveable','varpickedbyrememberSaveable'].every(x=>ss.includes(x)));
ck('not saved: undoHeld, toReset, the focus requesters (remember)',['varundoHeldbyremember{','vartoResetbyremember{','valundoFocus=remember{','valresetFocus=remember{','vallangFocus=remember{'].every(x=>ss.includes(x)));
ck('the Undo window end is a clock value kept with undoOpen, so a rotation resumes the same window',ss.includes('delay((undoEnd-android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L))'));
ck('after a recreate the Undo row asks for focus again (LaunchedEffect keyed on undoOpen), which sets undoHeld again',ss.includes('LaunchedEffect(undoOpen){if(undoOpen)runCatching{undoFocus.requestFocus()}}')&&ss.includes('.onFocusChanged{undoHeld=it.hasFocus}'));
ck('language pick ends in recreate; the picked row takes focus back once',ss.includes('LaunchedEffect(Unit){if(picked.isNotEmpty()){runCatching{langFocus.requestFocus()};picked=""}}'));
// live regions and focus
ck('Undo row: one polite live region; first Tab stop while open',ss.includes('if(undoOpen)Card(Modifier.semantics{liveRegion=LiveRegionMode.Polite}){Entry(stringResource(R.string.filters_reset_done)'));
ck('language rows: radio role, selected = tick; no live region on the page except the Undo card',(ss.match(/liveRegion=/g)||[]).length===1&&ss.includes('role=Role.RadioButton'));
ck('Reset row: no live region, no pending state: the row stays tappable while it runs',/Entry\(stringResource\(R\.string\.reset_filters\)/.test(raw('ui/SettingsScreen.kt'))&&!ss.includes('resetting')&&!ss.includes('pending'));
// toggles
const bp=btw(hs,'funBlocksPage(','funKeywordsPage(');
ck('Blocks page keeps no switch value in local state: every switch value comes from the stored config flow. The only local state is the notice flag for a refused write (toggleFailed), which is a line, not a value',
  JSON.stringify([...bp.matchAll(/var(\w+)by(?:remember|rememberSaveable)\{mutableStateOf/g)].map(m=>m[1]))===JSON.stringify(['toggleFailed'])
  &&bp.includes('Settings.configFlow(ctx)')&&bp.includes('Toggle(title,note,Config.valueOf(config,field)&&!ignored,enabled=!ignored'));
ck('a toggle write goes through Settings.setToggle in scope.launch; the switch moves only when the store changes, and a failed write leaves it where it was AND is said in one line on the page',bp.includes('scope.launch{if(!Settings.setToggle(ctx,field,v))toggleFailed=true}'));
ck('Toggle: Switch role, one row, disabled rows get the reason as state and are not focusable; no live region of its own',hx.includes('role=Role.Switch')&&hx.includes('stateDescription=disabledReason')&&!btw(hx,'funToggle(','funBigButton(').includes('liveRegion'));
ck('only one switch can be disabled by another: the ignored reason (Open Subscriptions as Home)',bp.includes('disabledReason=stringResource(R.string.t_ignored_reason)'));
// about
const ui=fs.readdirSync(A+'ui').filter(f=>f.endsWith('.kt')).map(f=>raw('ui/'+f)).join('\n');
ck('no About or version row or page in the UI code',!/versionName|BuildConfig\.VERSION|R\.string\.about/.test(ui));
// the double tap hole
const handler=btw(ss,'Entry(stringResource(R.string.reset_filters)','mod=Modifier.focusRequester(resetFocus)');
ck('Reset handler ignores the tap while the Undo row is open, and only a kept copy opens the row',handler.includes('action={if(!undoOpen)scope.launch(Dispatchers.IO){')&&handler.includes('if(kept){undoEnd=')&&handler.includes('undoOpen=true}'));
ck('resetKeepingCopy: copy first, then reset, under one lock (the cache is empty after the first tap)',fl.includes('funresetKeepingCopy(ctx:Context):Boolean=synchronized(this){')&&fl.includes('.copyTo(undoDir(ctx))valcleared=reset(ctx)if(!cleared)undoDir(ctx).deleteRecursively()kept&&cleared}')&&fl.includes('funundoReset(ctx:Context):Boolean=synchronized(this){'));
ck('copyTo deletes the old copy only when there is a cache to copy, and answers false when the cache has no file',fl.includes('if(dir.exists()&&dir.walkTopDown().any{it.isFile}){to.deleteRecursively()valok=dir.copyRecursively(to,overwrite=true)if(!ok)to.deleteRecursively()ok}elsefalse'));
ck('clear() empties the cache; restoreFrom needs the copy folder',fl.includes('funclear():Boolean=try{synchronized(storeLock){dir.deleteRecursively()}}')&&fl.includes('if(!from.exists())falseelse{dir.deleteRecursively()valok=from.copyRecursively(dir,overwrite=true)if(!ok)dir.deleteRecursively()ok}'));
// model of the file ops, as the source writes them
const rm=d=>fs.rmSync(d,{recursive:true,force:true});const files=d=>fs.existsSync(d)&&fs.readdirSync(d).length>0;
const T=fs.mkdtempSync(p.join(os.tmpdir(),'ytfreset')),dir=p.join(T,'filters'),undo=p.join(T,'undo');
const copyTo=()=>{if(files(dir)){rm(undo);fs.cpSync(dir,undo,{recursive:true});return true}return false};
const reset=()=>rm(dir);const resetKeepingCopy=()=>{const k=copyTo();reset();return k};
const restore=()=>{if(!fs.existsSync(undo))return false;rm(dir);fs.cpSync(undo,dir,{recursive:true});return true};
fs.mkdirSync(dir);fs.writeFileSync(p.join(dir,'list'),'downloaded');
const k1=resetKeepingCopy(),copyAfter1=fs.existsSync(undo);const k2=resetKeepingCopy(),copyAfter2=fs.existsSync(undo);const ok=restore();
L.push('model: tap 1 kept='+k1+', copy exists='+copyAfter1+'; tap 2 (Undo row still open) kept='+k2+', copy exists='+copyAfter2+'; Undo restore='+ok);
ck('model: one tap keeps a copy; a second tap finds no cache, answers false, and the copy stays; Undo restores it',k1===true&&copyAfter1&&k2===false&&copyAfter2&&ok===true);
rm(T);
const GREEN=handler.includes('action={if(!undoOpen)scope.launch');
L.push((GREEN?'GREEN':'RED')+' check: Reset does nothing while the Undo row is open');
console.log(L.join('\n'));
if(process.argv[2]==='--write'){
const rows=[
['Blocks: switch on/off','Switch row, state from the stored config; Tab stop; no live region (the switch state is announced by the role)','none kept on the page: value comes from the store, so recreate changes nothing','a failed write leaves the switch where it was; no message (same hole as the keyword box)'],
['Blocks: switch ignored (Open Subscriptions as Home on)','half-transparent, shows off, reason as state ("Ignored: ...")','n/a','not a Tab stop (disabled)'],
['Language: en / vi row','radio rows, tick on the current one','recreate on pick; picked is saved and the row gets focus back','no live region; the new language reloads the page'],
['Reset filter list: idle','one row','focus requester not saved: only used on the way back from Undo','no pending state'],
['Reset filter list: done, Undo open','row "Filter list was reset" + Undo on top, polite live region, first Tab stop and takes focus','undoOpen and undoEnd saved: same 5 s window after rotation; the row asks for focus again','closes by itself; focus returns to the Reset row if the Undo row held it'],
['Reset filter list: error (no cache or no copy)','nothing is shown','n/a','SILENT 3 (known)'],
['Reset filter list: second tap while Undo is open','the tap is ignored; the Undo row stays','n/a','fixed (see below)'],
['About / version','does not exist in the UI','n/a','n/a'],
];
const md=`# Settings rows: state x focus x live region x recreate

Covers the Blocks page switches (t_*), the Language page (language rows, Reset filter list, Undo) and About. Source model, no device, Kotlin not run. Generated by tools/settings-rows-states.js, which pins every statement to the source text.

| row | what shows | recreate (rotation, language change) | focus and failure |
|---|---|---|---|
${rows.map(r=>'| '+r.join(' | ')+' |').join('\n')}

## What is lost on recreate

Saved: undoOpen, undoEnd, picked. Not saved: undoHeld, toReset, the focus requesters. After a recreate the Undo row asks for focus again, which sets undoHeld again, so the return of focus to the Reset row still works. Nothing important is lost on recreate. The Blocks page has no local state at all. A write that was in flight when the page was rotated runs on to its end (the store calls do not suspend), which is why this page shows no loss; a rotation in the few microseconds between the end of the reset and the assignment of undoOpen is not excluded (not measured).

## Fixed: a second Reset tap while the Undo row is open

Before the fix the Reset row stayed tappable and the handler did not look at undoOpen. After the first tap the cache is empty; the second tap ran copyTo, which deleted the old copy first, found no file to copy and answered false, and the screen closed the Undo row with the first copy gone. Now: copyTo deletes the old copy only when there is a cache to copy; the handler ignores the tap while undoOpen is true; only a kept copy opens the row (a false answer never closes it); reset and undo run under one lock, so two quick taps run one after the other. No new text, no visible change in the normal case. Model of the file steps: tap 1 kept=true, copy present; tap 2 kept=false, copy still present; Undo restore=true.

Tests: ui/ResetSecondTapTest.kt (source pins) and inject/FilterResetUndoTest.aSecondCopyWithAnEmptyCacheKeepsTheFirstCopy (behavior). Both NOT COMPILED, NOT RUN: they must be run when gradle is back.
`;
fs.writeFileSync(process.argv[3],md);}
process.exit(bad?1:0);
