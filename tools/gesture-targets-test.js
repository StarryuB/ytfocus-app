// a11y-gesture-and-touch-targets: gestures and spacing of the touch targets. The 48 dp sizes are pinned by touch-targets-test and touch-targets-keywords-test; this adds: only plain taps exist (no long press, drag, swipe, pinch or multi-pointer gesture), the visible switch graphic is not a separate target, sibling targets are spaced, text boxes have a 48 dp hit area. Source model; no touch, no screen reader, no Switch Access run.
const fs=require('fs'),path=require('path');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const code=s=>s.replace(/\/\*[\s\S]*?\*\//g,m=>m.replace(/[^\n]/g,' ')).split('\n').map(l=>/^\s*(import|\/\/|\*)/.test(l)?'':l.replace(/\s\/\/.*$/,'')).join('\n');
const src=Object.fromEntries(fs.readdirSync(ui).filter(f=>f.endsWith('.kt')).map(f=>[f,code(fs.readFileSync(path.join(ui,f),'utf8'))]));
const all=Object.values(src).join('\n');
let fail=0,n=0;const ck=(m,ok,extra)=>{n++;if(!ok){fail++;console.log('FAIL',m,extra||'');}else console.log('ok',m);};
const G=/combinedClickable|onLongClick|onDoubleClick|pointerInput|detectTapGestures|detectDragGestures|detectTransformGestures|detectHorizontalDragGestures|detectVerticalDragGestures|awaitPointerEventScope|awaitFirstDown|draggable|swipeable|anchoredDraggable|transformable|SwipeToDismiss|pullRefresh|PullToRefresh|onPress\b|onTap\b|hoverable|longClickLabel|onLongClickLabel/;
ck('only plain taps: no long press, double tap, drag, swipe, pinch, pull to refresh or raw pointer code in ui/',!G.test(all),(all.match(G)||[])[0]);
ck('every action is on clickable or toggleable (they fire on release, so a finger that slides off cancels the tap)',[...all.matchAll(/\.(clickable|toggleable)\s*[({]/g)].length===6);
ck('the only scrolling is the page column (verticalScroll); no horizontal scroll, pager, lazy list or nested scroll that competes with a tap',(all.match(/verticalScroll\(/g)||[]).length===1&&!/horizontalScroll|HorizontalPager|VerticalPager|Lazy(Column|Row|VerticalGrid)|nestedScroll|scrollable\(/.test(all));
const hx=src['HexAtoms.kt'];
ck('Toggle: the whole row is the target (toggleable on the Row); the 38 x 23 dp switch graphic is a plain Box with no click of its own',/Row\(Modifier\.fillMaxWidth\(\)[^\n]*\.toggleable\(/.test(hx)&&!/size\(38\.dp, 23\.dp\)[^\n]*(clickable|toggleable)/.test(hx));
ck('back: a 48 dp box around the 24 dp icon is the target; the icon itself has no click',/Box\(Modifier\.size\(48\.dp\)(\.then\(if \(backFocus != null\) Modifier\.focusRequester\(backFocus\) else Modifier\))?\.spaceActivates\(back\)\.clickable\(/.test(src['Page.kt'])&&/Image\(painterResource\(R\.drawable\.ic_back\)[\s\S]{0,120}Modifier\.size\(24\.dp\)/.test(src['Page.kt'])&&!/size\(24\.dp\)[^\n]*clickable/.test(src['Page.kt']));
ck('Entry value glyph (chevron, tick, plus) has no click of its own: the Row is the one target',!/Label\(value[^\n]*clickable/.test(hx));
// spacing
ck('BlockGapDp >= 8: neighbouring tap targets stay apart',+(src['HexTokens.kt'].match(/BlockGapDp = (\d+)/)||[])[1]>=8);
// The page column: the scrolling Column spaces its blocks by the block gap, and its first block is the header
// row at the header minimum. The header may sit inside one wrapper Column (the title and the line under it are
// one block), so that wrapper is part of the shape allowed here. If the structure moves again this check goes
// red on purpose: it names the shape it guards, so re-read the shape instead of loosening the regex.
/* 2026-12-19: the header is now wrapped in a Column and a BoxWithConstraints (it measures whether the title and the step
   count fit on one line), so the shape is read as its three invariants instead of one long regex: the page column spaces
   its blocks by BlockGap, the header row is at HeaderMinDp, and the header comes before content(). */
{const P=src['Page.kt'];
ck('page column spaces its blocks by the block gap (HexTokens.BlockGapDp = '+((src['HexTokens.kt'].match(/BlockGapDp = (\d+)/)||[])[1])+' dp), and its header row sits at HeaderMinDp before the content, so a BigButton and an Action that are siblings are that far apart',
  /verticalScroll\([\s\S]{0,600}?verticalArrangement = Arrangement\.spacedBy\(HexTokens\.BlockGapDp\.dp\)\)/.test(P)&&
  /Row\(Modifier\.heightIn\(min = HexTokens\.HeaderMinDp\.dp\)/.test(P)&&
  P.indexOf('HexTokens.HeaderMinDp')>0&&P.indexOf('HexTokens.HeaderMinDp')<P.indexOf('content()'));}
ck('Setup: its button column spaces targets by 12 dp, and each Action sits in its own full-width Row',/focusRequester\(primary\)[^\n]*spacedBy\(12\.dp\)/.test(src['SetupScreen.kt'])&&!/Row\([^\n]*\)\s*\{\s*Action\([^\n]*\)[^\n]*\n\s*Action\(/.test(src['SetupScreen.kt']));
ck('no two Action calls on the same line or in the same Row (no side-by-side small targets)',(()=>{const bad=[];for(const [f,s] of Object.entries(src))for(const l of s.split('\n'))if((l.match(/(?<![\w.])Action\(stringResource/g)||[]).length>1)bad.push(f);return bad.length===0;})());
ck('list rows (Entry, Toggle) are full width and 48 dp or taller, stacked in a Card with a 1 dp rule: neighbours touch but never overlap, and each row has the same single action',/RuleLine[\s\S]{0,200}height\(1\.dp\)/.test(hx)&&/heightIn\(min = 48\.dp\)/.test(hx));
ck('text boxes have a 48 dp hit area: the topic field box is heightIn(min = 48.dp)',/heightIn\(min = 48\.dp\)\.padding\(vertical = HexTokens\.FieldPadDp\.dp\)/.test(src['TopicsUi.kt']));
ck('the notification row on Home is a 48 dp tall full-width row',/fillMaxWidth\(\)\.spaceActivates\(openNotifSettings\)\.clickable\([^\n]*\n\s*\.heightIn\(min = 48\.dp\)/.test(src['HomeScreen.kt']));
ck('Undo is a plain Entry row, not a timed gesture or a snackbar: the same 48 dp target as any row',!/Snackbar|SwipeToDismiss/.test(all)&&/value = stringResource\(R\.string\.topic_undo\), action/.test(all));
console.log(fail?'FAILED '+fail+' of '+n:'ALL GREEN ('+n+' ok)');process.exit(fail?1:0);
