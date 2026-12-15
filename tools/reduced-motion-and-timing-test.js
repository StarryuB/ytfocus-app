// a11y-reduced-motion-and-timing: second, wider pin next to reduce-motion-timeouts-test.js. The UI draws nothing that moves, so "Remove animations" (animator scale 0) has nothing to remove; no visible text changes faster than every 2 s (flash limit is 3 per second); the only timed removals are the two Undo windows; counters and clocks are not live regions. Source model: no device, no animator scale set, no TalkBack run.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');const app=path.join(root,'app/src/main');
const walk=d=>fs.existsSync(d)?fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]):[];
const strip=s=>s.split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n').replace(/\/\*[\s\S]*?\*\//g,'');
const read=f=>fs.readFileSync(f,'utf8');
const uiDir=path.join(app,'java/com/ytfocus/app/ui');
const uiFiles=walk(uiDir).filter(f=>f.endsWith('.kt'));
const allKt=walk(path.join(app,'java')).filter(f=>f.endsWith('.kt'));
const res=walk(path.join(app,'res'));
// scan(model) -> list of violations; model = {ui:{name:src}, kt:{name:src}, resPaths:[...], attn:src, home:src}
function scan(m){const v=[];
  const ui=Object.fromEntries(Object.entries(m.ui).map(([k,s])=>[k,strip(s)]));
  const raw=Object.values(m.ui).join('\n'),uiAll=Object.values(ui).join('\n');
  const kt=Object.values(m.kt).join('\n');
  // 1 Material components carry their own ripple, indicator and transition animations: only the theme is imported
  for(const [k,s] of Object.entries(m.ui)) for(const mm of s.matchAll(/^import androidx\.compose\.material3?\.(\w+)/gm))
    if(!['MaterialTheme','Typography','darkColorScheme','lightColorScheme'].includes(mm[1])) v.push('material component imported: '+mm[1]+' in '+k);
  // 2 no timed or moving widget
  const w=uiAll.match(/\b(Snackbar\w*|Toast\.make\w*|AlertDialog|Dialog\(|Popup\(|DropdownMenu|Tooltip\w*|\w*ProgressIndicator|Placeholder|Shimmer\w*|rememberInfiniteTransition|infiniteRepeatable|animate\w*As(State)?|Crossfade|Animated\w+|animateContentSize|animateItem\w*|animateScrollTo|animateTo|tween|spring|keyframes|Animatable|updateTransition|rememberTransition)\b/);
  if(w) v.push('moving or timed widget in ui: '+w[0]);
  // 3 delays: every delay is a debounce (300), a poll (2000, 5000, 30000) or an Undo window
  const delays=[...uiAll.matchAll(/\bdelay\(([^;]*?)\)(?=\s*[;\n}]|\s*val |\s*if |\s*undo|\s*Settings)/g)].map(x=>x[1].trim());
  const okd=x=>/^HomeReads\.LIGHT_POLL_MS$/.test(x)||/^(300|2000|5_000|30_000|300L|2000L|5_000L|30_000L)$/.test(x)||/^maxOf\(0L, undoWindow/.test(x)||/^TopicUndo\.windowMs\(ctx, TopicUndo\.WINDOW_MS\)$/.test(x)||/^\(undoEnd - android\.os\.SystemClock\.elapsedRealtime\(\)\)\.coerceAtLeast\(0L\)$/.test(x);
  for(const d of delays) if(!okd(d)) v.push('delay not on the list (debounce, poll, Undo window): delay('+d+')');
  const n=(uiAll.match(/\bdelay\(/g)||[]).length; if(n!==delays.length) v.push('delay( call the scan could not read: '+n+' calls, '+delays.length+' read');
  // 4 exactly two UI removals on a timer, both Undo, both on windowMs
  const undoDelays=delays.filter(d=>/undoWindow|windowMs|undoEnd/.test(d)).length; if(undoDelays!==2) v.push('Undo timers: expected 2, found '+undoDelays);
  // 5 spoken announcements by code: only the one after Retry
  const ann=(uiAll.match(/announceForAccessibility\(/g)||[]).length; if(ann>2) v.push('announceForAccessibility calls: '+ann+' (expected at most 2: the Retry announce on Home and on Status)');
  // 6 counters and clocks are never live regions, and tier 3 never reaches Home
  if(!/internal fun attnIsCounter\(a: Attn\): Boolean = a == Attn\.ECH \|\| a == Attn\.PAGES_FILTERED \|\| a == Attn\.PAGE_SKIPPED \|\| a == Attn\.DOH_BLOCKED \|\| a == Attn\.JSON_SKIPPED/.test(m.attn)) v.push('attnIsCounter no longer lists all 5 counter rows');
  if(!/AttentionLive\(quiet = attnIsCounter\(a\)\)/.test(m.home)) v.push('Status page rows are not quiet for counters');
  if(!/\.filter \{ it in active && attnTier\(it, certExpired\) < 3 \}/.test(m.attn)) v.push('pickAttention no longer drops tier 3 (counters would reach Home)');
  for(const a of ['ECH','PAGES_FILTERED','PAGE_SKIPPED','DOH_BLOCKED','JSON_SKIPPED']) if(!new RegExp('\\b'+a+'\\(3\\)').test(m.attn)) v.push(a+' is not tier 3');
  if(!/kotlinx\.coroutines\.delay\(30_000\)/.test(m.home)) v.push('"N min ago" clock no longer ticks every 30 s');
  // 7 no animation resources, no animated drawables
  for(const p of m.resPaths){ if(/\/res\/(anim|animator|transition|interpolator)[^/]*\//.test(p)) v.push('animation resource: '+p); if(/\.xml$/.test(p)&&m.resText&&/<animated-vector|<animation-list|<objectAnimator|<transition/.test(m.resText[p]||'')) v.push('animated drawable in '+p); }
  // 8 notifications: nothing that ticks, times out, blinks or buzzes by itself
  const nt=kt.match(/\.setTimeoutAfter\(|\.setUsesChronometer\(true|\.setProgress\(|\.setLights\(|\.setVibrate\(|enableLights\(true|enableVibration\(true|setSound\(|\.setCategory\(Notification\.CATEGORY_(PROGRESS|ALARM)/);
  if(nt) v.push('self-updating or self-expiring notification: '+nt[0]);
  // 9 activity and window transitions
  if(/overridePendingTransition|overrideActivityTransition|windowAnimationStyle|windowEnterAnimation|windowExitAnimation|ActivityOptions\.make/.test(kt+(m.xml||''))) v.push('activity or window transition set in code or XML');
  return v;}
const real={ui:Object.fromEntries(uiFiles.map(f=>[path.basename(f),read(f)])),kt:Object.fromEntries(allKt.map(f=>[f,read(f)])),resPaths:res,resText:Object.fromEntries(res.filter(f=>/\.xml$/.test(f)).map(f=>[f,read(f)])),
  xml:res.filter(f=>/\.xml$/.test(f)).concat([path.join(app,'AndroidManifest.xml')]).map(read).join('\n'),attn:read(path.join(uiDir,'HomeAttention.kt')),home:read(path.join(uiDir,'HomeScreen.kt'))};
let fail=0,okc=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else{okc++;console.log('ok',n);}};
const base=scan(real);ck('real source: no violation'+(base.length?' -> '+base.join(' | '):''),base.length===0);
const delaysReal=[...Object.values(real.ui).map(strip).join('\n').matchAll(/\bdelay\(/g)].length;ck('delay( calls in ui read by the scan: '+delaysReal+' (12 expected: 2 debounce, 1 whitelist save debounce (300 ms), 4 filter polls at 2 s and 5 s on Home and Status, 2 light polls LIGHT_POLL_MS, 30 s clock, 2 Undo)',delaysReal===12);
// mutation proof: each edit of a copy must raise a violation
const clone=()=>JSON.parse(JSON.stringify(real));
const mut=(name,fn)=>{const m=clone();fn(m);const r=scan(m);ck('mutation: '+name+' -> '+(r[0]||'NOT CAUGHT').slice(0,80),r.length>0);};
const addUi=(m,s)=>{m.ui['Home'+'Screen.kt']+='\n'+s;};
mut('import material3 Button',m=>addUi(m,'\nimport androidx.compose.material3.Button\n'));
mut('CircularProgressIndicator',m=>addUi(m,'CircularProgressIndicator()'));
mut('animateColorAsState',m=>addUi(m,'val c by animateColorAsState(x)'));
mut('infiniteRepeatable pulse',m=>addUi(m,'infiniteRepeatable(tween(500))'));
mut('Snackbar',m=>addUi(m,'SnackbarHost(s)'));
mut('Toast',m=>addUi(m,'Toast.makeText(c, "x", 0)'));
mut('delay(100) flicker',m=>addUi(m,'LaunchedEffect(Unit) { delay(100) }'));
mut('third Undo timer',m=>addUi(m,'LaunchedEffect(z) { delay(TopicUndo.windowMs(ctx, TopicUndo.WINDOW_MS)) }'));
mut('second announceForAccessibility',m=>addUi(m,'view.announceForAccessibility(x)'));
mut('counter no longer quiet on Status',m=>{m.home=m.home.replace('AttentionLive(quiet = attnIsCounter(a))','AttentionLive(quiet = false)');});
mut('PAGES_FILTERED dropped from attnIsCounter',m=>{m.attn=m.attn.replace('a == Attn.PAGES_FILTERED || ','');});
mut('PAGES_FILTERED moved to tier 2',m=>{m.attn=m.attn.replace('PAGES_FILTERED(3)','PAGES_FILTERED(2)');});
mut('clock ticks every 1 s',m=>{m.home=m.home.replace('delay(30_000)','delay(1_000)');});
mut('chronometer notification',m=>{m.kt['x.kt']='n.setUsesChronometer(true)';});
mut('setTimeoutAfter',m=>{m.kt['x.kt']='n.setTimeoutAfter(5000)';});
mut('anim resource dir',m=>{m.resPaths.push('/x/res/anim/fade.xml');});
mut('animated-vector drawable',m=>{m.resPaths.push('/x/res/drawable/a.xml');m.resText['/x/res/drawable/a.xml']='<animated-vector/>';});
mut('overridePendingTransition',m=>{m.kt['x.kt']='overridePendingTransition(1,2)';});
console.log(fail?fail+' FAILED':'ALL GREEN ('+okc+' ok)');process.exit(fail?1:0);
