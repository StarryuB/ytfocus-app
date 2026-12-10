// doze-paths-doc: DOZE_PATHS.md lists every restart delay the code uses, and says which ones apply to the first crash only.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const doc=rd('docs/DOZE_PATHS.md');
const vpn='app/src/main/java/com/ytfocus/app/vpn/';
const w=rd(vpn+'Watchdog.kt'),rb=rd(vpn+'RebuildGate.kt');
ck('code: crash and rebuild delay 3 s',/const val RESTART_MS = 3_000L/.test(rb));
ck('code: task removed 5 s',/const val SOON_MS = 5_000L/.test(w));
ck('code: boot, update, app open, exact grant 20 s',/const val BOOT_RESTART_MS = 20_000L/.test(w)&&/fun rearmDelayMs\(armed: Boolean, running: Boolean\): Long\? = if \(running\) null else bootRestartDelayMs\(armed\)/.test(w));
const row=doc.split('\n').find(l=>/^\| Service killed, device in Doze/.test(l))||'';
ck('killed-in-Doze row found',row.length>0);
ck('3 s is for the first crash only',/3 s after a crash, the first one only/.test(row)&&/repeat/.test(row));
ck('5 s after a swipe from Recents listed',/5 s after a swipe from Recents/.test(row));
ck('20 s after the app is opened listed',/20 s after the app is opened/.test(row));
ck('20 s after update listed',/20 s after (a reboot or an update|boot or an update|boot or update)/.test(row));
ck('app open or exact grant replaces a pending back-off alarm',/replaces a pending (back-off )?alarm/.test(doc)&&/down count is kept/.test(doc));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
