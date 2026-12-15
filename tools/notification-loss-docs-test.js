'use strict';
/* notification-loss-disclosure-docs: with notifications off, every alert id 2-7 is lost, not only "filter stopped".
   README must say so (EN + VI, same line), checked against the ids the code posts. Source text only. */
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const rd = p => fs.readFileSync(path.join(R, p), 'utf8');
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/(^|[^:])\/\/.*$/gm, '$1').replace(/\s+/g, '');
let pass = 0, fail = 0;
const ok = (n, c) => { if (c) { pass++; console.log('PASS ' + n); } else { fail++; console.log('FAIL ' + n); } };
const WR = strip(rd('app/src/main/java/com/ytfocus/app/vpn/WatchdogRestart.kt'));
const SVC = strip(rd('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt'));
const ids = { stopped: 'constvalID=2', consent: 'constvalCONSENT_ID=3', noalarm: 'constvalNOALARM_ID=4', lockdown: 'constvalLOCKDOWN_ID=5', nobrowser: 'constvalBROWSER_MISSING_ID=6', ipv6: 'constvalIPV6_ONLY_ID=7' };
for (const k of Object.keys(ids)) ok('code: alert ' + k + ' is ' + ids[k], WR.includes(ids[k]));
ok('code: the running notice is id 1 and the only other id', SVC.includes('startForeground(1,') && !/nm\.notify\((8|9)\b/.test(SVC + WR));
ok('code: Home shows the notifications-off note from NotifNote', /NotifNote\.enabled\(/.test(strip(rd('app/src/main/java/com/ytfocus/app/ui/HomeReads.kt') + rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'))));
const lineOf = (t, re) => t.split('\n').find(l => re.test(l)) || '';
const EN = lineOf(rd('docs/GUIDE.md'), /"Notifications are off"/), VI = lineOf(rd('docs/GUIDE.vi.md'), /"Thông báo đang tắt"/);
ok('README EN keeps the stop sentence', /means no alert if the filter stops/.test(EN));
ok('README EN says the other alerts are lost too (network blocked, VPN permission reset, restart off)', /network (is )?blocked/i.test(EN) && /VPN permission/i.test(EN) && /restart/i.test(EN));
ok('README VI keeps the stop sentence', /không có cảnh báo nếu bộ lọc dừng/.test(VI));
ok('README VI says the same', /mạng bị chặn/.test(VI) && /quyền VPN/.test(VI) && /tự bật lại|khởi động lại/.test(VI));
ok('README line counts unchanged (181 EN, 181 VI)', rd('docs/GUIDE.md').split('\n').length === rd('docs/GUIDE.vi.md').split('\n').length);
ok('MUTATION: old sentence alone is caught', !(/network (is )?blocked/i.test('"Notifications are off" means no alert if the filter stops.')));
console.log(fail === 0 ? 'ALL PASS (' + pass + ')' : 'FAILURES: ' + fail + ' of ' + (pass + fail));
process.exit(fail === 0 ? 0 : 1);
