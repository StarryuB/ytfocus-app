'use strict';
/* Process-death claims (docs/PROCESS_DEATH_PATHS.md), read from the code and the docs. Nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const batteryItem = r => r.split('\n').find(l => /^4\. \*\*(Battery|Pin)\.\*\*/.test(l)) || '';
const oemEn = l => /Honor, Xiaomi/.test(l) && /Autostart/.test(l) && /not checked on/i.test(l);
const oemVi = l => /Honor, Xiaomi/.test(l) && /T\u1ef1 kh\u1edfi \u0111\u1ed9ng/.test(l);
const svc = rd('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
function stopReturnsNotSticky(s) { const i = s.indexOf('Kind.STOP'); const j = s.indexOf('return START_', i); return i > 0 && s.slice(j, j + 22) === 'return START_NOT_STICK'; }
T('README battery item names the maker autostart setting (en)', () => assert.ok(oemEn(batteryItem(rd('docs/GUIDE.md')))));
T('README battery item names the maker autostart setting (vi)', () => assert.ok(oemVi(batteryItem(rd('docs/GUIDE.vi.md')))));
T('user Stop disarms the watchdog and returns START_NOT_STICKY', () => { assert.ok(stopReturnsNotSticky(svc)); assert.ok(/Watchdog\.disarm\(this\)\s*\n\s*tearDown\(stopStartId/.test(svc)); });
T('watchdog uses an exact-while-idle alarm', () => assert.ok(/setExactAndAllowWhileIdle\(AlarmManager\.ELAPSED_REALTIME_WAKEUP/.test(rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt'))));
T('RESTART_PATHS says a force-stop clears the alarms', () => assert.ok(/App force-stop[^\n]*clears the alarms/.test(rd('docs/RESTART_PATHS.md'))));
T('README says opening the app after a force-stop re-arms the watchdog', () => assert.ok(/After the system force-stops the app, opening it once re-arms the watchdog/.test(rd('docs/GUIDE.md'))));
T('checks can fail', () => { assert.ok(!oemEn('x')); assert.ok(!oemVi('x')); assert.ok(!stopReturnsNotSticky('x')); assert.strictEqual(batteryItem('x'), ''); });
T('PROCESS_DEATH_PATHS has the table, no em dash, and names the key rows', () => { const d = rd('docs/PROCESS_DEATH_PATHS.md'); assert.ok(/^\| Event \| Code/m.test(d)); assert.ok(!d.includes('\u2014')); for (const k of ['Force-stop', 'Block connections without VPN', 'autostart']) assert.ok(d.includes(k), k); });
T('README en and vi have the same line count', () => assert.strictEqual(rd('docs/GUIDE.md').split('\n').length, rd('docs/GUIDE.vi.md').split('\n').length));
T('doc check can fail', () => assert.ok(!/^\| Event \| Code/m.test('x')));
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
