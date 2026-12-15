// Pins the proposed pass thresholds in docs/RC_CHECKLIST.md (A4, A7, soak owner, rig-watch owner,
// live-region CA paths): present, same numbers as the code, and the A4 wake-up bound follows from the code constant.
// The Vietnamese twin was removed with the other Vietnamese documents, so the EN/VI parity half is gone.
// Run from repo root: node tools/rc-thresholds-test.js. Text only.
const fs=require('fs');const rd=f=>fs.readFileSync(f,'utf8');let f=0,ok=0;const chk=(n,c,d)=>{if(c)ok++;else{f++;console.log('FAIL '+n+(d?': '+d:''));}};
const en=rd('docs/RC_CHECKLIST.md').split('\n');
const find=(L,re)=>L.findIndex(l=>re.test(l));
const mins=Number(rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt').match(/RUNNING_MS = (\d+) \* 60_000L/)[1]);
const a4=find(en,/A4 Battery/);chk('A4 present',a4>=0);
const A=en[a4];
chk('A4 bound: 8 hours at a tick of '+mins+' min = '+(8*60/mins)+' wake-ups',A.includes('at most '+(8*60/mins)+' wake-ups')&&A.includes('every '+mins+' minutes')&&A.includes((60/mins)+' an hour'));
chk('A4 says proposed, the owner decides',/proposed, the owner decides/.test(A));
chk('A4 measures with batterystats, alarm, pidof',['dumpsys batterystats --reset','dumpsys batterystats --charged com.ytfocus.app','dumpsys alarm','pidof com.ytfocus.app'].every(s=>A.includes(s)));
chk('A4 does not invent a battery percent limit',!/(under|below|at most) \d+ ?%/.test(A));
const a7=find(en,/A7 Update/);chk('A7 present',a7>=0);
chk('A7 compares firstInstallTime, versionCode, Home values, Certificate "Installed"',['firstInstallTime','versionCode','`adb install -r`'].every(s=>en[a7].includes(s))&&en[a7].includes('"Installed"')&&/Pass \(proposed\)/.test(en[a7]));
const strings=rd('app/src/main/res/values/strings.xml');
chk('"Installed" is cert_state_ok',/name="cert_state_ok">Installed</.test(strings));
const s1=find(en,/48 h soak/);
chk('soak owner named (proposed)',s1>=0&&/Owner \(proposed\): the rig owner runs it/.test(en[s1]));
const w=find(en,/Watch the rig for 1 h/);
chk('rig-watch owner named (proposed)',w>=0&&/Owner \(proposed\): the rig watch reports/.test(en[w]));
const l=find(en,/Home, certificate row/);
chk('live-region line gives both Android paths',l>=0&&en[l].includes('Android 11 and 12:')&&en[l].includes('Android 13 and newer:')&&en[l].includes('More security settings > Encryption & credentials'));
chk('Android 13+ path in live-region line is marked not checked on a device',/not checked on a device/.test(en[l]));
console.log((f?'FAILED ':'PASSED ')+ok+' ok, '+f+' fail');process.exit(f?1:0);
