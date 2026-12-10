// a11y-reduce-motion-and-timeouts: the UI has no animation (nothing to scale to 0); the two 5 s Undo windows follow the system "Time to take action" (AccessibilityManager.getRecommendedTimeoutMillis) so TalkBack and Switch Access users get longer. Source model; no device, no setting changed.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const app=path.join(root,'app/src/main');
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):/\.(kt|xml)$/.test(e.name)?[path.join(d,e.name)]:[]);
const strip=s=>s.split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n');
const kt=walk(path.join(app,'java/com/ytfocus/app/ui')).filter(f=>f.endsWith('.kt'));
const ui=strip(kt.map(f=>fs.readFileSync(f,'utf8')).join('\n'));
const rd=f=>fs.readFileSync(path.join(app,'java/com/ytfocus/app/ui',f),'utf8');
const tu=rd('TopicsUi.kt'),se=rd('SettingsScreen.kt');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
// motion
ck('no Compose animation API in ui (animate*AsState, Crossfade, Animated*, animateContentSize, tween, spring, transitions, Animatable)',!/animate\w*As(State)?\(|Crossfade|AnimatedVisibility|AnimatedContent|animateContentSize|\btween\(|\bspring\(|rememberInfiniteTransition|updateTransition|Animatable\(|animateScroll|animateTo\(/.test(ui));
ck('no window/activity transition or animator in manifest, themes, Kotlin',!/overridePendingTransition|windowAnimationStyle|android:windowEnterAnimation|ObjectAnimator|ValueAnimator|ViewPropertyAnimator|\.animate\(\)/.test(walk(app).map(f=>fs.readFileSync(f,'utf8')).join('\n').replace(/import [^\n]*/g,'')));
ck('the only press/focus feedback is FocusRingIndication, drawn without an animation',/class FocusRingIndication/.test(ui)&&!/animate/i.test(fs.readFileSync(path.join(app,'java/com/ytfocus/app/ui/FocusRing.kt'),'utf8').split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n')));
ck('no Snackbar/Toast in ui: the Undo is an inline row, not a timed popup',!/Snackbar|Toast\.make/.test(ui));
// timeout model: system recommended timeout can only lengthen the window
const win=(base,rec)=>Math.max(base,rec);
ck('model: no setting (recommended = base) keeps 5000 ms',win(5000,5000)===5000);
ck('model: system "Time to take action" 10 s / 60 s lengthens it',win(5000,10000)===10000&&win(5000,60000)===60000);
ck('model: a shorter recommendation never shortens it',win(5000,1000)===5000);
// source
const wnd=tu.split('internal object TopicUndo')[1].split('\n}')[0];
ck('TopicUndo keeps WINDOW_MS = 5_000L as the base',/const val WINDOW_MS = 5_000L/.test(wnd));
ck('TopicUndo.windowMs(ctx, base) asks AccessibilityManager and only lengthens (minSdk 30)',/fun windowMs\(ctx: android\.content\.Context, base: Long\): Long/.test(wnd)&&/getRecommendedTimeoutMillis\(base\.toInt\(\), android\.view\.accessibility\.AccessibilityManager\.FLAG_CONTENT_TEXT or android\.view\.accessibility\.AccessibilityManager\.FLAG_CONTENT_CONTROLS\)/.test(wnd)&&/maxOf\(base, /.test(wnd)&&/getOrDefault\(base\)/.test(wnd));
ck('peek takes the window (default WINDOW_MS) so a rotation after 5 s keeps a lengthened Undo',/fun peek\(now: Long, window: Long = WINDOW_MS\): DeletedTopic\? = last\?\.takeIf \{ now - it\.at < window \}/.test(wnd));
ck('Topics list: window computed once and used for peek and for the delay',/val undoWindow = remember \{ TopicUndo\.windowMs\(ctx, TopicUndo\.WINDOW_MS\) \}/.test(tu)&&/TopicUndo\.peek\(System\.currentTimeMillis\(\), undoWindow\)/.test(tu)&&/delay\(maxOf\(0L, undoWindow - \(System\.currentTimeMillis\(\) - u\.at\)\)\)/.test(tu));
ck('Settings reset Undo delay uses windowMs, still tied to TopicUndo.WINDOW_MS',/undoEnd = android\.os\.SystemClock\.elapsedRealtime\(\) \+ TopicUndo\.windowMs\(ctx, TopicUndo\.WINDOW_MS\)/.test(se)&&/kotlinx\.coroutines\.delay\(\(undoEnd - android\.os\.SystemClock\.elapsedRealtime\(\)\)\.coerceAtLeast\(0L\)\)/.test(se));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
