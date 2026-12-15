'use strict';
/* What the start path may block the main thread on (docs/START_LATENCY.md). Read from the code, not run on a device.
   1. every runBlocking carries a timeout in the same statement;
   2. synchronous prefs writes (commit) stay in the files and counts listed, so a new one on the start path is a decision, not an accident;
   3. startForeground comes before the CA and proxy build, and Filters.refresh stays on its own thread;
   4. the tearDown join of the tun thread is bounded. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const APP = path.join(__dirname, '..', 'app/src/main/java/com/ytfocus/app');
const walk = d => fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : e.name.endsWith('.kt') ? [path.join(d, e.name)] : []);
const files = walk(APP).map(f => [path.relative(APP, f), fs.readFileSync(f, 'utf8')]);
/* vpn/Watchdog.kt: 9 since the battery fix (was 13): the five episode flags write through one guarded site (flagWrite commits only on a change), so a healthy tick commits 0 times instead of 2. */
const COMMITS = { 'ui/SetupFlow.kt': 1, 'proxy/Certs.kt': 1, 'L10n.kt': 1, 'vpn/AlwaysOn.kt': 1, 'vpn/Watchdog.kt': 9 };
function commitDiff(fs_) {
  const got = {};
  for (const [f, s] of fs_) { const n = (s.match(/\.commit\(\)/g) || []).length; if (n) got[f] = n; }
  const bad = [];
  for (const f of new Set([...Object.keys(got), ...Object.keys(COMMITS)])) if ((got[f] || 0) !== (COMMITS[f] || 0)) bad.push(f + ': ' + (got[f] || 0) + ' commit() calls, listed ' + (COMMITS[f] || 0));
  return bad;
}
/* The one runBlocking that carries no timeout of its own: Settings.readPrefsBlocking. A coroutine timeout cannot cut a blocking read, so readPrefsFile runs it on a daemon thread and waits on a latch with the budget (data/Settings.kt). Allowed only while that is still true. */
function readOnDaemon(f, l, s) { return f === 'data/Settings.kt' && /private fun readPrefsBlocking\(/.test(l) && /Thread\s*\{[^}]*read\(f\)[\s\S]{0,200}isDaemon\s*=\s*true[\s\S]{0,200}done\.await\(budgetMs/.test(s); }
function blocking(fs_) {
  const bad = [];
  for (const [f, s] of fs_) s.split('\n').forEach((l, i) => { if (/^\s*(\/\/|\/\*|\*|import)/.test(l)) return; if (/runBlocking\s*\{/.test(l) && !/withTimeoutOrNull\(/.test(l) && !readOnDaemon(f, l, s)) bad.push(f + ':' + (i + 1) + ' runBlocking without a timeout'); });
  return bad;
}
function order(svc) {
  const bad = [];
  const sf = svc.indexOf('startForegroundCompat(buildRunningNotification(nm))'), ep = svc.indexOf('val proxyOk = ensureProxy()'), es = svc.indexOf('vpnInterface = builder.establish()');
  if (!(sf > 0 && sf < ep && ep < es)) bad.push('startForeground, ensureProxy, establish are not in that order');
  if (!/tun\?\.join\(\d+\)/.test(svc)) bad.push('the tun join is not bounded');
  return bad;
}
function refresh(fl) { return /Thread\s*\{[\s\S]{0,200}FilterUpdater\.update\(/.test(fl) ? [] : ['Filters.refresh does not download on its own thread']; }
let failed = 0; const T = (n, f) => { try { f(); } catch (e) { failed++; console.log('FAIL ' + n + ' - ' + e.message); } };
const svc = files.find(([f]) => f === 'vpn/YtVpnService.kt')[1], fl = files.find(([f]) => f === 'inject/FilterList.kt')[1];
T('every runBlocking has a timeout', () => assert.deepStrictEqual(blocking(files), []));
T('the synchronous prefs writes are the listed ones', () => assert.deepStrictEqual(commitDiff(files), []));
T('start order and the bounded join', () => assert.deepStrictEqual(order(svc), []));
T('the filter download runs off the calling thread', () => assert.deepStrictEqual(refresh(fl), []));
T('the checks can fail', () => {
  assert.strictEqual(blocking([['a.kt', 'runBlocking { x.first() }']]).length, 1);
  assert.strictEqual(blocking([['a.kt', 'runBlocking { withTimeoutOrNull(5) { x } }']]).length, 0);
  assert.strictEqual(blocking([['data/Settings.kt', 'private fun readPrefsBlocking(f: File) = runBlocking { x }']]).length, 1);   /* without the daemon-thread wait the allowance does not apply */
  assert.strictEqual(commitDiff([...files, ['vpn/New.kt', 'p.edit().commit()']]).length, 1);
  assert.strictEqual(commitDiff(files.filter(([f]) => f !== 'L10n.kt')).length, 1);
  assert.ok(order(svc.replace('val proxyOk = ensureProxy()', 'val proxyOk0 = true')).length > 0);
  assert.ok(order(svc.replace('tun?.join(500)', 'tun?.join()')).length > 0);
  assert.ok(refresh('fun refresh() { FilterUpdater.update(a) }').length > 0);
});
if (failed) { console.log('FAIL ' + failed + ' of 5'); process.exit(1); } else console.log('ALL GREEN (5 checks)');
