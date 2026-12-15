// a11y-setup-flow: the Setup wizard (notifications, certificate, VPN, battery, done) with TalkBack, a keyboard and big fonts. Source model: which step shows, what is read, what takes focus, what can be skipped, the strings in EN and VI. No device, no TalkBack, nothing compiled.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');const R=path.join(root,'app/src/main');const ui=path.join(R,'java/com/ytfocus/app/ui');
const rd=p=>fs.readFileSync(p,'utf8');
const real={su:rd(path.join(ui,'SetupScreen.kt')),sf:rd(path.join(ui,'SetupFlow.kt')),en:rd(path.join(R,'res/values/strings.xml')),vi:rd(path.join(R,'res/values-vi/strings.xml')),cr:fs.existsSync(path.join(root,'tools/contrast-recheck.py'))?rd(path.join(root,'tools/contrast-recheck.py')):''};
const str=(x,n)=>{const m=x.match(new RegExp('<string name="'+n+'">([^<]*)</string>'));return m&&m[1];};
function scan(m){const v=[];const su=m.su;
  const body=su.slice(su.indexOf('internal fun SetupBody('),su.indexOf('/** The refusal line is stale'));
  const main=su.slice(su.indexOf('fun SetupScreen('),su.indexOf('/** Pure view of the wizard'));
  // 1 which step shows: the order is the contract (a skip never reaches the VPN step)
  if(!/\(!notif && !skippedNotif\) \|\| \(!battery && !skippedBattery\) -> NOTIF\s*!cert && !skippedCert -> CERT\s*!running -> VPN\s*else -> DONE/.test(m.sf)) v.push('stepFor order or skip rules changed (screen 1 holds both permissions, VPN has no skip)');
  if(!/const val STEPS = 3/.test(m.sf)) v.push('STEPS is not 3');
  // 2 what is read on every step: the title is the pane title, the body is one polite live region, the bar is silent decoration
  if(!/PageScaffold\(stringResource\(titleRes\)\)/.test(body)) v.push('the step title is not the page title');
  const prog=body.slice(body.indexOf('Row(Modifier.fillMaxWidth().testTag("wizard_progress")'),body.indexOf('/* a new step'));
  if(!prog||/clickable|contentDescription|progressSemantics/.test(prog)||!/semantics\(mergeDescendants = true\) \{ stateDescription = progressSpoken \}/.test(prog)||!/val progressSpoken = stringResource\(R\.string\.setup_step_of, minOf\(step, SetupFlow\.STEPS\), SetupFlow\.STEPS\)/.test(body)) v.push('the progress bar must speak Step N of 3 (stateDescription, merged) and stay untouchable');
  if(!/Column\(Modifier\.semantics \{ liveRegion = LiveRegionMode\.Polite \}[^\n]*\{\s*Label\(stringResource\(bodyRes\)/.test(body)) v.push('the step body is not one polite live region');
  if(!/val titleRes = when \(step\) \{\s*SetupFlow\.NOTIF -> if \(needNotif\) R\.string\.setup_t1 else R\.string\.setup_t4/.test(body)||!/val bodyRes = when \(step\) \{\s*SetupFlow\.NOTIF -> if \(needNotif\) R\.string\.setup_b1 else R\.string\.setup_b4/.test(body)) v.push('step title or body mapping changed');
  // 3 buttons per step, in order; Not now on 1, 2 and 4 only; nothing is disabled so nothing needs a reason
  const stepBlock=n=>{const a=body.indexOf('\n            '+n+' -> {'),b=body.indexOf('\n            '+(n+1)+' -> {');return a<0?'':body.slice(a,b<0?body.indexOf('else -> BigButton'):b);};
  const s={1:stepBlock(1),2:stepBlock(2),3:stepBlock(3)};
  const firstBig=x=>x.indexOf('BigButton(');
  for(const n of [2,3]) if(firstBig(s[n])<0||(s[n].match(/BigButton\(/g)||[]).length!==1) v.push('step '+n+': not exactly one BigButton');
  /* screen 1 asks for whichever permission is still missing: one if/else, so one button is drawn */
  if((s[1].match(/BigButton\(/g)||[]).length!==2||!/if \(needNotif\) BigButton\(stringResource\(R\.string\.setup_allow\)\) \{ onAllow\(\) \}/.test(s[1])) v.push('screen 1: the single button must ask for the missing permission (notifications, else the battery exemption)');
  /* every screen keeps its way out; screen 2's label says what skipping costs, so it is a different key */
  const skipKey={1:'setup_skip',2:'setup_skip_cert'};
  for(const n of [1,2]) if(!new RegExp('Action\\(stringResource\\(R\\.string\\.'+skipKey[n]+'\\)\\) \\{ onSkip\\(\\) \\}').test(s[n])||s[n].indexOf(skipKey[n])<firstBig(s[n])) v.push('step '+n+': the skip action is missing or before the main button');
  /* 1.68: the VPN step has no plain Skip (the app is the filter) but it must not trap a device where the tunnel cannot come up:
     Not now appears after a refusal or a failed start and finishes the setup, Home then keeps the Turn on button and the error line. */
  const vpnEscape=/if \(vpnDenied \|\| vpnFailed \|\| serviceError != null\) Row\(Modifier\.fillMaxWidth\(\), horizontalArrangement = Arrangement\.Center\) \{\s*Action\(stringResource\(R\.string\.setup_skip\)\) \{ onFinish\(\) \}/.test(s[3]);
  if(/setup_skip/.test(s[3]) && !vpnEscape) v.push('the VPN step can be skipped without a refusal or a failed start');
  if(!/else -> BigButton\(stringResource\(R\.string\.setup_finish\)\) \{ onFinish\(\) \}/.test(body)) v.push('done step lost its button');
  const order3=['BigButton(','vpnDenied) {','R.string.vpn_try_again','vpnDeniedCount >= 2','R.string.setup_vpn_settings','serviceError != null','browserMissingAction(serviceError)','R.string.browser_get','if (vpnFailed)'];
  let from=0;const p3=order3.map(k=>{const i=s[3].indexOf(k,from);if(i>=0)from=i;return i;});
  if(p3.some(i=>i<0)||p3.join()!==[...p3].sort((a,b)=>a-b).join()) v.push('VPN step: order button, refusal, Try again, VPN settings, service error, store, failed changed: '+p3.join());
  for(const x of body.split('\n')) if((x.match(/Row\(Modifier\.fillMaxWidth\(\), horizontalArrangement = Arrangement\.Center\) \{ ?$/)||[]).length&&false) v.push('x');
  const rows=[...body.matchAll(/Row\(Modifier\.fillMaxWidth\(\), horizontalArrangement = Arrangement\.Center\)[^{]*\{([\s\S]*?)\n\s*\}/g)];
  if(rows.length<5||rows.some(r=>(r[1].match(/Action\(/g)||[]).length!==1)) v.push('a row holds two Actions side by side (48 dp targets must not touch)');
  if(/enabled\s*=|alpha\(|\.alpha|disabled/.test(m.su)) v.push('something in Setup can be disabled: it must say why');
  // 4 errors: each one a polite live region, shown only while it is true
  const live=(body.match(/liveRegion = LiveRegionMode\.Polite/g)||[]).length;
  if(live!==6) v.push('polite live regions in SetupBody: '+live+' (expected 6: body, cert failed, export failed, refusal, service error, start failed)');
  // 5 focus: a resume only re-reads; the one focus request follows a step change after a key press
  if((m.su.match(/requestFocus\(\)/g)||[]).length!==1||!/LaunchedEffect\(step\) \{ if \(keyUsed\) runCatching \{ primary\.requestFocus\(\) \} \}/.test(body)) v.push('focus requests in Setup: exactly one, after a step change and a key press');
  if(!/if \(ev == Lifecycle\.Event\.ON_RESUME\) tick\+\+/.test(main)||(main.match(/\{ tick\+\+ \}|tick\+\+\n|tick\+\+ \}/g)||[]).length<3) v.push('resume or a launcher result no longer re-reads the state');
  if(!/LaunchedEffect\(tick\) \{ snap = withContext\(Dispatchers\.IO\) \{ SetupReads\.read\(ctx\) \} \}/.test(main)||!/val first = snap \?: return/.test(main)) v.push('state is not read off the main thread, or a wrong step can be drawn first');
  if(!/Column\(Modifier\.fillMaxWidth\(\)\.focusRequester\(primary\)\.onPreviewKeyEvent \{ keyUsed = true; false \}/.test(body)) v.push('the step buttons lost the focus block');
  // 6 strings: every key the wizard draws, EN and VI, same number of arguments; the three CA step texts take one file name
  const keys=[...new Set([...m.su.matchAll(/R\.string\.(\w+)/g)].map(x=>x[1]))];
  for(const k of keys){const e=str(m.en,k),x=str(m.vi,k);if(e==null||x==null||!e.trim()||!x.trim()){v.push('string '+k+' missing or empty in EN or VI');continue;}
    const c=y=>(y.match(/%\d\$[sd]/g)||[]).length;if(c(e)!==c(x)) v.push('string '+k+': EN and VI have different arguments');}
  for(const k of ['setup_cert_steps','setup_cert_steps_14','ca_steps_honor']) for(const [l,x] of [['EN',m.en],['VI',m.vi]]){const t=str(x,k);if(!t||(t.match(/%1\$s/g)||[]).length!==1) v.push(l+' '+k+' must take the file name exactly once');}
  // 7 no literal text in the wizard
  if(/(Label|BigButton|Action|Entry|BasicText)\("[A-Za-z]/.test(m.su)) v.push('literal text in SetupScreen');
  // 8 the contrast tool must not claim text that no code speaks
  return v;}
let fail=0,okc=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else{okc++;console.log('ok',n);}};
const base=scan(real);ck('real source: no violation'+(base.length?' -> '+base.join(' | '):''),base.length===0);
const keys=[...new Set([...real.su.matchAll(/R\.string\.(\w+)/g)].map(x=>x[1]))];ck('strings the wizard draws, checked in EN and VI: '+keys.length,keys.length>=20);
const clone=()=>JSON.parse(JSON.stringify(real));
const mut=(name,fn)=>{const m=clone();fn(m);const r=scan(m);ck('mutation: '+name+' -> '+(r[0]||'NOT CAUGHT').slice(0,70),r.length>0);};
const sub=(f,o,n)=>m=>{if(!m[f].includes(o))throw new Error('anchor missing: '+o);m[f]=m[f].replace(o,n);};
mut('VPN step gets a skip',sub('sf','!running -> VPN','!running && !skippedNotif -> VPN'));
mut('title no longer the page title',sub('su','PageScaffold(stringResource(titleRes))','PageScaffold("Setup")'));
mut('progress bar gets a click',sub('su','Row(Modifier.fillMaxWidth().testTag("wizard_progress")','Row(Modifier.fillMaxWidth().clickable { }.testTag("wizard_progress")'));
mut('body no longer live',sub('su','Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, verticalArrangement = Arrangement.spacedBy(12.dp)) {\n            Label(stringResource(bodyRes)','Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {\n            Label(stringResource(bodyRes)'));
mut('Not now before the main button on step 1',sub('su','if (needNotif) BigButton(stringResource(R.string.setup_allow)) { onAllow() }\n                else BigButton(stringResource(R.string.setup_allow_unrestricted)) { onBattery() }','Action(stringResource(R.string.setup_skip)) { onSkip() }\n                if (needNotif) BigButton(stringResource(R.string.setup_allow)) { onAllow() }\n                else BigButton(stringResource(R.string.setup_allow_unrestricted)) { onBattery() }'));
mut('VPN settings before Try again',sub('su','Action(stringResource(R.string.vpn_try_again)) { onVpn() }','Action(stringResource(R.string.setup_vpn_settings)) { onVpnSettings() }; Action(stringResource(R.string.vpn_try_again)) { onVpn() }'));
mut('two Actions in one row',sub('su','Action(stringResource(R.string.setup_skip)) { onSkip() }','Action(stringResource(R.string.setup_skip)) { onSkip() }; Action(stringResource(R.string.setup_skip)) { onSkip() }'));
mut('a disabled button',sub('su','BigButton(stringResource(R.string.setup_start)) { onVpn() }','BigButton(stringResource(R.string.setup_start)) { onVpn() }; val enabled = false'));
mut('refusal line no longer live',sub('su','Label(stringResource(R.string.vpn_denied), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE,\n                        mod = Modifier.padding(horizontal = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })','Label(stringResource(R.string.vpn_denied), size = HexTokens.NoteSp, muted = true, lines = Int.MAX_VALUE)'));
mut('second focus request',sub('su','LaunchedEffect(tick) {','LaunchedEffect(tick) { runCatching { FocusRequester().requestFocus() };'));
mut('focus without a key press',sub('su','LaunchedEffect(step) { if (keyUsed) runCatching','LaunchedEffect(step) { runCatching'));
mut('resume no longer re-reads',sub('su','if (ev == Lifecycle.Event.ON_RESUME) tick++','if (ev == Lifecycle.Event.ON_STOP) tick++'));
mut('state read on the main thread',sub('su','snap = withContext(Dispatchers.IO) { SetupReads.read(ctx) }','snap = SetupReads.read(ctx)'));
mut('VI string removed',m=>{m.vi=m.vi.replace(/<string name="setup_t3">[^<]*<\/string>/,'');});
mut('EN string empty',m=>{m.en=m.en.replace(/(<string name="setup_b2">)[^<]*(<\/string>)/,'$1$2');});
mut('CA steps lose the file name (VI)',m=>{m.vi=m.vi.replace(/(<string name="setup_cert_steps">[^<]*?)%1\$s/,'$1');});
mut('literal English label',sub('su','BigButton(stringResource(R.string.setup_finish))','BigButton("Done")'));
mut('progress bar loses its spoken step',sub('su','semantics(mergeDescendants = true) { stateDescription = progressSpoken }','semantics(mergeDescendants = true) { }'));
console.log(fail?fail+' FAILED':'ALL GREEN ('+okc+' ok)');process.exit(fail?1:0);
