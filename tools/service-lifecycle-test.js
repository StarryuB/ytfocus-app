'use strict';
/* Checks docs/SERVICE_LIFECYCLE.md against YtVpnService.kt and docs/START_MATRIX.md: which handler updates isRunning, the notifications and the alarm. Read from the code, not run on a device.
   Each check runs on the real source and, for the ones that name a mutation, on a copy with the effect removed: the checker must then report it. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const SRC = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt'), 'utf8');
const MATRIX = fs.readFileSync(path.join(ROOT, 'docs/START_MATRIX.md'), 'utf8');
const DOC = fs.readFileSync(path.join(ROOT, 'docs/SERVICE_LIFECYCLE.md'), 'utf8');
function body(src, sig) { const i = src.indexOf(sig); if (i < 0) throw new Error('not found: ' + sig); const o = src.indexOf('{', src.indexOf(')', i)); let d = 0; for (let k = o; k < src.length; k++) { if (src[k] === '{') d++; else if (src[k] === '}') { d--; if (d === 0) return src.slice(o, k + 1); } } throw new Error('unbalanced'); }
const has = (b, s) => b.includes(s);
const before = (b, a, c) => b.indexOf(a) >= 0 && b.indexOf(c) > b.indexOf(a);
const noRace = b => b.split('if (stopRequested) Watchdog.disarm(this)').join('');   /* a Stop that raced the alarm: it disarms again, so the alarm does not outlive it */
function check(src) {
  const h = [];
  const rev = body(src, 'override fun onRevoke(');
  if (!before(rev, 'Watchdog.disarm(', 'tearDown()')) h.push('onRevoke must disarm before tearDown');
  if (!has(rev, 'notifyStoppedIfUnexpected(revoked = true)')) h.push('onRevoke must post the stopped alert (revoked)');
  const crash = body(src, 'private fun recoverAfterCrash(');
  if (!before(crash, 'notifyStoppedIfUnexpected(ep = ep)', 'tearDown(onlyRun = ep)')) h.push('crash recovery: alert before tearDown(onlyRun)');
  if (has(noRace(crash), 'Watchdog.disarm(')) h.push('crash recovery must not disarm (the watchdog restarts the filter)');
  for (const f of ['private fun checkLinkChange(', 'private fun checkBrowserChange(']) {
    const b = body(src, f);
    if (!has(b, 'tearDown(onlyRun = ep)') || !has(b, 'Watchdog.schedule(this, RebuildGate.RESTART_MS)')) h.push(f + ' must schedule the restart and tear down its own run');
    if (has(b, 'notifyStoppedIfUnexpected') || has(b, 'Watchdog.disarm(')) h.push(f + ' must not alert or disarm');
  }
  const des = body(src, 'override fun onDestroy(');
  if (!has(des, 'tearDown()') || !has(des, 'notifyStoppedIfUnexpected()') || has(noRace(des), 'Watchdog.disarm(')) h.push('onDestroy: alert, tearDown, no disarm');
  const tr = body(src, 'override fun onTaskRemoved(');
  if (has(tr, 'tearDown(') || !has(tr, 'Watchdog.schedule(')) h.push('onTaskRemoved only pulls the alarm forward');
  const sc = body(src, 'override fun onStartCommand(');
  const stop = sc.slice(sc.indexOf('Kind.STOP'), sc.indexOf('Kind.REFRESH'));
  if (!(before(stop, 'stopRequested = true', 'Watchdog.disarm(') && before(stop, 'Watchdog.disarm(', 'tearDown(stopStartId = startId)') && has(stop, 'stopSelf(startId)'))) h.push('Stop: stopRequested, disarm, tearDown(id), stopSelf(id)');
  /* isRunning: one true writer (the start path), two false writers (abortStaleStart, tearDown step) */
  const w = [...src.matchAll(/isRunning\.value = (true|false)/g)].map(m => m[1]);
  if (w.filter(x => x === 'true').length !== 1 || w.filter(x => x === 'false').length !== 2) h.push('isRunning writers: expected 1 true and 2 false, found ' + w.join(','));
  if (!has(body(src, 'private fun abortStaleStart('), 'isRunning.value = false')) h.push('abortStaleStart must clear isRunning');
  if (!/t\.step\("isRunning"\)\s*\{\s*if \(StartRace\.tearDownMayFinish/.test(src)) h.push('the tearDown isRunning step must be generation guarded');
  /* the running notification (id 1) is only posted by startForeground and the refresh branch */
  const n1 = [...src.matchAll(/nm\.notify\(1,/g)].length; if (n1 !== 1) h.push('notify(1) sites: ' + n1);
  /* START_MATRIX exit counts */
  const st = (sc.match(/return START_STICKY/g) || []).length, ns = (sc.match(/return START_NOT_STICKY/g) || []).length;
  const m = /Exits: (\d+) exits return START_STICKY and (\d+) return START_NOT_STICKY/.exec(MATRIX);
  if (!m || +m[1] !== st || +m[2] !== ns) h.push('START_MATRIX exit counts ' + (m ? m[1] + '/' + m[2] : '?') + ' differ from the source ' + st + '/' + ns);
  return h;
}
let failed = 0; const T = (n, f) => { try { f(); } catch (e) { failed++; console.log('FAIL ' + n + ' - ' + e.message); } };
T('the handlers update isRunning, the notifications and the alarm as the lifecycle table says', () => assert.deepStrictEqual(check(SRC), []));
const mutate = (a, b) => { assert.ok(SRC.includes(a), 'mutation anchor missing: ' + a); return SRC.replace(a, b); };
T('checker fails: onRevoke without disarm', () => { const bad = mutate('        Watchdog.disarm(this)\n        notifyStoppedIfUnexpected(revoked = true)', '        notifyStoppedIfUnexpected(revoked = true)'); assert.ok(check(bad).some(x => x.includes('onRevoke'))); });
T('checker fails: an extra isRunning writer', () => { const bad = SRC.replace('        tunRunning = false\n        runCatching { netCallback', '        tunRunning = false\n        isRunning.value = false\n        runCatching { netCallback'); assert.ok(check(bad).some(x => x.includes('isRunning writers'))); });
T('checker fails: a changed exit count', () => { const bad = SRC.replace('return START_NOT_STICKY', 'return START_STICKY'); assert.ok(check(bad).some(x => x.includes('START_MATRIX'))); });
T('the lifecycle doc names every event and state', () => { for (const w of ['Idle', 'Starting', 'Running', 'Stopping', 'Lockdown', 'Start', 'Stop', 'Revoke', 'Network change', 'Browser gone', 'Crash', 'System destroy', 'Task removed']) assert.ok(DOC.includes(w), 'doc lacks ' + w); });
if (failed) { console.log('FAIL ' + failed + ' of 5'); process.exit(1); } else console.log('ALL GREEN (5 checks)');
