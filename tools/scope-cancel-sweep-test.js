'use strict';
/* Scope-cancel sweep: important non-UI work (VPN teardown, watchdog/receiver restarts,
   notifications, file writes) must not run in a scope that a lifecycle end cancels
   before the work runs. The service tears down synchronously, receivers work
   synchronously, and the DataStore keeps a process-lifetime IO+SupervisorJob scope.
   The one sure defect of this class was the ON_STOP flush pair (onstop-flush-scope-test.js).
   Source-text checks; nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const vpn = rd('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
const wd = rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt');
const st = rd('app/src/main/java/com/ytfocus/app/data/Settings.kt');
const section = (s, from, to) => { const i = s.indexOf(from); const j = s.indexOf(to, i + 1); assert.ok(i > 0 && j > i, 'section: ' + from); return s.slice(i, j); };
T('tearDown runs no coroutine launch, no new scope, no runBlocking', () => {
  const td = section(vpn, 'private fun tearDown', 'override fun onTaskRemoved');
  assert.ok(!/\.launch|CoroutineScope\(|runBlocking/.test(td), 'tearDown body launches into a scope');
});
T('service onDestroy cancels the config follower and launches nothing', () => {
  const od = section(vpn, 'override fun onDestroy', '\n}');
  assert.ok(/configJob\?\.coroutineContext\?\.get\(kotlinx\.coroutines\.Job\)\?\.cancel\(\)/.test(od), 'configJob cancel missing');
  assert.ok(!/\.launch|runBlocking|CoroutineScope\(/.test(od), 'onDestroy launches into a scope');
});
T('receivers work synchronously (no launch, goAsync, runBlocking, new scope)', () => {
  assert.ok(!/\.launch|goAsync|runBlocking|CoroutineScope\(/.test(wd));
});
T('the DataStore scope is process-lifetime (IO + SupervisorJob), not lifecycle-bound', () => {
  assert.ok(/CoroutineScope\(kotlinx\.coroutines\.Dispatchers\.IO \+ kotlinx\.coroutines\.SupervisorJob\(\)\)/.test(st));
});
T('the config follower rethrows cancellation and retries other failures', () => {
  assert.ok(/fun followConfig/.test(st) && /while \(isActive\)/.test(st));
  assert.ok(/catch \(e: kotlinx\.coroutines\.CancellationException\) \{ throw e \}/.test(st));
});
T('filter reset and undo are blocking writes (no suspend), so a started call finishes', () => {
  const fl = rd('app/src/main/java/com/ytfocus/app/inject/FilterList.kt');
  assert.ok(!/suspend fun (resetKeepingCopy|undoReset|reset)\b/.test(fl));
  assert.ok(/fun resetKeepingCopy/.test(fl) && /fun undoReset/.test(fl));
});
T('checks can fail', () => {
  assert.ok(/\.launch/.test('scope.launch { x() }'));
  assert.ok(!/CoroutineScope\(kotlinx\.coroutines\.Dispatchers\.IO/.test('x'));
  assert.ok(/suspend fun reset\b/.test('suspend fun reset()'));
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
