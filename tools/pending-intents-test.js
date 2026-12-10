'use strict';
/* Pins docs/PENDING_INTENTS.md: the PendingIntent call sites, their request codes, and the single alarm. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..'), APP = path.join(ROOT, 'app/src/main/java/com/ytfocus/app');
function walk(d, out) { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); if (fs.statSync(p).isDirectory()) walk(p, out); else if (p.endsWith('.kt')) out.push(p); } return out; }
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '');
function check(files, doc) {
  const e = [];
  const sites = []; let m;
  for (const [f, src] of Object.entries(files)) { const re = /PendingIntent\.get(Activity|Service|Broadcast|ForegroundService)\(/g; while ((m = re.exec(src))) sites.push(path.basename(f) + ':' + m[1]); }
  const want = ['NotifTargets.kt:Activity', 'Watchdog.kt:Broadcast', 'WatchdogRestart.kt:Activity', 'YtVpnService.kt:Service', 'YtVpnService.kt:Service'];
  if (JSON.stringify(sites.slice().sort()) !== JSON.stringify(want.slice().sort())) e.push('PendingIntent sites changed: ' + sites.sort().join(','));
  const all = Object.values(files).join('\n');
  if (/FLAG_CANCEL_CURRENT|FLAG_NO_CREATE|FLAG_ONE_SHOT/.test(all)) e.push('a flag that cancels or consumes is used');
  const w = files['Watchdog.kt'] || '';
  if (!/PendingIntent\.getBroadcast\(\s*ctx,\s*77,\s*Intent\(ctx, WatchdogReceiver::class\.java\)/.test(w)) e.push('watchdog PendingIntent changed');
  if ((all.match(/setExactAndAllowWhileIdle|setAndAllowWhileIdle|AlarmManager\.(set|setExact|setRepeating|setAlarmClock)\(/g) || []).length !== 2) e.push('alarm set calls: expected exactly the two in Watchdog.schedule');
  for (const [f, src] of Object.entries(files)) if (path.basename(f) !== 'Watchdog.kt' && /AlarmManager|ALARM_SERVICE/.test(src)) e.push('alarm used outside Watchdog.kt: ' + path.basename(f));
  const nt = files['NotifTargets.kt'] || '';
  const rc = /fun requestCodeFor\(screen: String\): Int = when \(screen\) \{ CERT -> (\d+); STATUS -> (\d+); else -> (\d+) \}/.exec(nt);
  const st = /START_REQUEST_CODE = (\d+)/.exec(nt);
  if (!rc || !st) e.push('request codes not found'); else { const codes = [rc[1], rc[2], rc[3], st[1]]; if (new Set(codes).size !== 4) e.push('MainActivity request codes collide: ' + codes); }
  const svc = files['YtVpnService.kt'] || '';
  if (!/getService\(\s*this,\s*1,\s*Intent\(this, YtVpnService::class\.java\)\.setAction\(ACTION_STOP\)/.test(svc)) e.push('Stop PendingIntent changed');
  if (!/getService\(this, 3, Intent\(this, YtVpnService::class\.java\)\.setAction\(ACTION_REFRESH_NOTIF\)/.test(svc)) e.push('delete PendingIntent changed');
  const a = [/ACTION_STOP = "([^"]+)"/.exec(svc), /ACTION_REFRESH_NOTIF = "([^"]+)"/.exec(svc)];
  if (!a[0] || !a[1] || a[0][1] === a[1][1]) e.push('service actions collide');
  const wr = files['WatchdogRestart.kt'] || '';
  for (const t of wr.matchAll(/target = Intent\(([^)]*)\)/g)) if (/MainActivity/.test(t[1])) e.push('an alert target points at MainActivity');
  for (const k of ['| 77 |', 'FLAG_UPDATE_CURRENT', 'Watchdog.schedule', 'filterEquals']) if (!doc.includes(k)) e.push('doc misses ' + k);
  return e;
}
const files = {}; for (const f of walk(APP, [])) files[path.basename(f)] = strip(fs.readFileSync(f, 'utf8'));
const doc = fs.readFileSync(path.join(ROOT, 'docs/PENDING_INTENTS.md'), 'utf8');
const mut = (name, fn) => { const c = Object.assign({}, files); fn(c); return c; };
let failed = 0; const T = (n, f) => { try { f(); } catch (x) { failed++; console.log('FAIL ' + n + ' - ' + x.message); } };
T('real tree matches the doc', () => assert.deepStrictEqual(check(files, doc), []));
T('mutation: two screens share a request code', () => assert.ok(check(mut('x', c => { c['NotifTargets.kt'] = c['NotifTargets.kt'].replace('STATUS -> 6', 'STATUS -> 5'); }), doc).some(x => /collide/.test(x))));
T('mutation: a new PendingIntent site is caught', () => assert.ok(check(mut('x', c => { c['Other.kt'] = 'val p = PendingIntent.getBroadcast(ctx, 1, i, 0)'; }), doc).length > 0));
T('mutation: FLAG_CANCEL_CURRENT is caught', () => assert.ok(check(mut('x', c => { c['Other.kt'] = 'PendingIntent.FLAG_CANCEL_CURRENT'; }), doc).length > 0));
T('mutation: a second alarm caller is caught', () => assert.ok(check(mut('x', c => { c['Other.kt'] = 'val am = ctx.getSystemService(Context.ALARM_SERVICE)'; }), doc).length > 0));
T('mutation: stop and delete share an action', () => assert.ok(check(mut('x', c => { c['YtVpnService.kt'] = c['YtVpnService.kt'].replace('"com.ytfocus.app.REFRESH_NOTIF"', '"com.ytfocus.app.STOP"'); }), doc).length > 0));
console.log(failed ? 'FAIL ' + failed : 'ALL GREEN'); process.exit(failed ? 1 : 0);
