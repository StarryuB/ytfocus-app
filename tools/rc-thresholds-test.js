// Pins the proposed pass thresholds in docs/RC_CHECKLIST.md and .vi.md (A4, A7, soak owner, rig-watch owner, live-region CA paths): present in both languages, same numbers, and the A4 wake-up bound follows from the code constant.
// Run from repo root: node tools/rc-thresholds-test.js. Text only.
const fs=require('fs');const rd=f=>fs.readFileSync(f,'utf8');let f=0,ok=0;const chk=(n,c,d)=>{if(c)ok++;else{f++;console.log('FAIL '+n+(d?': '+d:''));}};
const en=rd('docs/RC_CHECKLIST.md').split('\n'),vi=rd('docs/RC_CHECKLIST.vi.md').split('\n');
chk('EN and VI have the same line count',en.length===vi.length,en.length+' vs '+vi.length);
const find=(L,re)=>L.findIndex(l=>re.test(l));
const nums=s=>(s.match(/\d+(?:[.,]\d+)*/g)||[]).join(' ');
const spans=s=>(s.match(/`[^`]*`/g)||[]).join('|');
const mins=Number(rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt').match(/RUNNING_MS = (\d+) \* 60_000L/)[1]);
const a4=find(en,/A4 Battery/),a4v=find(vi,/A4 Pin/);chk('A4 on the same line number in EN and VI',a4>=0&&a4===a4v);
const A=en[a4],AV=vi[a4v];
chk('A4 bound: 8 hours at a tick of '+mins+' min = '+(8*60/mins)+' wake-ups',A.includes('at most '+(8*60/mins)+' wake-ups')&&AV.includes('tối đa '+(8*60/mins)+' lần thức dậy')&&A.includes('every '+mins+' minutes')&&A.includes((60/mins)+' an hour'));
chk('A4 says proposed, the owner decides, in both',/proposed, the owner decides/.test(A)&&/đề xuất, the owner quyết/.test(AV));
chk('A4 measures with batterystats, alarm, pidof in both',['dumpsys batterystats --reset','dumpsys batterystats --charged com.ytfocus.app','dumpsys alarm','pidof com.ytfocus.app'].every(s=>A.includes(s)&&AV.includes(s)));
chk('A4 does not invent a battery percent limit',!/(under|below|at most|dưới|tối đa) \d+ ?%/.test(A+AV));
const a7=find(en,/A7 Update/),a7v=find(vi,/A7 Cập nhật/);chk('A7 same line number',a7>=0&&a7===a7v);
chk('A7 compares firstInstallTime, versionCode, Home values, Certificate "Installed"/"Đã cài"',['firstInstallTime','versionCode','`adb install -r`'].every(s=>en[a7].includes(s)&&vi[a7v].includes(s))&&en[a7].includes('"Installed"')&&vi[a7v].includes('"Đã cài"')&&/Pass \(proposed\)/.test(en[a7])&&/Đạt \(đề xuất\)/.test(vi[a7v]));
const strings=rd('app/src/main/res/values/strings.xml'),stringsVi=rd('app/src/main/res/values-vi/strings.xml');
chk('"Installed" and "Đã cài" are cert_state_ok',/name="cert_state_ok">Installed</.test(strings)&&/name="cert_state_ok">Đã cài</.test(stringsVi));
const s1=find(en,/48 h soak/),s1v=find(vi,/Soak 48 giờ/);
chk('soak owner named (proposed) in both',s1>=0&&s1===s1v&&/Owner \(proposed\): the rig owner runs it/.test(en[s1])&&/Người phụ trách \(đề xuất\): bên rig chạy/.test(vi[s1v]));
const w=find(en,/Watch the rig for 1 h/),wv=find(vi,/Theo dõi rig 1 giờ/);
chk('rig-watch owner named (proposed) in both',w>=0&&w===wv&&/Owner \(proposed\): the rig watch reports/.test(en[w])&&/Người phụ trách \(đề xuất\): bên rig theo dõi và báo/.test(vi[wv]));
const l=find(en,/Home, certificate row/),lv=find(vi,/Màn hình chính, hàng chứng chỉ/);
chk('live-region line gives both Android paths in EN and VI',l>=0&&l===lv&&en[l].includes('Android 11 to 13:')&&en[l].includes('Android 14 and newer:')&&en[l].includes('Security & privacy > More security & privacy')&&vi[lv].includes('Android 11 đến 13:')&&vi[lv].includes('Android 14 trở lên:')&&vi[lv].includes('Bảo mật và quyền riêng tư > Các chế độ khác về bảo mật và quyền riêng tư'));
chk('Android 14 path in live-region line is marked not checked on a device',/not checked on a device/.test(en[l])&&/chưa kiểm trên máy/.test(vi[lv]));
for(const [n,i,j] of [['A4',a4,a4v],['A7',a7,a7v],['soak',s1,s1v],['rig watch',w,wv],['live regions',l,lv]]){chk(n+': same numbers EN=VI',nums(en[i])===nums(vi[j]),nums(en[i])+' | '+nums(vi[j]));chk(n+': same code spans EN=VI',spans(en[i])===spans(vi[j]));}
console.log((f?'FAILED ':'PASSED ')+ok+' ok, '+f+' fail');process.exit(f?1:0);
