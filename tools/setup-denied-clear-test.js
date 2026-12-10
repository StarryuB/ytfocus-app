// setup-denied-clear: the wizard's "denied" line goes away while the filter runs and when a new attempt starts. Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const s=rd('app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt');
ck('deniedStillShown(denied, running) = denied && !running',/internal fun deniedStillShown\(denied: Boolean, running: Boolean\): Boolean = denied && !running/.test(s));
ck('body gets deniedStillShown(vpnDenied, running)',/vpnDenied = deniedStillShown\(vpnDenied, running\)/.test(s));
ck('error line uses the same value',/localError = deniedStillShown\(vpnDenied, running\) \|\| vpnFailed/.test(s));
ck('onVpn clears vpnDenied before asking again',/onVpn = \{\s+vpnDenied = false\s+val prep/.test(s));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
