// font-scale-measure: reads the Compose source for text that can be cut or overlap when the system font is 1.3x / 1.5x / 2.0x or the display size is large. No device. Run: node tools/font-scale-measure.js
// Pins: (1) every Label has an explicit lines = (the default is 1 + ellipsis), the finite caps are listed; (2) no fixed height/max height on anything that holds text, fixed dp only on graphics; (3) BigButton/Action/Entry/Toggle only have min sizes.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');const dir=path.join(root,'app/src/main/java/com/ytfocus/app/ui');
const files=fs.readdirSync(dir).filter(f=>f.endsWith('.kt'));
const src=Object.fromEntries(files.map(f=>[f,fs.readFileSync(path.join(dir,f),'utf8')]));
let fail=0;const bad=m=>{fail++;console.log('FAIL '+m)};
const lineOf=(t,i)=>t.slice(0,i).split('\n').length;
// find calls NAME( ... ) with balanced parens
const calls=(t,name)=>{const out=[];const re=new RegExp('(?<![\\w.])'+name+'\\(','g');let m;while((m=re.exec(t))){let d=1,i=m.index+m[0].length;while(i<t.length&&d>0){const c=t[i];if(c==='(')d++;else if(c===')')d--;i++;}out.push({at:m.index,text:t.slice(m.index,i)});}return out;};
const tok=fs.readFileSync(path.join(dir,'HexTokens.kt'),'utf8');const g=n=>+tok.match(new RegExp(n+' = (\\d+)'))[1];
/* a dp argument as a number: a literal (48.dp) or a HexTokens name (HexTokens.RowMinDp.dp). The sizes moved into tokens,
   so a pin on the literal 48 stopped reading the code and called a min-only row a failure. */
const dpOf=e=>{const m=/^HexTokens\.(\w+)\.dp$/.exec(String(e).trim());if(m)return g(m[1]);const l=/^(\d+(?:\.\d+)?)\.dp$/.exec(String(e).trim());return l?+l[1]:null;};
const rows=[];
for(const f of files){if(f==='HexAtoms.kt'&&false)continue;for(const c of calls(src[f],'Label')){const txt=c.text;const l=lineOf(src[f],c.at);const m=txt.match(/lines = (Int\.MAX_VALUE|\d+)/);rows.push({f,l,lines:m?m[1]:'(default 1)',small:txt.slice(6,60).replace(/\s+/g,' '),full:txt.replace(/\s+/g,' ').slice(0,240)});}}
const decl=rows.filter(r=>r.f==='HexAtoms.kt'&&/^text: String, size/.test(r.small));
const uses=rows.filter(r=>!/^text: String, size/.test(r.small));
const noLines=uses.filter(r=>r.lines==='(default 1)');
const finite=uses.filter(r=>/^\d+$/.test(r.lines));
const unlimited=uses.filter(r=>r.lines==='Int.MAX_VALUE');
console.log('Label calls: '+uses.length+' ('+unlimited.length+' uncapped, '+finite.length+' capped, '+noLines.length+' with no lines argument)');
if(uses.length<40)bad('scanned too few Label calls: '+uses.length);
console.log('Capped / default-1 Labels (can end in an ellipsis when text grows):');
for(const r of [...finite,...noLines])console.log('  '+r.f+':'+r.l+'  lines='+r.lines+'  '+r.small);
// allowed capped Labels: the single "!" glyph; the Entry value (lines = 2, max 140 dp wide; its strings are measured by LinesAtLargeFontTest);
// the Entry title through titleLines (the reviewed exception: the topics list caps a typed name at 2 lines so the chevron
// never strands, the full name stays on the edit page, every other caller takes the Int.MAX_VALUE default; pinned by row-uncapped-test)
const allowCap=r=>(r.f==='HomeScreen.kt'&&/^"!"/.test(r.small))||(r.f==='HexAtoms.kt'&&/^(value|shown), muted/.test(r.small))||
 (r.f==='HexAtoms.kt'&&/^Label\(title, weight = FontWeight\.Medium, (muted = titleMuted, )?lines = titleLines\)/.test(r.full||''));
for(const r of [...finite,...noLines].filter(r=>!allowCap(r)))bad('a Label can be cut at large font: '+r.f+':'+r.l+' lines='+r.lines);
// fixed sizes
const fixed=[];
for(const f of files)src[f].split('\n').forEach((l,i)=>{if(/^\s*(\/\/|\*|\/\*)/.test(l))return;
  for(const m of l.matchAll(/\.(height|size|width|requiredHeight|requiredSize|requiredWidth)\((\d+(?:\.\d+)?)\.dp(?:, *(\d+)\.dp)?\)|\b(heightIn|sizeIn|widthIn)\([^)]*max[^)]*\)/g))fixed.push({f,l:i+1,what:m[0],line:l.trim().slice(0,100)});});
console.log('Fixed dp sizes in ui/ ('+fixed.length+'):');
/* A box capped above the keyboard is allowed only with the floor that makes the cap safe: the cap is the free space
   minus 96 dp and never under two lines plus the field padding, the box keeps its 48 dp minimum, and the field scrolls
   (maxLines > 1), so a large font wraps and scrolls inside the box instead of pushing the box under the keyboard.
   Before, one file's cap was named in this list by hand and the next file's cap read as an unlisted fixed size. */
const capFloor=v=>new RegExp('val '+v+' = \\(\\w+ - 96\\)\\.coerceAtLeast\\(2 \\* \\(HexTokens\\.InputSp \\+ HexTokens\\.LineExtraSp\\) \\+ 2 \\* HexTokens\\.FieldPadDp\\)');
const capOk=x=>{const m=/heightIn\(max = (\w+)\.dp\)/.exec(x.what);return !!m&&capFloor(m[1]).test(src[x.f]);};
const okFixed=x=>/^(Spacer|Box|Image|Row)/.test('')||
 (x.f==='HexAtoms.kt'&&/height\(1\.dp\)|size\(38\.dp, 23\.dp\)|size\(17\.dp\)/.test(x.what))||     /* divider, switch graphic */
 (x.f==='SetupScreen.kt'&&/height\(4\.dp\)/.test(x.what))||                                           /* step bar */
 (x.f==='Page.kt'&&/size\((48|24)\.dp\)/.test(x.what))||
 (x.f==='Page.kt'&&/widthIn\(max = 520\.dp\)/.test(x.what))||                                       /* page column width cap on wide screens; it scrolls vertically */                                              /* back button box and arrow */
 (x.f==='HomeScreen.kt'&&/size\(16\.dp\)/.test(x.what))||                                             /* check icon */
 (/width\(\d+\.dp\)/.test(x.what)&&/Spacer\(/.test(x.line))||                                         /* gaps */
 (x.f==='HexAtoms.kt'&&/widthIn\(max = 140\.dp\)/.test(x.what))||                                      /* Entry value column, lines = 2 */
 capOk(x);                                 /* keywords box capped above the keyboard; floor 2 lines + padding, the field scrolls */
for(const x of fixed){const ok=okFixed(x);console.log('  '+(ok?'ok   ':'CHECK ')+x.f+':'+x.l+'  '+x.what);if(!ok)bad('unlisted fixed size: '+x.f+':'+x.l+' '+x.line);}
for(const f of files.filter(f=>/heightIn\(max = \w+\.dp\)/.test(src[f]))){
  const maxL=[...src[f].matchAll(/maxLines = if \(singleLine\) 1 else (\d+)|maxLines = (\d+)/g)].map(m=>+(m[1]||m[2]));
  const scrolls=maxL.some(x=>x>1);
  console.log('  capped box in '+f+': floor = free space - 96 dp, at least two lines + padding, min 48 dp; maxLines '+maxL.join(' | ')+' -> '+(scrolls?'scrolls inside the box':'NO SCROLL, CAN CLIP'));
  if(!scrolls)bad('a capped box does not scroll, so a large font clips: '+f);
}
// heights that hold text are only minimums
const minOnly=[['Entry',/BoxWithConstraints\(Modifier\.fillMaxWidth\(\)\.then\(mod\)\.then\(click\)\.then\(group\)\.heightIn\(min = HexTokens\.RowMinDp\.dp\)/],/* dd6b4564: Entry root is a BoxWithConstraints (value stacks under the title when one row does not fit); the min height chain moved with it and its size moved into HexTokens.RowMinDp (52), still min-only (no fixed/max height on anything holding text) */['Toggle',/\.heightIn\(min = HexTokens\.ToggleMinDp\.dp\)\.padding\(horizontal = 16\.dp, vertical = HexTokens\.RowPadDp\.dp\),\s*verticalAlignment/],['BigButton',/heightIn\(min = HexTokens\.ButtonMinDp\.dp\)/],['Action',/Box\(Modifier\.heightIn\(min = 48\.dp\)\.widthIn\(min = 48\.dp\)/],['Page title row',/Row\(Modifier\.heightIn\(min = HexTokens\.HeaderMinDp\.dp\), verticalAlignment/],['Home status row',/Row\(Modifier\.heightIn\(min = 26\.dp\)\.semantics/]];
const all=Object.values(src).join('\n');
for(const [n,re] of minOnly){/* re.source escapes the dots (HexTokens\\.ButtonMinDp\\.dp), so the size is read from a copy with the backslashes out */
  const rs=re.source.replace(/\\/g,'');const t=/HexTokens\.(\w+)\.dp/.exec(rs);const v=t?g(t[1]):dpOf((/(\d+(?:\.\d+)?)\.dp/.exec(rs)||[])[1]+'.dp');const ok=re.test(all)&&v!==null&&v>0;console.log('  min-height only: '+n+' '+(ok?'ok ('+v+' dp minimum)':'MISSING'));if(!ok)bad('not min-only: '+n);}
// BigButton text has no maxLines, so it grows; Action label uncapped
const bb=src['HexAtoms.kt'].match(/fun BigButton[\s\S]*?\n}\n/);
if(!bb||/maxLines/.test(bb[0]))bad('BigButton text has a line cap');
// TextFields: maxLines is a scroll limit, not a clip
console.log('BasicTextField maxLines: '+[...all.matchAll(/maxLines = ([^,)]+)/g)].map(m=>m[1]).filter(x=>!/lines$/.test(x)).join(' | '));
// Entry and Toggle title column takes the width left by the value/switch (weight(1f)), so a long title wraps instead of pushing the control out
if(!/Column\(Modifier\.weight\(1f\)\)/.test(src['HexAtoms.kt']))bad('RowTitle column has no weight(1f)');
// the BigButton arithmetic from the code values (sp = dp at fontScale 1.0; line height = size + LineExtraSp)
const bs=g('ButtonSp'),ex=g('LineExtraSp'),mn=g('ButtonMinDp');
console.log('BigButton: one line = '+(bs+ex)+' sp * scale + 16 dp padding vs min '+mn+' dp');
for(const s of [1.0,1.3,1.5,2.0]){const h=(bs+ex)*s+16;console.log('  fontScale '+s+': one line needs '+h.toFixed(1)+' dp -> box '+Math.max(h,mn).toFixed(1)+' dp ('+(h>mn?'grows, nothing clipped':'min height holds')+'); two lines '+(2*(bs+ex)*s+16).toFixed(1)+' dp');}
if(!fail)console.log('ok every Label has an explicit lines, every listed cap is justified, no fixed height holds text');
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
