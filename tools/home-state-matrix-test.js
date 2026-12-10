// home-state-matrix: one start-error line on Home and Status. Holes found by reading Home/Status on the state matrix (see Kotlin StateMatrixTest):
// (A) service sets lastError=vpn_denied AND Home's local `denied` shows the same text: two identical lines; (B) `denied` is not cleared when the filter starts by another path (alert tap, watchdog):
// "Filter is on" with "VPN permission denied"; (C) Status said "Nothing to report" while Home showed a start error. Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const ha=rd('app/src/main/java/com/ytfocus/app/ui/HomeAttention.kt'),hs=rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
ck('startErrorLine exists',/internal fun startErrorLine\(running: Boolean, denied: Boolean, lastErrorId: Int\?, noDialog: Boolean = false\): Int\? = when \{\s*running -> null\s*noDialog -> com\.ytfocus\.app\.R\.string\.vpn_failed\s*denied -> com\.ytfocus\.app\.R\.string\.vpn_denied\s*else -> lastErrorId\s*\}/.test(ha));
const home=hs.slice(hs.indexOf('fun HomeScreen('),hs.indexOf('fun BlocksPage('));
const sp=hs.slice(hs.indexOf('fun StatusPage('),hs.indexOf('private fun AttentionRow'));
ck('scan: found Home and StatusPage',home.length>1000&&sp.length>500);
ck('Home computes one start error line',/val startError = startErrorLine\(isRunning, denied, vpnError, noDialog\)/.test(home));
ck('Home no longer draws denied and vpnError as two labels',!/if \(denied\) Label\(stringResource\(R\.string\.vpn_denied\)/.test(home)&&!/vpnError\?\.let \{ Label/.test(home));
ck('Home draws startError once',/startError\?\.let \{ Label\(stringResource\(it\)/.test(home));
ck('Home actions use startError, not the raw lastError',!/errorAction\(vpnError/.test(home)&&/errorAction\(startError/.test(home));
ck('Home Retry: shown vpn_denied or RETRY',/startError == R\.string\.vpn_denied \|\| errorAction\(startError\) == ErrorAction\.RETRY/.test(home));
ck('Status draws the start error and does not say "nothing to report" over it',/startErrorLine\(running, false, vpnError\)/.test(sp)&&/statusError == null && statusNone\(list, if \(filtersKnown\) certInstalled else null\)/.test(sp)&&/statusError\?\.let \{ Label\(stringResource\(it\)/.test(sp));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
