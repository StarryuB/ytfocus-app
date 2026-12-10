// settings-state-matrix: on the wizard's VPN step a refusal or failed start the user just saw wins over an older service error (no two contradictory lines). Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const s=rd('app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt');
ck('setupServiceError takes localError (default false)',/internal fun setupServiceError\(step: Int, lastErrorId: Int\?, localShown: Boolean, localError: Boolean = false\): Int\? = when \{/.test(s));
ck('localError gives null, before the service error is returned',/lastErrorId == null -> null\s+(\/\*[^]*?\*\/\s+)?localError -> null/.test(s));
ck('call site passes the denied flag || vpnFailed',/localShown = vpnFailed, localError = (vpnDenied|deniedStillShown\(vpnDenied, running\)) \|\| vpnFailed\)/.test(s));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
