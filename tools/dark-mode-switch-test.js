// a11y-dark-mode-switch: the system flips light/night while the app is open. The activity handles no config change itself, so it is recreated (same path as rotation): everything the user typed or chose must be saveable or in the store, and every colour must come from a qualified resource (values / values-night), never from a value cached across the recreate.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const res=path.join(R,'app/src/main/res');const ui=path.join(R,'app/src/main/java/com/ytfocus/app/ui');
const rd=p=>fs.readFileSync(p,'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const names=f=>[...rd(path.join(res,f)).matchAll(/<color name="(\w+)">/g)].map(m=>m[1]).sort();
const L=names('values/colors.xml'),N=names('values-night/colors.xml');
ck('night colours define exactly the names of the light colours ('+L.length+'); a missing one would fall back to the light value',JSON.stringify(L)===JSON.stringify(N));
const man=rd(path.join(R,'app/src/main/AndroidManifest.xml'));
ck('the activity does not declare configChanges (a theme flip recreates it, state goes through the saved-instance path)',!/configChanges/.test(man));
for(const [d,light] of [['values','true'],['values-night','false']]){const t=rd(path.join(res,d,'themes.xml'));
  ck(d+': window background and status bar use @color/page',/windowBackground">@color\/page</.test(t)&&/statusBarColor">@color\/page</.test(t));
  ck(d+': status bar icons '+(light==='true'?'dark':'light')+' (windowLightStatusBar='+light+')',new RegExp('windowLightStatusBar">'+light+'<').test(t));
  ck(d+': base theme '+(light==='true'?'Light':'dark'),light==='true'?/Material\.Light\.NoActionBar/.test(t):/Theme\.Material\.NoActionBar/.test(t));}
// XML vector icons are black strokes and are tinted in code, so one drawable serves both themes
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
for(const f of files){const t=rd(path.join(ui,f));
  for(const m of t.matchAll(/Image\(painterResource\(R\.drawable\.(ic_back|ic_check)\)[\s\S]{0,260}?\)\s*\n/g))ck(f+': '+m[1]+' is tinted from a theme colour (colorFilter + colorResource/ink/quiet)',/colorFilter = ColorFilter\.tint\((colorResource|ink|quiet)/.test(m[0]));}
// no colour cached across a recreate: no top-level/object colour values built from literals in ui/, no remember{} around colorResource/stringResource
for(const f of files){rd(path.join(ui,f)).split('\n').forEach((l,i)=>{
  if(/^\s*(\/\/|\*|\/\*)/.test(l))return;
  if(/\b(val|var) \w+(: Color)? = Color\(0x/i.test(l)&&!/^\s/.test(l))ck(f+':'+(i+1)+' top-level literal colour',false);
  if(/remember(Saveable)?\([^)]*\)? ?\{[^}]*(colorResource|stringResource|painterResource)\(/.test(l))ck(f+':'+(i+1)+' resource cached by remember: '+l.trim().slice(0,80),false);});}
// every typed or chosen state is saveable or comes from the store (the lists the earlier lanes pinned)
const sc=rd(path.join(ui,'Page.kt'));
ck('scroll position is rememberSaveable(ScrollState.Saver)',/rememberSaveable\(saver = androidx\.compose\.foundation\.ScrollState\.Saver\)/.test(sc));
const hs=rd(path.join(ui,'HomeScreen.kt')),tu=rd(path.join(ui,'TopicsUi.kt')),se=rd(path.join(ui,'SettingsScreen.kt'));
ck('keyword box value is saved (bounded)',/var tfv by rememberSaveable\(stateSaver = BoundedTextFieldValueSaver\)/.test(hs));
ck('topic editor text is saved (bounded)',/var name by rememberSaveable\(index, stateSaver = BoundedStringSaver\)/.test(tu)&&/var kw by rememberSaveable\(index, stateSaver = BoundedStringSaver\)/.test(tu)&&/var ch by rememberSaveable\(index, stateSaver = BoundedStringSaver\)/.test(tu));
ck('Settings Undo window is saved',/var undoOpen by rememberSaveable/.test(se));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
