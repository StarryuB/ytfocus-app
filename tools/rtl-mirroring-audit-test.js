// RTL and mirroring audit (supportsRtl=true). Computed from source text; not run on a phone or in an RTL locale.
// Run: node tools/rtl-mirroring-audit-test.js [repo-root]
const fs=require('fs'),path=require('path');const root=process.argv[2]||path.join(__dirname,'..');
const ui=path.join(root,'app/src/main/java/com/ytfocus/app/ui');
const src=f=>fs.readFileSync(path.join(ui,f),'utf8');
const all=fs.readdirSync(ui).filter(f=>f.endsWith('.kt')).map(f=>[f,src(f)]);
const code=t=>t.split('\n').filter(l=>!/^\s*(\/\/|\/\*|\*|import)/.test(l)).join('\n');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
// 1. nothing is pinned to the physical left or right
for(const [f,t] of all){const c=code(t);
 ok(!/absolutePadding|absoluteOffset|Alignment\.(Top|Bottom|Center)?(Left|Right)\b|LayoutDirection\.(Ltr)\b|CompositionLocalProvider\(LocalLayoutDirection/.test(c),f+': no absolute left/right padding, alignment or forced layout direction');}
// 2. directional drawables mirror: every drawable that draws an arrow/chevron (ic_back) is autoMirrored
const dr=path.join(root,'app/src/main/res/drawable');
ok(/autoMirrored="true"/.test(fs.readFileSync(path.join(dr,'ic_back.xml'),'utf8')),'ic_back autoMirrored');
// 3. the text chevron U+203A on 8 Home/Topics rows is a right-pointing glyph in a string; in an RTL layout it must turn to U+2039
const uses=all.filter(([f,t])=>f!=='HexAtoms.kt'&&/\u203a/.test(code(t))).map(([f,t])=>f+':'+(code(t).match(/\u203a/g)||[]).length);
ok(uses.length>0,'chevron glyph users: '+uses.join(' '));
const atoms=code(src('HexAtoms.kt')).split('fun Entry')[1].split('\n@Composable')[0];  // Entry now holds an inline @Composable lambda (valueLabel); only a line-start annotation ends the function
ok(/LocalLayoutDirection\.current\s*==\s*[\w.]*LayoutDirection\.Rtl/.test(atoms)&&/replace\('\\u203a',\s*'\\u2039'\)/.test(atoms),'Entry turns the chevron U+203A into U+2039 when the layout direction is RTL');
ok(/Label\(shown,/.test(atoms),'Entry draws the mirrored text, while the spoken text still comes from value');
// 4. already right (table, no change): text fields leave textAlign/textDirection unset so Compose resolves the direction from the first strong character and the layout direction
for(const f of ['HomeScreen.kt','TopicsUi.kt'])ok(!/textAlign|textDirection/.test(code(src(f))),f+': text fields leave direction and alignment to Compose (Arabic + Latin keyword follows its first strong character)');
console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
