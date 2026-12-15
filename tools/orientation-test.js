// a11y-orientation: landscape on a 320 dp-high screen. (1) no orientation lock and no configChanges (rotation recreates the activity, so user-visible state must survive it); (2) every page is one vertically scrolling column inside safeDrawingPadding, so nothing is pinned over the main button; (3) no BigButton or Action is aligned to a screen edge; (4) state that matters survives rotation (Settings Undo window); (5) numbers.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const ui=path.join(R,'app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const man=fs.readFileSync(path.join(R,'app/src/main/AndroidManifest.xml'),'utf8');
ck('no screenOrientation lock',!/screenOrientation/.test(man));
ck('no resizeableActivity=false',!/resizeableActivity="false"/.test(man));
ck('no configChanges on the activity (rotation recreates it; state must be saveable)',!/configChanges/.test(man));
const pg=rd('Page.kt');const sc=pg.slice(pg.indexOf('fun PageScaffold('));
ck('PageScaffold: safeDrawingPadding around the page',/safeDrawingPadding\(\)/.test(sc));
ck('PageScaffold: the content column scrolls vertically (saveable)',/\.verticalScroll\(androidx\.compose\.runtime\.saveable\.rememberSaveable\(saver = androidx\.compose\.foundation\.ScrollState\.Saver\) \{ androidx\.compose\.foundation\.ScrollState\(0\) \}\)/.test(sc));
ck('PageScaffold: bottom padding after the last item (the last button is not under the edge)',/padding\(top = HexTokens\.PageTopDp\.dp, bottom = HexTokens\.PageBottomDp\.dp\)/.test(sc));
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
for(const f of files){const t=rd(f);
  if(/\bBigButton\(/.test(t)&&f!=='HexAtoms.kt')ck(f+': BigButton only inside PageScaffold',/PageScaffold\(/.test(t));
  const lines=t.split('\n');
  lines.forEach((l,i)=>{ if(/Alignment\.(Bottom|BottomCenter|BottomEnd|BottomStart)|\.align\(Alignment\.Bottom|fillMaxHeight\(\)/.test(l)&&!/^\s*(\/\/|\*)/.test(l)) ck(f+':'+(i+1)+' nothing is pinned to the bottom or forced to full height: '+l.trim().slice(0,80),false);});
}
const st=rd('SettingsScreen.kt');
ck('Settings Undo window survives rotation (rememberSaveable)',/var undoOpen by rememberSaveable \{ mutableStateOf\(false\) \}/.test(st));
// numbers: landscape phone, 320 dp high
/* the numbers the page draws, read from HexTokens (Hex's own rhythm): 12 dp top, 24 dp bottom,
   52 dp header row, 52 dp primary button, 16 dp between blocks */
const tok=rd('HexTokens.kt'), num=n=>+(tok.match(new RegExp(n+' = (\\d+)'))||[])[1];
const H=320,bars=24,top=num('PageTopDp'),bottom=num('PageBottomDp'),header=num('HeaderMinDp'),btn=num('ButtonMinDp'),gap=num('BlockGapDp');
const room=H-bars-top-bottom;
console.log('model: '+room+' dp of scroll viewport below the status bar; header '+header+' dp + one button '+btn+' dp + gap '+gap+' = '+(header+btn+gap)+' dp fits without scrolling: '+((header+btn+gap)<=room));
ck('model: header and one main button fit in the viewport',header+btn+gap<=room);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
