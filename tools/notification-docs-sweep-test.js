'use strict';
/* notification-text-length-and-channel-docs-sweep: docs/NOTIFICATIONS.md against the code and string resources.
   Source text only. */
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const rd = p => fs.readFileSync(path.join(R, p), 'utf8');
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/(^|[^:])\/\/.*$/gm, '$1').replace(/\s+/g, '');
let pass = 0, fail = 0;
const ok = (n, c) => { if (c) { pass++; console.log('PASS ' + n); } else { fail++; console.log('FAIL ' + n); } };
const res = f => { const m = {}; for (const x of rd(f).matchAll(/<string name="([^"]+)">([\s\S]*?)<\/string>/g)) m[x[1]] = x[2].replace(/\\'/g, "'").replace(/\\"/g, '"'); return m; };
const EN = res('app/src/main/res/values/strings.xml'), VI = res('app/src/main/res/values-vi/strings.xml');
const D = rd('docs/NOTIFICATIONS.md');
const keys = { 2: ['alert_stopped_title', 'alert_stopped_text'], 3: ['alert_consent_title', 'alert_consent_text'], 4: ['alert_noalarm_title', 'alert_noalarm_text'], 5: ['alert_lockdown_title', 'alert_lockdown_text'], 6: ['alert_browser_title', 'alert_browser_text'], 7: ['alert_ipv6_title', 'alert_ipv6_text'] };
const bodyLine = id => (D.match(new RegExp('^- ' + id + ': (.*)$', 'm')) || [])[1] || '';
for (const id of Object.keys(keys)) {
  const [t, b] = keys[id], line = bodyLine(id);
  ok('id ' + id + ' body EN in docs equals strings.xml', line.includes('"' + EN[b] + '"'));
  ok('id ' + id + ' body VI in docs equals strings.xml', line.includes('"' + VI[b] + '"'));
  const row = (D.match(new RegExp('^\\| ' + id + ' \\|.*$', 'm')) || [])[0] || '';
  ok('id ' + id + ' title EN/VI in the table equals strings.xml', row.includes('"' + EN[t] + '"') && row.includes('"' + VI[t] + '"'));
}
const lens = { en: Math.max(...Object.values(keys).map(k => EN[k[0]].length), EN.notif_title.length), vi: Math.max(...Object.values(keys).map(k => VI[k[0]].length), VI.notif_title.length) };
ok('docs: longest title ' + lens.en + ' EN / ' + lens.vi + ' VI', new RegExp('longest is ' + lens.en + ' characters in EN and ' + lens.vi + ' in VI').test(D));
const bl = { en: Math.max(...Object.values(keys).map(k => EN[k[1]].length)), vi: Math.max(...Object.values(keys).map(k => VI[k[1]].length)) };
ok('docs: longest body ' + bl.en + ' EN / ' + bl.vi + ' VI', new RegExp('longest \\(id 4\\) is ' + bl.en + ' characters in EN and ' + bl.vi + ' in VI').test(D));
ok('longest body is id 4 in both languages', Object.entries(keys).every(([id, k]) => id === '4' || (EN[k[1]].length <= EN[keys[4][1]].length && VI[k[1]].length <= VI[keys[4][1]].length)));
/* channels, importance, flags from code */
const WR = strip(rd('app/src/main/java/com/ytfocus/app/vpn/WatchdogRestart.kt')), SV = strip(rd('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt')), NC = strip(rd('app/src/main/java/com/ytfocus/app/vpn/NotifChannels.kt'));
ok('code: alerts channel ytfocus_alert2 HIGH(4), info channel ytfocus_info DEFAULT(3), running LOW', NC.includes('ALERTS="ytfocus_alert2"') && (NC.includes('ALERTS_IMPORTANCE=4')||NC.includes('ALERTS_IMPORTANCE=NotificationManager.IMPORTANCE_HIGH')) && NC.includes('INFO="ytfocus_info"') && (NC.includes('INFO_IMPORTANCE=3')||NC.includes('INFO_IMPORTANCE=NotificationManager.IMPORTANCE_DEFAULT')) && SV.includes('NotificationManager.IMPORTANCE_LOW'));
ok('docs: channel/importance cells match (2 high alert2, 3 default info, 4 default info, 5 high alert2, 6 high alert2, 7 default info)', [[2, 'ytfocus_alert2', 'high'], [3, 'ytfocus_info', 'default'], [4, 'ytfocus_info', 'default'], [5, 'ytfocus_alert2', 'high'], [6, 'ytfocus_alert2', 'high'], [7, 'ytfocus_info', 'default']].every(([id, ch, imp]) => { const row = (D.match(new RegExp('^\\| ' + id + ' \\|.*$', 'm')) || [])[0] || ''; return row.includes('`' + ch + '`') && new RegExp('\\| ' + imp + '[ ,|]').test(row); }));
ok('docs: id 1 row says channel ytfocus_vpn, low, ongoing', /^\| 1 \|.*`ytfocus_vpn`.*low, ongoing/m.test(D) && SV.includes('CHANNEL_ID="ytfocus_vpn"') && SV.includes('.setOngoing(true)'));
ok('code: helper post() uses autoCancel and onlyAlertOnce for ids 2,3,4,5,6,7', WR.includes('.setAutoCancel(true).setOnlyAlertOnce(true)') && /nm\.notify\(3,[\s\S]*?\.setAutoCancel\(true\)\.setOnlyAlertOnce\(true\)[\s\S]*?\.build\(\)/.test(SV.slice(SV.indexOf('nm.notify(3,'), SV.indexOf('nm.notify(3,') + 700)));
ok('code: no timeoutAfter, no setOngoing besides id 1, no priority/group/category', !/setTimeoutAfter|setGroup|setCategory|setPriority/.test(WR + SV) && (SV.match(/setOngoing\(true\)/g) || []).length === 1 && !/setOngoing/.test(WR));
ok('docs claim: ids 2-7 private visibility and id 1 secret, checked in code', /private visibility/.test(D) && (WR.match(/VISIBILITY_PRIVATE/g) || []).length === 1 && (SV.match(/VISIBILITY_PRIVATE/g) || []).length === 2 && SV.includes('VISIBILITY_SECRET'));
ok('docs: no mention of timeouts that the code does not set', !/timeoutAfter|times out|disappears after/i.test(D));
console.log(fail === 0 ? 'ALL PASS (' + pass + ')' : 'FAILURES: ' + fail + ' of ' + (pass + fail));
process.exit(fail === 0 ? 0 : 1);
