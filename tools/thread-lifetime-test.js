'use strict';
/* Thread lifetime table of YtVpnService, checked against the source (read from the code, not run on a device).
   1. Every thread the service creates is in THREADS below: a new thread fails this test until it is classified (who ends it, what it holds).
   2. Every write a thread body makes to a field that outlives the instance (companion fields, other singletons) has a generation guard before it.
   3. Every tearDown step that writes shared state after the tun fd is closed is guarded by tearDownMayFinish.
   The checker is also run on a mutated copy of the source (guards removed): it must report holes there, so it can fail. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const SRC = path.join(__dirname, '..', 'app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');

/* name -> how it ends, and whether it is daemon. 'epoch' = the loop or the late step checks epoch.isCurrent; 'interrupt' = tearDown interrupts it; 'bounded' = ends by itself within the stated time. */
const THREADS = {
  'ytfocus-netpoll':      { ends: 'epoch+bounded', note: 'sleeps POLL_MS (60 s), then leaves when the epoch moved; holds the service for at most one poll after onDestroy' },
  'ytfocus-proxy':        { ends: 'proxy.stop+interrupt', note: 'startBlocking returns when tearDown stops the proxy; crash report is epoch gated' },
  'ytfocus-recover':      { ends: 'bounded', note: 'runs one tearDown; every step after the tun fd is generation guarded' },
  'ytfocus-tun':          { ends: 'tunRunning+fd close', note: 'ends when tunRunning is false or the fd is closed; tearDown joins it up to 500 ms; crash report is epoch gated' },
  'ytfocus-netchange':    { ends: 'epoch+bounded', note: 'sleeps at most MIN_GAP_MS, then acts only if the epoch still matches' },
  'ytfocus-browserchange':{ ends: 'epoch+bounded', note: 'same as netchange' },
};
/* writes to state that outlives one instance or one run, and the guard that must precede them in the same thread body */
const SHARED = [
  { re: /isRunning\.value\s*=/,   guards: ['tearDownMayFinish(', 'epoch.isCurrent('] },
  { re: /lastError\.value\s*=/,   guards: ['epoch.isCurrent('] },
  { re: /lastRebuildAt\s*=/,      guards: ['epoch.isCurrent('] },
  { re: /startGen\.(incrementAndGet|set)\(/, guards: ['epoch.isCurrent('] },
  { re: /proxyDied\s*=\s*true/,   guards: ['epoch.isCurrent('] },
];
function bodyAt(src, open) { let d = 0; for (let i = open; i < src.length; i++) { if (src[i] === '{') d++; else if (src[i] === '}') { d--; if (d === 0) return src.slice(open, i + 1); } } throw new Error('unbalanced'); }
function threadBodies(src) {
  const out = []; const re = /thread\(name\s*=\s*"([^"]+)"[^)]*\)\s*\{/g; let m;
  while ((m = re.exec(src))) out.push({ name: m[1], body: bodyAt(src, m.index + m[0].length - 1) });
  return out;
}
function check(src) {
  const holes = []; const bodies = threadBodies(src);
  for (const t of bodies) {
    if (!THREADS[t.name]) holes.push('unclassified thread ' + t.name);
    for (const s of SHARED) { const m = s.re.exec(t.body); if (!m) continue;
      const before = t.body.slice(0, m.index); if (!s.guards.some(g => before.includes(g))) holes.push(t.name + ': unguarded write ' + s.re); }
  }
  for (const n of Object.keys(THREADS)) if (!bodies.some(b => b.name === n)) holes.push('classified thread not found: ' + n);
  /* tearDown: the steps after "tunfd" */
  const td = src.indexOf('private fun tearDown('); const tb = bodyAt(src, src.indexOf('{', src.indexOf(')', td) + 1));
  const lines = tb.split('\n'); let after = false;
  for (const l of lines) {
    if (l.includes('t.step("tunfd")')) { after = true; continue; }
    if (!after) continue;
    if (/t\.step\("(foreground|stopSelf|isRunning)"\)/.test(l) && !l.includes('tearDownMayFinish(')) holes.push('tearDown step after tunfd not generation guarded: ' + l.trim().slice(0, 40));
    if (/t\.step\("tunthread"\)/.test(l) && false) {}
  }
  const tt = tb.slice(tb.indexOf('t.step("tunthread")'));
  if (!/tearDownMayFinish\([\s\S]{0,40}\)\)\s*tunThread\s*=\s*null/.test(tt.slice(0, 400))) holes.push('tunThread = null is not generation guarded');
  /* the generation counter outlives the instance, like isRunning */
  const comp = src.slice(src.indexOf('companion object'), src.indexOf('private var vpnInterface'));
  if (!comp.includes('val startGen')) holes.push('startGen is not in the companion');
  /* no thread other than the listed ones, no unnamed Thread( */
  const un = src.match(/[^a-zA-Z.]Thread\(\{/g); if (un) holes.push('unnamed Thread({ in the service');
  return holes;
}
let failed = 0; function T(n, f) { try { f(); } catch (e) { failed++; console.log('FAIL ' + n + ' - ' + e.message); } }
const src = fs.readFileSync(SRC, 'utf8');
T('every thread is classified and every shared write in a thread is generation guarded', () => { const h = check(src); assert.deepStrictEqual(h, []); });
T('the checker can fail: a copy without the epoch guards reports holes', () => {
  const bad = src.split('epoch.isCurrent(ep) && ').join('').split('if (!epoch.isCurrent(ep)) return@thread').join('');
  assert.ok(check(bad).length > 0, 'no hole reported on a mutated source');
});
T('the checker can fail: an unclassified thread is reported', () => {
  const bad = src.replace('thread(name = "ytfocus-netpoll"', 'thread(name = "ytfocus-new-thing"');
  assert.ok(check(bad).some(x => x.includes('unclassified')));
});
T('the checker can fail: a per-instance generation is reported', () => {
  const bad = src.replace('        private val startGen = java.util.concurrent.atomic.AtomicInteger()\n', '').replace('    private var proxy: ProxyServer?', '    private val startGen = java.util.concurrent.atomic.AtomicInteger()\n    private var proxy: ProxyServer?');
  assert.ok(check(bad).some(x => x.includes('companion')));
});
if (failed) { console.log('FAIL ' + failed + ' of 4'); process.exit(1); } else console.log('ALL GREEN (4 checks)');
