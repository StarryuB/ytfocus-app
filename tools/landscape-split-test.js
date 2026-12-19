// a11y-landscape-and-split: small window height (landscape, split screen) and 600 dp+ width. Every screen is inside one PageScaffold; that frame pads by safeDrawing (status bar, navigation bar, display cutout, keyboard), scrolls, centres a 520 dp column. Source model; no device, no rotation, split screen or tablet run.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','app/src/main');
const ui=path.join(root,'java/com/ytfocus/app/ui');
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
const code=s=>s.split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n');
const src=Object.fromEntries(files.map(f=>[f,code(fs.readFileSync(path.join(ui,f),'utf8'))]));
const main=code(fs.readFileSync(path.join(root,'java/com/ytfocus/app/MainActivity.kt'),'utf8'));
const man=fs.readFileSync(path.join(root,'AndroidManifest.xml'),'utf8');
const page=src['Page.kt'];
let fail=0,n=0;const ck=(m,ok)=>{n++;if(!ok){fail++;console.log('FAIL',m);}else console.log('ok',m);};
ck('frame: safeDrawingPadding (system bars, cutout and keyboard) on the full-size root',/Box\(Modifier\.fillMaxSize\(\)[^\n]*\.safeDrawingPadding\(\)/.test(page));
ck('frame: the keyboard inset comes in once, on the root (WindowInsets.safeDrawing = systemBars + ime + cutout); a second imePadding on the column left the scroll area keyboard-height short in landscape (2026-12-10)',/safeDrawingPadding\(\)/.test(page)&&!/imePadding\(\)/.test(page)&&/\.verticalScroll\(/.test(page));
const topics=src['TopicsUi.kt'];
ck('a focused box asks to be scrolled into view again when the keyboard inset changes, so the whole box stays above the keyboard, not just the caret',/WindowInsets\.ime\.getBottom\(LocalDensity\.current\)/.test(topics)&&/LaunchedEffect\(imePx[^)]*\) \{[\s\S]{0,240}?if \(!focusedNow\) return@LaunchedEffect[\s\S]{0,240}?bring\.bringIntoView\(\)/.test(topics));
ck('one landscape viewport holds the tallest box (6 lines + 2 x FieldPadDp), which is what makes the re-scroll able to show it whole',(()=>{const tok=fs.readFileSync(path.join(ui,'HexTokens.kt'),'utf8');const num=k=>{const m=new RegExp('const val '+k+' = (\\d+)').exec(tok);return m?+m[1]:-1;};const box=6*(num('InputSp')+num('LineExtraSp'))+2*num('FieldPadDp');const view=360-24-150;console.log('  box '+box+' dp (InputSp '+num('InputSp')+', LineExtraSp '+num('LineExtraSp')+', FieldPadDp '+num('FieldPadDp')+'), landscape viewport with the keyboard '+view+' dp: '+(view>=box?'fits':'does NOT fit'));return box>0&&view>=box;})());
ck('frame: column is centred at the top with max 520 dp (a 600 dp+ tablet or a wide landscape gets side margins, not stretched rows)',/widthIn\(max = 520\.dp\)\.fillMaxWidth\(\)/.test(page)&&/contentAlignment = Alignment\.TopCenter/.test(page));
ck('the activity has no resizeableActivity=false, no orientation lock, no fixed window size or min-size layout, no windowSoftInputMode',!/resizeableActivity="false"|screenOrientation|<layout\b|minWidth|minHeight|windowSoftInputMode|maxAspectRatio|minAspectRatio/.test(man));
ck('PageScaffold is the only frame: no other fillMaxSize / fillMaxHeight in ui/',Object.entries(src).every(([f,s])=>f==='Page.kt'||!/fillMaxSize|fillMaxHeight/.test(s))&&(page.match(/fillMaxSize/g)||[]).length===1&&!/fillMaxHeight/.test(page));
ck('no Modifier.weight inside the scrolling column (weight there gets infinite height): the only weights are in Rows (progress bar, RowTitle, the capped-title block in Entry b24ca951)',(()=>{const w=[];for(const [f,s] of Object.entries(src))for(const m of s.matchAll(/weight\(1f/g))w.push(f+':'+s.slice(0,m.index).split('\n').length);return w.length===3&&w.every(x=>/^(SetupScreen|HexAtoms)/.test(x)||(x.startsWith('Page.kt:')&&(src['Page.kt']||'').split('\n').filter(l=>l.includes('weight(1f')).every(l=>l.includes('semantics { heading() }')||l.includes('titleLabel('))));})());
ck('no bottom-pinned or end-aligned layout that a short window can push off screen (no Alignment.Bottom*, Arrangement.Bottom/SpaceBetween/SpaceAround/SpaceEvenly)',!Object.values(src).some(s=>/Alignment\.Bottom|Arrangement\.(Bottom|SpaceBetween|SpaceAround|SpaceEvenly|End)/.test(s)));
ck('no Dialog / Popup / Snackbar / bottom sheet / Scaffold bottomBar outside the frame (nothing is laid over the scroll area)',!Object.values(src).some(s=>/Dialog\(|Popup\(|Snackbar|ModalBottomSheet|bottomBar|(?<![A-Za-z])Scaffold\(/.test(s)));
ck('no fixed width above 520 dp and no fixed screen-size dp: widthIn(max=) only 4, 8, 12, 48, 140 and 520',[...Object.values(src).join('\n').matchAll(/\.width\(\s*(\d+)\.dp|widthIn\((?:max|min) = (\d+)\.dp/g)].every(m=>[4,8,12,48,140,520].includes(+(m[1]||m[2]))));
ck('Activity: setContent only, no setDecorFitsSystemWindows(true) or window flags that opt out of edge-to-edge',!/setDecorFitsSystemWindows|FLAG_LAYOUT_NO_LIMITS|FLAG_FULLSCREEN|systemUiVisibility/.test(main)&&/setContent/.test(main));
// model: viewport after bars in 3 small windows, header 48 + 1 button 52 + 12 gap + 8 top + 16 bottom
const need=8+48+12+52+16;
for(const [name,h,bars] of [['landscape phone',360,24],['landscape phone + gesture bar',360,48],['split screen, half of a 640 dp-high window',320,24]]){const v=h-bars;console.log('  '+name+': '+v+' dp left, header + 1 button need '+need+' dp: '+(v>=need?'fits without scrolling':'scrolls (reachable)'));}
console.log(fail?'FAILED '+fail+' of '+n:'ALL GREEN ('+n+' ok)');process.exit(fail?1:0);
