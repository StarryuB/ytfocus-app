// watchdog-safeprefs: every counter read in Watchdog.kt goes through SafePrefs (a wrong-typed value must not throw ClassCastException in a receiver).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const w=rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt');
ck('scan: SafePrefs used in Watchdog.kt',(w.match(/SafePrefs\./g)||[]).length>=4);
const raw=[...w.matchAll(/\b\w+\.(getInt|getLong|getBoolean|getString|getFloat)\(/g)].map(m=>m[0]);
ck('no raw prefs getter in Watchdog.kt: '+raw.join(','),raw.length===0);
// every prefs read in app/src/main goes through SafePrefs (a wrong-typed value must not throw ClassCastException in a receiver, the service or attachBaseContext)
const walk=d=>fs.readdirSync(path.join(R,d),{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(d+'/'+e.name):[d+'/'+e.name]);
const kt=walk('app/src/main').filter(f=>f.endsWith('.kt')&&!f.endsWith('/SafePrefs.kt'));
ck('scan: found Kotlin files',kt.length>20);
const offenders=[];let prefsFiles=0;
for(const f of kt){const s=rd(f);if(/getSharedPreferences/.test(s))prefsFiles++;
  for(const m of s.matchAll(/(getSharedPreferences\([^)]*\)|\b(p|prefs|sp|pref|sh))\.(getInt|getLong|getBoolean|getString|getFloat|getStringSet)\(/g))offenders.push(f.split('/').pop()+': '+m[0]);}
ck('scan: files using getSharedPreferences >= 5 ('+prefsFiles+')',prefsFiles>=5);
ck('no raw prefs getter in app/src/main: '+offenders.join(' | '),offenders.length===0);
const t=rd('app/src/test/java/com/ytfocus/app/vpn/PrefsWrongTypeTest.kt');
ck('PrefsWrongTypeTest covers reopenSetup with a String in done',/reopenSetup/.test(rd('app/src/test/java/com/ytfocus/app/vpn/PrefsWrongTypeTest.kt')));
ck('PrefsWrongTypeTest covers nobrowser',/"nobrowser"/.test(t)&&/bumpNoBrowser/.test(t));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
