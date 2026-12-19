// Large text (font scale 2.0, Bold text) and TalkBack: what the Compose code guarantees, read from the sources. NOT compiled, NOT run on a device.
// Accessibility only; wrapping and cut text are measured in docs/TEXT_OVERFLOW*.md by another model and are not repeated here.
// Run: node tools/large-text-a11y-model-test.js [ui-dir]
const fs=require('fs'),path=require('path');
const dir=process.argv[2]||path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const files=fs.readdirSync(dir).filter(f=>f.endsWith('.kt'));
const src={};for(const f of files)src[f]=fs.readFileSync(path.join(dir,f),'utf8');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const all=Object.entries(src);
const hits=(rx)=>{const r=[];for(const [f,s] of all)s.split('\n').forEach((l,i)=>{if(rx.test(l)&&!/^\s*(import|\/\*|\/\/|\*)/.test(l))r.push(f+':'+(i+1))});return r};
ok(files.length>=15,'read '+files.length+' UI files');
// 1. layout and semantics do not branch on the font scale, so the TalkBack order is the composition order at every scale
// Entry alone may measure (BoxWithConstraints, TextMeasurer, LocalDensity) to stack the value under the title; everything else may not
const HA=src['HexAtoms.kt'],es=HA.indexOf('\nfun Entry('),ee=HA.indexOf('\n}\n',es)+3;
ok(es>0&&ee>es,'found the Entry function');
const entryBody=HA.slice(es,ee);
const blank=HA.slice(0,es)+HA.slice(es,ee).replace(/[^\n]/g,' ')+HA.slice(ee);
// the keywords-box keyboard cap (HomeScreen, from the text-overflow lane): at font 2.0 the IME can cover the box, so
// its height is capped to the space above the keyboard - deliberate; blank those lines like the Entry body.
const hs0=src['HomeScreen.kt'],capA=hs0.indexOf('val kwBring = remember'),capB=hs0.indexOf('val kwCapDp');
ok(capA>0&&capB>capA,'found the deliberate keywords keyboard-cap block (kwBring..kwCapDp)');
const capEol=hs0.indexOf('\n',capB);
const hsBlank=hs0.slice(0,capA)+hs0.slice(capA,capEol).replace(/[^\n]/g,' ')+hs0.slice(capEol);
ok(/val kwCapDp = \(kwFreeDp - 96\)\.coerceAtLeast\(2 \* \(HexTokens\.InputSp \+ HexTokens\.LineExtraSp\)/.test(hs0),'kwCapDp caps the keywords box to the space above the IME, never below 2 text lines');
/* TopicEditPage altDefault (5d0a724d, lint): LocalConfiguration is read only to copy the Configuration and setLocale the OTHER language for its default topic name; no fontScale, width or density in the block */
const tuA=(src['TopicsUi.kt']||'').indexOf('val curCfg = androidx.compose.ui.platform.LocalConfiguration.current'),tuB=(src['TopicsUi.kt']||'').indexOf('getString(R.string.topic_new_name)',tuA);
ok(tuA>0&&tuB>tuA&&/cfg\.setLocale\(/.test(src['TopicsUi.kt'].slice(tuA,tuB))&&!/fontScale|screenWidthDp|densityDpi|LocalDensity/.test(src['TopicsUi.kt'].slice(tuA,tuB)),'TopicEditPage altDefault reads LocalConfiguration only to set the other locale');
const tuEol=tuA>0?src['TopicsUi.kt'].indexOf('\n',tuB):-1;
const tuBlank0=tuA>0?src['TopicsUi.kt'].slice(0,tuA)+src['TopicsUi.kt'].slice(tuA,tuEol).replace(/[^\n]/g,' ')+src['TopicsUi.kt'].slice(tuEol):'';
/* TopicEditPage Field (lane topic-landscape-ime, 2026-12-10): LocalDensity is read only to turn the keyboard inset into px for
   the re-scroll trigger below. It is not a layout or semantics decision on font scale or width: the box's size, text and
   semantics do not depend on it and nothing is drawn from it. Same shape as the HomeScreen cap block above. */
const tuImeA=(src['TopicsUi.kt']||'').indexOf('val imePx = WindowInsets.ime.getBottom(LocalDensity.current)');
const tuImeB=tuImeA>0?(src['TopicsUi.kt']||'').indexOf('runCatching { bring.bringIntoView() }',tuImeA):-1;
const tuImeEol=tuImeB>0?(src['TopicsUi.kt']||'').indexOf('\n',tuImeB):-1;
ok(tuImeA>0&&tuImeB>tuImeA,'found the deliberate Field keyboard re-scroll block (imePx..bringIntoView)');
const tuBlank=tuImeA>0?tuBlank0.slice(0,tuImeA)+tuBlank0.slice(tuImeA,tuImeEol).replace(/[^\n]/g,' ')+tuBlank0.slice(tuImeEol):tuBlank0;
/* TopicEditPage Field cap (2026-12-10): the box is capped from the free space above the keyboard, so its natural height
   depends on the live font scale and on the window height. Same shape and same reason as the HomeScreen cap block above:
   the cap only ever shrinks a box that cannot fit, it never hides information, and the caption above the box is not
   affected. The block is exempt here, and pinned by tools/ime-topic-box-cap-test.js instead. */
const tuCapA=(src['TopicsUi.kt']||'').indexOf('val boxDensity = LocalDensity.current');
const tuCapB=tuCapA>0?(src['TopicsUi.kt']||'').indexOf('val boxCapOn = boxNaturalDp > boxFreeDp - 96',tuCapA):-1;
const tuCapEol=tuCapB>0?(src['TopicsUi.kt']||'').indexOf('\n',tuCapB):-1;
ok(tuCapA>0&&tuCapB>tuCapA,'found the deliberate Field cap block (boxDensity..boxCapOn)');
const tuBlank2=tuCapA>0?tuBlank.slice(0,tuCapA)+tuBlank.slice(tuCapA,tuCapEol).replace(/[^\n]/g,' ')+tuBlank.slice(tuCapEol):tuBlank;
/* PageScaffold header slot (2026-12-19): LocalDensity is read once to turn one title line (TitleSp + LineExtraSp, both in sp)
   into a MIN height for the trailing slot, so a two-line step count at 2.0 is centred in it and never clipped. A floor is not a
   layout or semantics decision on the font scale: the title still wraps in sp and the slot only ever grows. Same shape as the
   HomeScreen cap block above; pinned here and by tools/font-scale-display-test.js. */
const pgA=(src['Page.kt']||'').indexOf('val lineH = with(');
const pgEol=pgA>0?(src['Page.kt']||'').indexOf('\n',pgA):-1;
ok(pgA>0,'found the deliberate header-slot min-height line (lineH)');
ok(/heightIn\(min = lineH\)/.test(src['Page.kt']||'')&&((src['Page.kt']||'').match(/\blineH\b/g)||[]).length===2,'the header-slot floor is used only as heightIn(min = lineH), nowhere else');
const pgBlank=pgA>0?src['Page.kt'].slice(0,pgA)+src['Page.kt'].slice(pgA,pgEol).replace(/[^\n]/g,' ')+src['Page.kt'].slice(pgEol):(src['Page.kt']||'');
/* PageScaffold header (2026-12-19): the header measures the title's longest word and the count at the live font scale to
   decide whether the two fit on one line, so this block depends on width and density by design - the same rule Entry's
   value uses. The measure only chooses between two layouts: it never sizes text, and the stacked layout shows both. */
const pgmA=(src['Page.kt']||'').indexOf('BoxWithConstraints(Modifier.fillMaxWidth())');
const pgmB=pgmA>0?(src['Page.kt']||'').indexOf('val stacked =',pgmA):-1;
const pgmEol=pgmB>0?(src['Page.kt']||'').indexOf('\n',pgmB):-1;
ok(pgmA>0&&pgmB>pgmA,'found the deliberate header measure block (BoxWithConstraints..stacked)');
ok((src['Page.kt']||'').match(/\bstacked\b/g)?.length===2,'the measure only decides stacking: stacked is set once and read once');
const pgBlank2=pgmA>0?src['Page.kt'].slice(0,pgmA)+src['Page.kt'].slice(pgmA,pgmEol).replace(/[^\n]/g,' ')+src['Page.kt'].slice(pgmEol):(src['Page.kt']||'');
const scanRx=/fontScale|LocalDensity|LocalConfiguration|BoxWithConstraints|FlowRow|FlowColumn|WindowSizeClass|screenWidthDp|LocalWindowInfo|SubcomposeLayout/;
const dep=[];for(const [f,t] of all)(f==='HexAtoms.kt'?blank:f==='HomeScreen.kt'?hsBlank:f==='TopicsUi.kt'?tuBlank2:f==='Page.kt'?pgBlank2:t).split('\n').forEach((l,i)=>{if(scanRx.test(l)&&!/^\s*(import|\/\*|\/\/|\*)/.test(l))dep.push(f+':'+(i+1))});
ok(dep.length===0,'outside Entry no layout or semantics depends on the font scale or the width: '+JSON.stringify(dep));
// 2. every text size is sp (follows the system font size); none is dp
const fs_=hits(/fontSize\s*=/);const notSp=fs_.filter(h=>{const [f,n]=h.split(':');return !/\.sp\b/.test(src[f].split('\n')[n-1])});
ok(fs_.length>=6&&notSp.length===0,fs_.length+' fontSize sites, all in sp, not sp: '+JSON.stringify(notSp));
ok(hits(/TextUnit\(|\.dp\.value|fontSize\s*=.*\.dp/).length===0,'no text size is converted from dp');
// 3. text caps: only these sites cap lines; each one keeps the full text for TalkBack
const lines=hits(/\blines\s*=\s*\d/).map(h=>h.split(':')[0]).sort();
/* 3 now: the second HexAtoms site is the header-slot chevron (ChevronGlyph, lines = 1, clearAndSetSemantics: decoration, no text is lost to TalkBack) */
ok(JSON.stringify(lines)===JSON.stringify(['HexAtoms.kt','HexAtoms.kt','HomeScreen.kt']),'finite lines = N only in Entry value and the chevron (HexAtoms), the Home "!" mark (HomeScreen): '+JSON.stringify(lines));
const maxl=hits(/\bmaxLines\s*=/).map(h=>h.split(':')[0]).sort();
ok(JSON.stringify(maxl)===JSON.stringify(['HexAtoms.kt','HomeScreen.kt','HomeScreen.kt','TopicsUi.kt']),'maxLines only in Label (HexAtoms), the Keywords box and the channel whitelist box (HomeScreen), the topic Field (TopicsUi): '+JSON.stringify(maxl));
const ent=src['HexAtoms.kt'].split('\n').find(l=>/Label\(shown, muted = true, lines = 2/.test(l))||'';
ok(/clearAndSetSemantics\s*\{[^}]*text\s*=\s*AnnotatedString\(spoken\)/.test(ent),'Entry value (2 lines, ellipsis) speaks the FULL string "spoken", so a cut on screen is not a cut in TalkBack');
const sp=src['HexAtoms.kt'].match(/val spoken = [^\n]*/)||[''];
ok(/state \?: value\.filter \{ it\.isLetterOrDigit\(\) \|\| it == ' ' \}\.trim\(\)/.test(sp[0]),'spoken value = state, else the value with glyphs removed (no length limit)');
const bang=src['HomeScreen.kt'].split('\n').find(l=>/Label\("!", /.test(l))||'';
ok(/lines = 1/.test(bang)&&/clearAndSetSemantics\s*\{\s*\}/.test(bang),'Home "!" mark is one line and decorative (silent): the state is spoken by the row');
ok(/BasicTextField/.test(src['HomeScreen.kt'])&&/BasicTextField/.test(src['TopicsUi.kt']),'text boxes are BasicTextField: their text and caps scroll inside the box, the field keeps its full value for TalkBack');
// 4. stacked rows: title column first, then the value or the switch; the row is one node (Entry clickable, Toggle toggleable merge their children)
const A=src['HexAtoms.kt'];
const eb=A.slice(A.indexOf('fun Entry('),A.indexOf('fun Toggle('));const tb=A.slice(A.indexOf('fun Toggle('),A.indexOf('fun BigButton('));
// Entry measures and may stack. Invariants that keep it ONE stop with the same spoken order in both layouts:
const bwc=entryBody.indexOf('BoxWithConstraints(');const stk=entryBody.indexOf('if (stacked)');const bline=entryBody.slice(bwc,entryBody.indexOf('\n',bwc));
ok(bwc>0&&bwc<stk,'Entry: one BoxWithConstraints holds both layouts');
ok(/\.then\(click\)\.then\(group\)/.test(bline),'Entry: click and mergeDescendants sit on the outer box, outside both layouts: one TalkBack stop whether stacked or not');
const colB=entryBody.slice(stk,entryBody.indexOf('} else Row('));const rowB=entryBody.slice(entryBody.indexOf('} else Row('));
const o=(t,x)=>t.indexOf(x);
ok(o(colB,'Label(title')>=0&&o(colB,'Label(title')<o(colB,'Label(note')&&o(colB,'Label(note')<o(colB,'valueLabel()'),'Entry stacked: spoken order title, note, value');
ok(o(rowB,'RowTitle(title, note)')>=0&&o(rowB,'RowTitle(title, note)')<o(rowB,'valueLabel()'),'Entry not stacked: RowTitle (title, note) before the value, as before');
ok((entryBody.match(/valueLabel\(\)/g)||[]).length===2,'valueLabel() is called once per layout (one value node, never both)');
const vl=entryBody.slice(entryBody.indexOf('val valueLabel'),entryBody.indexOf('if (stacked) Column('));
ok(/clearAndSetSemantics\s*\{[^}]*text\s*=\s*AnnotatedString\(spoken\)/.test(vl)&&/lines = 2/.test(vl),'Entry: the single value Label (both layouts) keeps clearAndSetSemantics with the full spoken text');
ok(/Modifier\.fillMaxWidth\(\), verticalAlignment = Alignment\.CenterVertically, horizontalArrangement = Arrangement\.spacedBy\(10\.dp\)/.test(rowB),'Entry not stacked: the Row is unchanged (centered, 10 dp gap)');
ok(/val stacked = hasValue && entryStacks\(/.test(entryBody),'Entry: a row with no value never stacks (stays the plain Row)');
ok(!/semantics\s*\{[^}]*(contentDescription|stateDescription|traversalIndex|isTraversalGroup)/.test(colB),'Entry stacked: the column adds no semantics of its own (no extra description or order)');
const ef=HA.match(/internal fun entryStacks\([^)]*\)[^\n]*\n[^\n]*/)||[''];
ok(/valueDp > 0f && maxWordDp \+ gapDp \+ valueDp > availDp/.test(ef[0]),'entryStacks is a pure width rule: it takes numbers only, no text or semantics');
ok(tb.indexOf('RowTitle(title, note)')>0&&tb.indexOf('RowTitle(title, note)')<tb.indexOf('Box(Modifier.size(38.dp'),'Toggle: title and note come before the switch drawing');
ok(/\.clickable\(role = role/.test(eb)&&/semantics\(mergeDescendants = true\)/.test(eb),'Entry: clickable (merges children) for an action, mergeDescendants for a state-only row: one TalkBack stop per row');
ok(/\.toggleable\(on, enabled = enabled, role = Role\.Switch/.test(tb),'Toggle: toggleable Role.Switch merges title, note and state into one stop');
ok(/if \(label != null\) contentDescription = label/.test(tb),'Toggle: an explicit label replaces the merged title and note');
const lb=hits(/\blabel = /);ok(lb.length===3&&/\$title\. \$note/.test(src['HomeScreen.kt'])&&/topic_on_named/.test(src['TopicsUi.kt']),'the 3 label call sites (Home setting rows, the channel whitelist switch, the named topic switch) keep the title, and the note where there is one: '+JSON.stringify(lb));
ok(!/Modifier\.size\(38\.dp, 23\.dp\)[^\n]*(contentDescription|text\s*=)/.test(tb),'the switch drawing has no text of its own: no duplicate with the state the toggle speaks');
// 5. fixed dp sizes: none holds text (they are lines, the switch drawing, icons, the 48 dp back target, the step bar)
const RXF=/\.(size|height|width)\(\s*\d+(\.\d+)?\.dp(\s*,\s*\d+(\.\d+)?\.dp)?\s*\)/g;
const byFile={},fx=[];for(const [f,t] of all){t.split('\n').forEach((l,i)=>{if(/^\s*(import|\/\*|\/\/|\*)/.test(l))return;const m=l.match(RXF);if(m){byFile[f]=(byFile[f]||0)+m.length;fx.push(f+':'+(i+1))}})}
/* SetupScreen's 1 was the 4 dp step bar: gone, the step count is header text now (PageScaffold trailing). Nothing replaced it. */
ok(JSON.stringify(byFile)===JSON.stringify({'HexAtoms.kt':3,'HomeScreen.kt':3,'Page.kt':2}),'fixed dp size sites by file: '+JSON.stringify(byFile));
const holdsText=fx.filter(h=>{const [f,n]=h.split(':');return /Label\(|BasicText\(|Text\(/.test(src[f].split('\n')[n-1])});
ok(holdsText.length===0,'no fixed dp size sits on a line that draws text: '+JSON.stringify(holdsText));
console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
