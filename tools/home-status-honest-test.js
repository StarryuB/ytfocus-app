// home-status-honest: while the filter runs and a Wi-Fi proxy was detected (YouTube not filtered), the status line is the existing "On, nothing filtered yet" (ON_IDLE), not "Filter is on". Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const sl=rd('app/src/main/java/com/ytfocus/app/ui/HomeStatusLine.kt'),hs=rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
ck('homeStatusLine takes proxy (default false)',/internal fun homeStatusLine\(running: Boolean, certInstalled: Boolean\?, paused: Boolean, warnNoPages: Boolean, proxy: Boolean = false\): StatusLine =/.test(sl));
ck('proxy gives ON_IDLE, after the certificate check (and after the scan-not-answered CHECKING line)',/NEEDS_CERT\s+(?:else if \(certInstalled == null\) StatusLine\.CHECKING[^\n]*\n\s*)?else if \(warnNoPages \|\| proxy\) StatusLine\.ON_IDLE/.test(sl));
ck('Home passes proxyHits > 0',/homeStatusLine\(isRunning && tunUp, certInstalled, pausedNow, HomeNotice\.NO_PAGES in notices, proxy = proxyHits > 0\)/.test(hs));
ck('the status line needs the tun loop, not just the service flag',/val tunUp by YtVpnService\.tunUp\.collectAsState\(\)/.test(hs));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
