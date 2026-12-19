// Language page (SettingsScreen) states that follow from code: layout direction, touch targets, labels, focus order.
// Computed from source text; not run on a phone. Run: node tools/settings-language-page-states-test.js [repo-root]
const fs=require('fs'),path=require('path');const root=process.argv[2]||path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(root,p),'utf8');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const ui='app/src/main/java/com/ytfocus/app/ui/';
const man=rd('app/src/main/AndroidManifest.xml'),back=rd('app/src/main/res/drawable/ic_back.xml');
const langTags=[...rd('app/src/main/java/com/ytfocus/app/Languages.kt').replace(/\/\*[\s\S]*?\*\//g,'').replace(/\/\/[^\n]*/g,'').matchAll(/Lang\("([a-z]{2,3})"/g)].map(m=>m[1]);
const page=rd(ui+'Page.kt'),atoms=rd(ui+'HexAtoms.kt'),set=rd(ui+'SettingsScreen.kt');
// RTL: the manifest lets the layout mirror, so the Back arrow (a drawn "<") must mirror with it
ok(/supportsRtl="true"/.test(man),'manifest supportsRtl=true (layout mirrors on an RTL system language)');
ok(/android:autoMirrored="true"/.test(back),'ic_back is autoMirrored: in RTL the Back target sits on the right and the arrow must point right');
// touch targets: 48 dp on the Back target and the row token (RowMinDp, 52 dp) on every Entry row
ok(/Box\(Modifier\.size\(48\.dp\)[^\n]*clickable\(role = Role\.Button, onClick = back\)/.test(page),'Back target is 48 x 48 dp');
ok(/heightIn\(min = HexTokens\.RowMinDp\.dp\)\.padding\(horizontal = 16\.dp, vertical = HexTokens\.RowPadDp\.dp\)/.test(atoms.split('fun Entry')[1].split('@Composable')[0]),'Entry row min height is the row token (RowMinDp, 52 dp)');
// labels: Back has a localized description; the two language rows carry their own title text and a radio role
ok(/stringResource\(R\.string\.back_label\)/.test(page),'Back image has a content description');
ok((set.match(/role = Role\.RadioButton/g)||[]).length===1&&/Languages\.all\.forEachIndexed/.test(set),'one radio row in the source, built once per entry in Languages.all ('+langTags.length+' on screen)');
// text never ends in an ellipsis at font 2.0: row title wraps without a cap
ok(/Label\(title, weight = FontWeight\.Medium(?:, muted = \w+)?, lines = Int\.MAX_VALUE\)/.test(atoms),'row title wraps without a cap');
// focus order = visual order: Back, Undo card (when open), English, Tiếng Việt, Reset; Undo and Reset own requesters
const i=s=>set.indexOf(s);
ok(i('filters_reset_done')<i('topics_title')&&i('topics_title')<i('Languages.all')&&i('Languages.all')<i('reset_filters'),'source order Undo, Topics, the language rows from Languages.all, Reset matches the focus order');
ok(/focusRequester\(undoFocus\)/.test(set)&&/focusRequester\(resetFocus\)/.test(set),'Undo takes focus when it opens and Reset gets it back when it closes');
console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
