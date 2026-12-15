// a11y-touch-targets-keywords: the Keywords fold row ("Cú pháp từ khóa", QA check K5 = height >= 96 px) is an Entry whose minimum height is 48 dp, so it is 96 px only at density 2.0 (320 dpi) or higher. Model from code; no layout run, no rig run.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(root,p),'utf8');
const ui='app/src/main/java/com/ytfocus/app/ui/';
const hs=rd(ui+'HomeScreen.kt'),ha=rd(ui+'HexAtoms.kt'),tk=rd(ui+'HexTokens.kt');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const fold=hs.split('\n').findIndex(l=>/Entry\(stringResource\(R\.string\.topic_syntax_title\), value = if \(helpOpen\)/.test(l))+1;
ck('Keywords fold row is a plain Entry with an action (HomeScreen.kt:'+fold+'), no size override',fold>0&&/action = \{ helpOpen = !helpOpen \}\)/.test(hs.split('\n').slice(fold-1,fold+1).join('\n'))&&!/mod = /.test(hs.split('\n').slice(fold-1,fold+1).join('\n')));
ck('Entry row: heightIn(min = 48.dp) before the inner padding, so the row is at least 48 dp tall whatever the text',/\.heightIn\(min = (?:48|HexTokens\.(?:RowMinDp|ToggleMinDp|HeaderMinDp|ButtonMinDp))\.dp\)\.padding\(horizontal = 16\.dp, vertical = (?:8|HexTokens\.RowPadDp)\.dp\)/.test(ha.split('fun Entry')[1].split('\n@Composable')[0]));
const px=d=>48*d;
ck('model: 48 dp = 96 px at density 2.0, 72 px at 1.5, 126 px at 2.625',px(2)===96&&px(1.5)===72&&px(2.625)===126);
const qa=rd('tools/rig-qa/lap8.py');
ck('QA K5 threshold is 96 px (= 48 dp only at density >= 2.0; a lower-density rig would read FAIL for a 48 dp row)',/res\('K5','PASS' if h\(fr\)>=96/.test(qa));
// natural height of the row at font 1.0: title 16sp-ish line 21 + 16 padding = 37 dp < 48, so the 48 dp minimum is what decides the height
const natural=21+16;ck('model: natural content height '+natural+' dp < 48 dp, so the row measures exactly 48 dp at font 1.0',natural<48);
// the text box on the same page is far above 48 dp
const field=4*(+/InputSp = (\d+)/.exec(tk)[1]+ +/LineExtraSp = (\d+)/.exec(tk)[1])+2*(+/FieldPadDp = (\d+)/.exec(tk)[1]);
ck('model: Keywords text box minLines 4 gives at least '+field+' dp (112)',field===112&&/minLines = 4/.test(hs));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
