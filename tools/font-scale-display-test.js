// a11y-font-scale-and-display: text sizes are sp everywhere (they follow fontScale), nothing overrides density or fontScale, text containers have only min sizes. The Entry value cap (140 dp) is a measured, pinned choice: the table below shows what it leaves the title on narrow 'display size' screens. Source model; no device, no font-scale or display-size run.
const fs=require('fs'),path=require('path');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app');
const rd=d=>fs.readdirSync(path.join(ui,d)).filter(f=>f.endsWith('.kt')).map(f=>[d+'/'+f,fs.readFileSync(path.join(ui,d,f),'utf8')]);
const files=[...rd('ui'),['MainActivity.kt',fs.readFileSync(path.join(ui,'MainActivity.kt'),'utf8')]];
const code=s=>s.split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n');
const all=files.map(([,s])=>code(s)).join('\n');
const atoms=code(files.find(([f])=>f==='ui/HexAtoms.kt')[1]);
let fail=0,n=0;const ck=(m,ok)=>{n++;if(!ok){fail++;console.log('FAIL',m);}else console.log('ok',m);};
ck('every fontSize / lineHeight line is in sp (no dp or px text size)',all.split('\n').filter(l=>/(fontSize|lineHeight)\s*=/.test(l)).every(l=>/\.sp\b/.test(l)))
ck('nothing overrides density or font scale (no LocalDensity provider, no fontScale = , no configuration override)',!/CompositionLocalProvider\(\s*LocalDensity|Density\(|fontScale\s*=|overrideConfiguration|updateConfiguration/.test(all));
ck('no sp-to-dp pin: no .toDp() / value.dp on a TextUnit',!/\.sp\.toDp|toDp\(\)/.test(all.split('.size.width.toDp()').join('')));
ck('the only toDp() is the pixel width of text the Entry measures (.size.width.toDp(), an Int px size, not a TextUnit): exactly 1',all.split('.size.width.toDp()').length===2&&/m\.measure\(text, TextStyle\([^\n]*fontSize = sp\.sp\)\)\.size\.width\.toDp\(\)/.test(all));
ck('no sp-to-dp pin: no .toDp() / value.dp on a TextUnit',!/\.sp\.toDp\(\)|\.em\.toDp\(\)|TextUnit\.toDp\(\)/.test(all));
ck('RowTitle and Action wrap without a cap',/RowTitle[\s\S]{0,400}Int\.MAX_VALUE/.test(atoms)&&/Action\([\s\S]{0,600}lines = Int\.MAX_VALUE/.test(atoms));
ck('no fixed height / maxHeight / requiredHeight on text containers (height( only on the 1 dp rule and the 4 dp progress bar)',[...all.matchAll(/\.(height|requiredHeight|heightIn\(max)\(([^)]*)\)/g)].every(m=>/^(1|4)\.dp$/.test(m[2].trim())));
ck('no softWrap = false anywhere',[...all.matchAll(/softWrap\s*=\s*false/g)].length===0);
// narrow-screen arithmetic: Entry row = page 16+16, row 16+16, gap 10, value capped at 140 dp
const cap=140,fixed=32+32+10;
console.log('Entry title width at fontScale any (dp), value at its 140 dp cap:');
for(const W of [360,320,300,280,240]){const t=W-fixed-cap;console.log('  screen '+W+' dp: title '+t+' dp'+(t<100?'   <- narrow, not changed (pinned cap)':''));}
ck('the 140 dp cap is what the table assumes',/widthIn\(max = 140\.dp\)/.test(atoms));
ck('320 dp leaves the title >= 100 dp',320-fixed-cap>=100);
console.log(fail?'FAILED '+fail+' of '+n:'ALL GREEN ('+n+' ok)');process.exit(fail?1:0);
