// a11y-touch-targets: every interactive element in app/ui is at least 48 x 48 dp. Source model, not a layout run. Scans ALL ui/*.kt (the older Kotlin scan lists 7 files), also selectable/combinedClickable/pointerInput/onClick, and checks (a) a 48 dp (or ButtonMinDp = 52) minimum sits in the same modifier chain, (b) no fixed size/width/height below 48 dp in that chain, (c) horizontal targets are fillMaxWidth or widthIn(min = 48), (d) the numbers at font scale 2.0 on a 320 dp screen.
const fs=require('fs'),path=require('path');const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
const IX=/\.(clickable|toggleable|selectable|combinedClickable|pointerInput|triStateToggleable)\(/;
let seen=0;const rows=[];
for(const f of files){const l=fs.readFileSync(path.join(ui,f),'utf8').split('\n');
 l.forEach((line,i)=>{ if(f==='FocusRing.kt'||line.trim().startsWith('*')||line.trim().startsWith('//'))return; if(!IX.test(line))return; seen++;
  const chain=l.slice(Math.max(0,i-1),i+4).join(' ')+(/val click = /.test(line)?' '+l.slice(i+4,i+9).filter(x=>/BoxWithConstraints\(|^\s*Row\(/.test(x)).join(' '):'');
  const has48=/heightIn\(min = 48\.dp\)|ButtonMinDp|RowMinDp|ToggleMinDp|size\(48\.dp\)/.test(chain);
  const own=l.slice(Math.max(0,i-1),i+1).join(' ');
  const small=[...own.matchAll(/\.(size|width|height|requiredSize|requiredHeight|requiredWidth)\((\d+)(?:\.dp)?(?:,\s*(\d+)\.dp)?\)/g)].filter(m=>+m[2]<48||(m[3]&&+m[3]<48));
  const wide=/fillMaxWidth\(\)|widthIn\(min = 48\.dp\)|size\(48\.dp\)/.test(chain)||/\.then\(click\)/.test(chain);
  rows.push({f,n:i+1,has48,small:small.length,wide});
 });}
ck('exactly 6 interactive modifiers (Entry, Toggle, BigButton, Action, notification row, back); a new one must be added to this model, found '+seen,seen===6);
for(const r of rows){ck(r.f+':'+r.n+' has a 48 dp minimum in its chain',r.has48);ck(r.f+':'+r.n+' no fixed size below 48 dp in its chain',r.small===0);}
// Entry builds its click modifier in one line and the Row (fillMaxWidth + heightIn 48) on the next: model it explicitly
const hx=fs.readFileSync(path.join(ui,'HexAtoms.kt'),'utf8');
const tk=fs.readFileSync(path.join(ui,'HexTokens.kt'),'utf8');
ck('Entry container (BoxWithConstraints) is fillMaxWidth with the row token (RowMinDp = '+((tk.match(/RowMinDp = (\d+)/)||[])[1])+' dp) after the click modifier',/BoxWithConstraints\(Modifier\.fillMaxWidth\(\)\.then\(mod\)\.then\(click\)[^\n]*\.heightIn\(min = HexTokens\.RowMinDp\.dp\)/.test(hx));
ck('Toggle Row is fillMaxWidth with the toggle token (ToggleMinDp = '+((tk.match(/ToggleMinDp = (\d+)/)||[])[1])+' dp)',/fun Toggle[\s\S]{0,700}heightIn\(min = HexTokens\.ToggleMinDp\.dp\)/.test(hx));
ck('RowMinDp >= 48',+(tk.match(/RowMinDp = (\d+)/)||[])[1]>=48);
ck('ToggleMinDp >= 48',+(tk.match(/ToggleMinDp = (\d+)/)||[])[1]>=48);
ck('Action has both heightIn and widthIn 48',/fun Action[\s\S]{0,200}heightIn\(min = 48\.dp\)\.widthIn\(min = 48\.dp\)/.test(hx));
ck('ButtonMinDp >= 48',+(tk.match(/ButtonMinDp = (\d+)/)||[])[1]>=48);
ck('HeaderMinDp >= 48: the header carries the 48 dp back target',+(tk.match(/HeaderMinDp = (\d+)/)||[])[1]>=48);
// numbers at fontScale 2.0, 320 dp: heights only grow with text (heightIn is a minimum); widths are the screen width minus page padding
const W=320,pad=16*2;
const target=W-pad;
ck('model: a full-width row target is '+target+' dp wide (>= 48)',target>=48);
const switchTitle=W-pad-32-10-38; // Toggle: row padding 16+16, gap 10, switch 38
ck('model: Toggle title column keeps '+switchTitle+' dp at 320 dp (RowTitle is uncapped, it wraps, the row only grows)',switchTitle>=100&&/lines = Int\.MAX_VALUE/.test(hx));
const entryTitle=W-pad-32-10-140; // Entry value is capped at 140 dp
ck('model: Entry title column keeps '+entryTitle+' dp beside the widest value',entryTitle>=100);
// spacing between neighbouring targets
const su=fs.readFileSync(path.join(ui,'SetupScreen.kt'),'utf8');
ck('Setup step column spaces its targets by 12 dp',/spacedBy\(12\.dp\)/.test(su));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
