// Home and Status page: what happens when the state changes while the screen is open (VPN stops, a switch is pulled, rotation, filter list fails).
// Each row is a pin on the source shape plus a small model that follows the shape found in the source (old shape = RED, fixed shape = GREEN).
// Source model only, no device, Kotlin not run.
// Usage: node tools/home-tail-audit.js [--write docs/HOME_TAIL_AUDIT.md]
const fs=require('fs'),p=require('path');const A=p.join(__dirname,'..','app/src/main/java/com/ytfocus/app/');
const flat=f=>fs.readFileSync(A+f,'utf8').replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n').replace(/\s+/g,'');
const hs=flat('ui/HomeScreen.kt'),hr=flat('ui/HomeReads.kt'),ha=flat('ui/HomeAttention.kt');
const home=hs.slice(hs.indexOf('funHomeScreen('),hs.indexOf('funBlocksPage('));
const stat=hs.slice(hs.indexOf('funStatusPage('),hs.indexOf('privatefunAttentionRow'));
let bad=0;const L=[];const row=(n,ok)=>{L.push((ok?'GREEN ':'RED   ')+n);if(!ok)bad++;};const ok=(n,v)=>{L.push((v?'ok    ':'FAIL  ')+n);if(!v)bad++;};const info=n=>L.push('info  '+n);
const S={
 /* the block also sets Settings.setWantOn(ctx, true) after clearing the two flags (a start by another route is the
    user's intent, 2026-12-14), so an exact literal no longer matches: the behaviour H1 checks is the two resets */
 homeClearsDenied:/LaunchedEffect\(isRunning\)\{if\(isRunning\)\{denied=false;noDialog=false/.test(home),
 homePoll:home.includes('LaunchedEffect(isRunning){lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED){while(true){vall=kotlinx.coroutines.withContext(Dispatchers.IO){HomeReads.light(ctx,isRunning)}alwaysOn=l.alwaysOn;armed=l.armed;down=l.down;notifOn=l.notifOn;browserCount=l.browsersdelay(HomeReads.LIGHT_POLL_MS)}}}'),
 statusPoll:stat.includes('LaunchedEffect(running){owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){while(true){vall=kotlinx.coroutines.withContext(Dispatchers.IO){HomeReads.light(ctx,running)}lockdown=l.alwaysOn.lockdown;armed=l.armed;down=l.down;notifOn=l.notifOndelay(HomeReads.LIGHT_POLL_MS)}}}'),
 lightReads:hr.includes('funlight(ctx:Context,running:Boolean):Light=lightRead(ctx,running).also{l->')&&hr.includes('AlwaysOn.status(ctx,ctx.packageName,running)')&&hr.includes('armed=com.ytfocus.app.vpn.Watchdog.isArmed(ctx)')&&hr.includes('down=com.ytfocus.app.vpn.Watchdog.consecutiveDown(ctx)')&&hr.includes('NotifNote.enabled(ctx)')&&hr.includes('last=last.copy(alwaysOn=l.alwaysOn,armed=l.armed,down=l.down,notifOn=l.notifOn,browsers=l.browsers)'),
 homeCertSaved:home.includes('varcertInstalledbyrememberSaveable{mutableStateOf<Boolean?>(caInstalledOverride)}')&&home.includes('varcaDaysbyrememberSaveable{mutableStateOf(caDaysOverride?:Int.MAX_VALUE)}'),
 statusCertSaved:stat.includes('varcertInstalledbyrememberSaveable{mutableStateOf<Boolean?>(null)}')&&stat.includes('varcaDaysbyrememberSaveable{mutableStateOf(Int.MAX_VALUE)}'),
 retrySaved:home.includes('varretryTappedbyrememberSaveable{mutableStateOf(false)}'),
};
// ---- ported rules
const lockdownShow=(lock,run,armed,down)=>lock&&!run&&(!armed||down>=3);
const bgPick=(restricted,ds,run,armed)=>restricted&&(run||armed)?'BATTERY':(run&&ds===3?'DATA_SAVER':'NONE');
const startErrorLine=(run,denied,err,noDialog)=>run?null:noDialog?'vpn_failed':denied?'vpn_denied':err;
const caNote=(inst,days,paused)=>inst===false?'MISSING':inst===null?'NONE':paused?'PAUSED':days<=30?'EXPIRING':'NONE';
const isFresh=(at,now,run,recorded)=>recorded&&(run||now-at<24*3600e3);
// H1 a refusal from an earlier attempt comes back after a later Stop
{const run=fixed=>{let denied=true;/* user refused; the filter then starts by another route (system Always-on, boot) */ let running=true;if(fixed)denied=false;running=false;return startErrorLine(running,denied,null,false)};
 row('H1  an old refusal must not come back as "VPN permission denied" after the filter ran and was stopped (got: '+run(S.homeClearsDenied)+')',S.homeClearsDenied&&run(true)===null);}
// H2 values read once at resume go stale while the screen stays open
{const stale=!(S.homePoll&&S.lightReads);
 row('H2a filter stopped by the user with "Block connections without VPN" on: the Always-on note must show (armed was read while running, the watchdog is disarmed on Stop)',lockdownShow(true,false,stale?true:false,0)&&!stale);
 row('H2b filter stopped and the watchdog failing to restart it: after 3 failures in a row the Always-on note must show (down counted while the screen is open)',lockdownShow(true,false,true,stale?0:3)&&!stale);
 row('H2c battery limit note must go when the filter is stopped and the watchdog is disarmed (got: '+bgPick(true,1,false,stale?true:false)+')',bgPick(true,1,false,stale?true:false)==='NONE'&&!stale);
 {const at=Date.now()-30*3600e3;const atStart=isFresh(at,Date.now(),false,true);/* resume while stopped: record 30 h old, flag dropped; the service then starts and records fresh */ const shown=stale?atStart:true;
  row('H2d Always-on row after a start (service just recorded the flag): reads On, not the Off from before the start',!stale&&shown&&!atStart);}
 row('H2e notifications switched off from the shade while the filter runs: the Notifications row must show without leaving the screen',!stale);
 row('H2f Status page re-reads the same four values (lockdown, armed, down, notifications) while it stays open',S.statusPoll&&S.lightReads);
}
// H3 rotation recreates the screen: certificate state restarts at "not checked"
{const before={inst:false,days:200};const after=(saved)=>saved?before:{inst:null,days:2147483647};
 const rows=s=>caNote(s.inst,s.days,false)==='MISSING'?['CERT_MISSING']:[];const a=after(S.homeCertSaved);
 row('H3a rotation with the certificate missing: the certificate row stays on screen (no drop to "Checking" and no second announcement) (rows after rotation: '+JSON.stringify(rows(a))+')',S.homeCertSaved&&rows(a).length===1);
 const b=after(S.statusCertSaved);row('H3b same on the Status page (rows after rotation: '+JSON.stringify(rows(b))+')',S.statusCertSaved&&rows(b).length===1);
 row('H3c rotation after "Try again" on a start error: the Retry tap flag survives, so focus goes to the main button once the error clears',S.retrySaved);}
// ---- checked, no change
ok('the certificate scan result is guarded by the resume generation (a slower older scan cannot overwrite a newer one) and runs in the screen scope, so a rotation cancels it',home.includes('if(!HomeReads.isCurrent(g))return@launch')&&home.includes('valscope=rememberCoroutineScope()'));
ok('the consent result survives a rotation (launcher registered with rememberLauncherForActivityResult; denied and noDialog are rememberSaveable)',home.includes('rememberLauncherForActivityResult(StartActivityForResult())')&&home.includes('vardeniedbyrememberSaveable{mutableStateOf(false)}')&&home.includes('varnoDialogbyrememberSaveable{mutableStateOf(false)}'));
ok('a VPN consent that was revoked (another VPN app took over) ends as isRunning=false: Home reads the flow, so the status line and the button follow; the next Start asks for consent again (prepare != null)',home.includes('YtVpnService.isRunning.collectAsState')&&home.includes('VpnService.prepare(ctx)'));
// reachability of the filter-list failure from Home: tools/home-filters-failed-reach.js (FILTERS_FAILED is tier 2, Home passes it to attentionSet)
ok('the filter-list failure is a tier 2 Home row (see home-filters-failed-reach.js)',/FILTERS_FAILED\(2\)/.test(ha)&&/attentionSet\(caState,lockdownOff,notices,bg,isRunning&&proxyHits>0,isRunning&&echHits>0,filtersBad\)/.test(home));
console.log(L.join('\n'));console.log(bad?bad+' RED/FAIL':'ALL GREEN');
const wi=process.argv.indexOf('--write');
if(wi>0){const md=['# Home and Status: state that changes while the screen is open','','Generated by `node tools/home-tail-audit.js --write docs/HOME_TAIL_AUDIT.md`. Each row pins the source shape and runs a small model of it. Source model only: no device, Kotlin not run.','','| row | result |','|---|---|',...L.filter(x=>!x.startsWith('info')).map(x=>'| '+x.slice(6).replace(/\|/g,'/')+' | '+x.slice(0,5).trim()+' |'),'','What the fix does:','','- Home and Status re-read Always-on, the watchdog state (armed, failed restarts) and the notification switch on every filter change and then at a 5 second interval, on the IO dispatcher. Before, they were read once per resume.','- Home clears an older refusal (denied, no consent screen) as soon as the filter runs.','- The certificate state and the days left, and the Retry flag, are saved across a rotation.','','Not measured: how long the system takes between the Stop tap and the watchdog disarm (the read right after the filter change can still see the old value; the following read, 5 seconds later, is correct).',''];fs.writeFileSync(p.join(__dirname,'..',process.argv[wi+1]),md.join('\n'));}
process.exit(bad?1:0);
