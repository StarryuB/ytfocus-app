// toggle-lines: a Toggle title wraps without a line cap (large system font), and the tests that pin it say so.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const atoms=rd('app/src/main/java/com/ytfocus/app/ui/HexAtoms.kt');
const tg=atoms.slice(atoms.indexOf('fun Toggle('));
ck('Toggle uses the uncapped RowTitle',/RowTitle\(title, note\)/.test(tg.slice(0,tg.indexOf('fun BigButton'))));
ck('Toggle comment says the title wraps without a cap',/wraps without a cap/.test(tg.slice(0,tg.indexOf('fun BigButton'))));
const hs=rd('app/src/test/java/com/ytfocus/app/ui/HexScreensTest.kt');
ck('HexScreensTest pins the uncapped RowTitle',hs.includes('RowTitle(title, note)')&&!hs.includes('titleLines'));
const la=rd('app/src/test/java/com/ytfocus/app/ui/LinesAtLargeFontTest.kt');
const t=la.slice(la.indexOf('fun toggleTitles'));
ck('LinesAtLargeFontTest toggle test is the 4-line one',/fun toggleTitlesFitFourLines\(\)/.test(la)&&!/FitThreeLines/.test(la));
ck('toggle test asserts n > 4 at 248dp',/n > 4/.test(t)&&/248f/.test(t)&&/max 4/.test(t));
ck('320dp limit is written down',/208 ?dp/.test(la)&&/t_hideMoreFromYouTube/.test(la));
ck('Toggle is the only 4-title-line user in the HEX doc table',/title up to 2 to 4 lines/.test(rd('docs/HEX-DESIGN.md')));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
