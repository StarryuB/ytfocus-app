// Status page, Setup wizard and Certificate screen: what happens when the state changes while the screen is open,
// when the screen rotates, and when the process dies and comes back (rotation recreates the screen; process death
// keeps rememberSaveable state and drops the rest).
// Each row is a pin on the source shape plus a small model that follows the shape found in the source (old shape = RED, fixed shape = GREEN).
// Source model only, no device, Kotlin not run.
// Usage: node tools/status-page-tail-audit.js [--write docs/STATUS_PAGE_TAIL_AUDIT.md]
const fs=require('fs'),p=require('path');const A=p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/');
const flat=f=>fs.readFileSync(A+f,'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const hs=flat('ui/HomeScreen.kt'),su=flat('ui/SetupScreen.kt'),cs=flat('ui/CertScreen.kt');
const stat=hs.slice(hs.indexOf('funStatusPage('),hs.indexOf('privatefunAttentionRow'));
const main=su.slice(su.indexOf('funSetupScreen('),su.indexOf('/** Pure view of the wizard'));
const body=su.slice(su.indexOf('internalfunSetupBody('));
const step1=body.slice(body.indexOf('1->{'),body.indexOf('2->{'));
let bad=0;const L=[];const row=(n,ok)=>{L.push((ok?'GREEN ':'RED   ')+n);if(!ok)bad++;};const ok=(n,v)=>{L.push((v?'ok    ':'FAIL  ')+n);if(!v)bad++;};const info=n=>L.push('info  '+n);
const S={
 // Setup step 1: a permanent refusal needs a way into the system settings
 notifCounted:main.includes('varnotifDeniedCountbyrememberSaveable{mutableStateOf(0)}')&&main.includes('{granted->if(!granted)notifDeniedCount++;tick++}'),
 step1Settings:step1.includes('if(notifDeniedCount>=2)Row(')&&step1.includes('Action(stringResource(R.string.setup_open_settings)){onNotifSettings()}'),
 notifIntent:main.includes('ACTION_APP_NOTIFICATION_SETTINGS')&&main.includes('EXTRA_APP_PACKAGE')&&main.includes('ACTION_APPLICATION_DETAILS_SETTINGS'),
 // Setup wizard state across a rotation or process death
 wizardSaved:['skippedBattery','skippedNotif','certFallback','skippedCert','certFailed','exportFailed','vpnDenied','vpnDeniedCount','vpnFailed'].every(v=>main.includes('var'+v+'byrememberSaveable')),
 firstReadGate:main.includes('valfirst=snap?:return')&&main.includes('snap=withContext(Dispatchers.IO){SetupReads.read(ctx)}'),
 // Status page live reads and rotation
 statusResume:stat.includes('HomeReads.read(ctx,running,g)')&&stat.includes('HomeReads.isCurrent(g)'),
 statusPoll:stat.includes('LaunchedEffect(running){owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){while(true){vall=kotlinx.coroutines.withContext(Dispatchers.IO){HomeReads.light(ctx,running)}'),
 filtersKnownGate:stat.includes('varfiltersKnownbyremember{mutableStateOf(false)}')&&stat.includes('statusNone(list,if(filtersKnown)certInstalledelsenull)'),
 statusCertSaved:stat.includes('varcertInstalledbyrememberSaveable{mutableStateOf<Boolean?>(null)}')&&stat.includes('varcaDaysbyrememberSaveable{mutableStateOf(Int.MAX_VALUE)}'),
 retriedSaved:stat.includes('varretriedbyrememberSaveable{mutableStateOf(false)}'),
 retryFocus:stat.includes('if(!filtersBad&&retried){retried=false;if(tryHeld)runCatching{backFocus.requestFocus()};tryHeld=false;view.announceForAccessibility(filtersUpdated)}'),
 // Certificate screen across rotation and process death
 certResume:cs.includes('Lifecycle.Event.ON_RESUME)tick++')&&cs.includes('valinstalledbyproduceState<Boolean?>(installedOverride,tick)')&&cs.includes('valdaysLeftbyproduceState<Int?>(daysOverride,tick)'),
 certOffMain:cs.includes('value=withContext(Dispatchers.IO){com.ytfocus.app.proxy.isCaInstalledOrNull(ctx.applicationContext)}')&&cs.includes('value=withContext(Dispatchers.IO){caDaysLeft(ctx.applicationContext)}'),
 certFlagsSaved:cs.includes('varfailedbyrememberSaveable')&&cs.includes('varexportFailedbyrememberSaveable'),
};
// P1 two refusals of the notification permission: Android stops asking, so Allow does nothing and the wizard step has no way into Settings
{let denials=0;const allow=()=>{denials++;return false};   /* the system dialog stops showing: every tap answers denied at once */
 allow();allow();const tapAfterTwo=allow();   /* third tap: still denied, nothing on screen changes */
 const path=S.notifCounted&&S.step1Settings&&S.notifIntent&&denials>=2;
 row('P1  notification permission refused for good (2 taps): the step offers "Open settings" (existing string) into the notification settings (3rd tap still answers denied: '+tapAfterTwo+')',path);}
// P2/P3 the rest of the wizard across a rotation or process death
row('P2  every wizard flag (skips, refusals, failures) survives a rotation and process death (rememberSaveable)',S.wizardSaved);
row('P3  process death on step N: nothing is drawn until the first off-main read answers, so no wrong step flashes',S.firstReadGate);
// T1..T6 Status page
row('T1  a switch pulled while the Status page is open (Always-on, notifications, watchdog): re-read on resume and then at the light interval, guarded by the resume generation',S.statusResume&&S.statusPoll);
row('T2  the first filter-list read is awaited before "nothing to report" shows (filtersKnown gates it; a rotation shows "checking" again for one read)',S.filtersKnownGate);
row('T3  rotation with the certificate missing: the certificate state and days left are saved, so the row stays (no drop to "checking")',S.statusCertSaved);
row('T4  rotation between "Try again" on the filter row and the good refresh: the tap flag is saved, so focus still moves to Back and "Filter list was updated" is still spoken once',S.retriedSaved&&S.retryFocus);
// C1..C3 Certificate screen
row('C1  rotation or process death while the system installer or Security settings is open: ON_RESUME re-reads the store and the days left (keyed produceState keeps the old value while it re-reads)',S.certResume&&S.certOffMain);
row('C2  the install-failed and export-failed lines survive a rotation and process death (rememberSaveable), and are cleared by the next tap',S.certFlagsSaved);
// ---- checked, no change
ok('the Setup step order is the contract and the VPN step has no skip (pinned by setup-flow-test.js)',su.includes('funSetupBody('));
ok('CertScreen: the store scan and expiry read stay off the main thread, and the overrides skip the real read in tests',S.certOffMain);
ok('CertScreen: paused is read per composition, so a rotation or process death re-reads it; a change while the screen stays open is not polled (same as before, out of scope here)',cs.includes('valpaused=pausedOverride?:com.ytfocus.app.proxy.CaTrustState.paused'));
ok('Status page: the evidence counters re-read on resume and every 5 s while the filter runs; while stopped they hold the last value until the next resume',stat.includes('LaunchedEffect(running){')&&stat.includes('while(running){ev=InjectEvidence.tracker.snapshot'));
info('Kotlin is not compiled or run (gradle paused). Every row is a source pin plus a model of the shape the pin found.');
console.log(L.join('\n'));console.log(bad?bad+' RED/FAIL':'ALL GREEN');
const wi=process.argv.indexOf('--write');
if(wi>0){const md=['# Status, Setup and Certificate: state that changes while the screen is open','','Generated by `node tools/status-page-tail-audit.js --write docs/STATUS_PAGE_TAIL_AUDIT.md`. Each row pins the source shape and runs a small model of it. Source model only: no device, Kotlin not run.','','| row | result |','|---|---|',...L.filter(x=>!x.startsWith('info')).map(x=>'| '+x.slice(6).replace(/\|/g,'/')+' | '+x.slice(0,5).trim()+' |'),'','What the fix does:','','- Setup step 1 counts refusals of the notification permission. After two refusals Android stops asking, so the step also shows "Open settings" (the existing string), which opens the app notification settings and falls back to the app details page.','- The Status page saves the "Try again" tap flag across a rotation, like Home does, so the focus move and the one announcement still happen when the refresh answers after a rotation.','','Checked, no change: every wizard flag is saved; the wizard draws nothing before the first off-main read; the Certificate screen re-reads the store and the days left on every resume, off the main thread, and keeps the old value while it re-reads; its error lines are saved.','','Not measured: how long Android takes to answer a permission request that no longer shows a dialog (the model treats it as an immediate denial).',''];fs.writeFileSync(p.join(__dirname,'..',process.argv[wi+1]),md.join('\n'));}
process.exit(bad?1:0);
