// Setup wizard exits: for every state of the wizard, which buttons the user has and whether each step can be left.
// Computed from SetupFlow.stepFor (mirrored and pinned against the source) and the SetupBody step blocks; not run on a phone.
// Run: node tools/setup-exits-table-test.js [repo-root]
const fs=require('fs'),path=require('path');const root=process.argv[2]||path.join(__dirname,'..');
const ui=path.join(root,'app/src/main/java/com/ytfocus/app/ui/');
const flow=fs.readFileSync(ui+'SetupFlow.kt','utf8'),scr=fs.readFileSync(ui+'SetupScreen.kt','utf8');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
// mirror of stepFor, pinned line by line
const rules=['(!notif && !skippedNotif) || (!battery && !skippedBattery) -> NOTIF','!cert && !skippedCert -> CERT','!running -> VPN','else -> DONE'];
ok(rules.every(r=>flow.includes(r)),'stepFor mirror matches the source (3 rules)');
const stepFor=(n,c,r,b,sb,sn,sc)=>((!n&&!sn)||(!b&&!sb))?1:(!c&&!sc)?2:!r?3:5;
// step blocks of SetupBody
const body=scr.split('when (step) {').pop();   /* the last one is SetupBody's step blocks: the title and body maps above it are also when(step) */
const blk=n=>{const a=body.indexOf('\n            '+n+' -> {');const b=body.indexOf('\n            '+(n+1)+' -> {');return body.slice(a,b>0?b:body.indexOf('else -> BigButton'))};
const b={1:blk(1),2:blk(2),3:blk(3)};
/* screen 2's escape is setup_skip_cert (its label says YouTube will not be filtered): still an onSkip action on the screen */
const hasSkip=n=>new RegExp('Action\\(stringResource\\(R\\.string\\.'+(n===2?'setup_skip_cert':'setup_skip')+'\\)\\) \\{ onSkip\\(\\) \\}').test(b[n]);
const vpnEscape=/if \(vpnDenied \|\| vpnFailed \|\| serviceError != null\)[\s\S]*?Action\(stringResource\(R\.string\.setup_skip\)\) \{ onFinish\(\) \}/.test(b[3]);
ok(hasSkip(1)&&hasSkip(2)&&!hasSkip(3)&&vpnEscape,'Skip is on screens 1 and 2; screen 3 (VPN) has Not now only after a refusal or a failed start, and it finishes the setup');
ok(/vpn_try_again\)\) \{ onVpn\(\) \}/.test(b[3])&&/vpnDeniedCount >= 2[\s\S]*setup_vpn_settings/.test(b[3]),'step 3: after a refusal "try again" is shown; from the 2nd refusal the VPN settings button too');
/* 1.48: screen 1 is merged, so the skip follows the branch that is drawn: needNotif also honours skippedNotif,
   otherwise a second tap on screen 1 changed nothing and the wizard stayed there. */
ok(/onSkip = \{ when \{ step == SetupFlow\.NOTIF -> if \(!notif && !skippedNotif\) skippedNotif = true else skippedBattery = true; step == SetupFlow\.CERT -> skippedCert = true; else -> skippedBattery = true \} \}/.test(scr),'onSkip: screen 1 -> the permission that is missing (notifications, else the battery exemption), screen 2 -> the certificate');
// enumerate every state: Skip on 1, 2, 4 must advance; no state outside 1..5
let states=0,advance=0,bad=[];const table={};
for(let m=0;m<128;m++){const [n,c,r,bt,sb,sn,sc]=[0,1,2,3,4,5,6].map(i=>!!(m>>i&1));const s=stepFor(n,c,r,bt,sb,sn,sc);states++;
 (table[s]=table[s]||[]).push(m);
 let nxt=null;if(s===1){nxt=n?stepFor(n,c,r,bt,true,sn,sc):stepFor(n,c,r,bt,sb,true,sc);if(nxt===s)nxt=stepFor(n,c,r,bt,true,true,sc);}if(s===2)nxt=stepFor(n,c,r,bt,sb,sn,true);
 if(nxt!==null){if(nxt>s)advance++;else bad.push(m)}}
ok(bad.length===0,'every state on screen 1 or 2: Skip moves to a later screen (on screen 1 it can take two skips when both permissions are pending; '+advance+' states checked)');
const per=[1,2,3,5].map(s=>'screen '+s+': '+(table[s]||[]).length+' states');
ok(true,'states by step of 128: '+per.join(', '));
// leave the app: no BackHandler in the wizard page, so the system Back closes the app and a later start resumes the same step
const main=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/MainActivity.kt'),'utf8');
ok(/BackHandler\(enabled = screen != "home" && screen != "setup"\)/.test(main),'system Back is not captured on the setup page (leaves the app, no loop)');
console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
