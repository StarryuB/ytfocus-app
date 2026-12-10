// arm-disarm-race: model of YtVpnService run state against the Home toggle: one main thread (intents are handled whole and in order, the button label follows the
// static isRunning flow), one recover thread that tears a crashed run down step by step, instances that die with stopSelf and are re-created by the next intent.
// The model is a transcription; the source pins fail when the Kotlin drifts from it. Read from the code, not run on a device.
'use strict';
const assert = require('assert'), fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..', 'app/src/main/java/com/ytfocus/app');
const rd = p => fs.readFileSync(path.join(R, p), 'utf8');
const flat = s => s.replace(/\s+/g, '');
const svcF = flat(rd('vpn/YtVpnService.kt')), homeF = flat(rd('ui/HomeScreen.kt')), wdF = flat(rd('vpn/Watchdog.kt'));
let fail = 0, ran = 0;
const T = (name, f) => { ran++; try { f(); } catch (e) { fail++; console.log('FAIL', name, '-', e.message.split('\n')[0]); } };
// startGen is per instance unless it is declared before the first instance field (inside the companion object)
const genIsStatic = svcF.indexOf('valstartGen=') > 0 && svcF.indexOf('valstartGen=') < svcF.indexOf('privatevarvpnInterface');

T('source pins the model relies on', () => {
  assert(svcF.includes('valisRunning=MutableStateFlow(false)'), 'isRunning is a shared static flow');
  assert(svcF.indexOf('valisRunning=') < svcF.indexOf('privatevarvpnInterface'), 'isRunning is in the companion');
  assert(svcF.includes('privatevalepoch=RunEpoch()') && svcF.includes('privatevaltearDownGate=TearDownGate()'), 'epoch and gate are per instance');
  const td = svcF.substring(svcF.indexOf('privatefuntearDown('), svcF.indexOf('overridefunonTaskRemoved'));
  const order = ['step("ca")', 'step("netcb")', 'step("pkgwatch")', 'step("proxy")', 'step("proxyThread")', 'step("tunfd")', 'step("tunthread")', 'step("foreground")', 'step("stopSelf")', 'step("isRunning")'].map(k => td.indexOf(k));
  assert(order.every((v, i) => v >= 0 && (i === 0 || v > order[i - 1])), 'tearDown step order');
  for (const k of ['foreground', 'stopSelf', 'isRunning']) assert(td.substring(td.indexOf('t.step("' + k + '")')).split('t.step("')[1] !== undefined && td.includes('t.step("' + k + '"){if(StartRace.tearDownMayFinish(gen,startGen.get()))'), k + ' guarded by the generation');
  assert(homeF.includes('}elseif(isRunning){'), 'the big button stops when isRunning, else starts');
  const stopB = svcF.substring(svcF.indexOf('Log.i(TAG,"stoprequestedviaintent")'), svcF.indexOf('if(StartPolicy.kind(intent?.action)==StartPolicy.Kind.REFRESH)'));
  assert(stopB.indexOf('stopRequested=true') < stopB.indexOf('Watchdog.disarm(this)') && stopB.indexOf('Watchdog.disarm(this)') < stopB.indexOf('tearDown(stopStartId=startId)') && stopB.includes('stopSelf(startId)'), 'Stop: flag, disarm, tearDown, stopSelf(id)');
  const rc = svcF.substring(svcF.indexOf('privatefunrecoverAfterCrash('), svcF.indexOf('overridefunonStartCommand('));
  assert(rc.indexOf('notifyStoppedIfUnexpected(ep=ep)') < rc.indexOf('tearDown(onlyRun=ep)'), 'recover: notice first, then tearDown(onlyRun)');
  assert(wdF.includes('putBoolean(KEY,false)'), 'disarm clears the armed key');
});
T('source pin: the generation that guards the late steps of a tearDown must be shared by every instance, like isRunning', () =>
  assert(genIsStatic, 'startGen is a field of the instance: a tearDown thread of a destroyed instance still sees its own generation unchanged and sets the shared isRunning to false over the next instance'));

// ---- model
function World() { return { armed: false, alarm: false, svc: null, q: [], latest: 0, isRunning: false, consent: true, ok: true, rec: null, gen: 0, swallowed: 0, lastTap: null }; }
const newInst = () => ({ up: false, stopRequested: false, gateDone: false, gen: 0, epoch: 0, lastStartId: 0, fg: false });
const curGen = (w, i) => genIsStatic ? w.gen : i.gen;
function stopSelf(w, inst, id) { if (w.svc !== inst) return; if (id == null) { w.svc = null; w.q = []; } else if (id === w.latest) w.svc = null; }
function tearDown(w, inst, stopId) {   // main-thread caller, whole
  if (inst.gateDone) return; inst.gateDone = true; inst.epoch++; const g0 = curGen(w, inst);
  inst.up = false; if (g0 === curGen(w, inst)) { inst.fg = false; stopSelf(w, inst, stopId != null ? stopId : (inst.lastStartId || null)); w.isRunning = false; }
}
function enqueue(w, kind) { const id = ++w.latest; w.q.push({ kind, id }); }
function tap(w) { w.lastTap = w.isRunning ? 'stop' : 'start'; enqueue(w, w.lastTap); }
function deliver(w) {
  const it = w.q.shift(); if (!w.svc) w.svc = newInst(); const s = w.svc; s.lastStartId = it.id;
  if (it.kind === 'stop') { s.stopRequested = true; w.armed = false; w.alarm = false; tearDown(w, s, it.id); s.fg = false; stopSelf(w, s, it.id); return; }
  const wd = it.kind === 'wd', sticky = it.kind === 'sticky';
  if (!s.up && ((wd && !w.armed) || (sticky && !w.armed))) { s.fg = true; tearDown(w, s, it.id); s.fg = false; stopSelf(w, s, it.id); return; }
  s.stopRequested = false;
  if (s.up) { if (w.rec && s.gateDone) w.swallowed++; return; }
  s.gateDone = false; if (genIsStatic) w.gen++; else s.gen++;
  s.fg = true;
  if (!w.consent) { w.armed = false; w.alarm = false; tearDown(w, s, null); return; }
  if (!w.ok) { tearDown(w, s, null); return; }
  s.up = true; w.isRunning = true; w.armed = true; w.alarm = true;
}
function revoke(w) { const s = w.svc; if (!s) return; w.armed = false; w.alarm = false; s.stopRequested = true; tearDown(w, s, null); }
function crash(w) { const s = w.svc; if (!s || !s.up || s.stopRequested || w.rec) return; w.rec = { inst: s, ep: s.epoch, step: 0, g0: 0 }; }
function recStep(w) {
  const r = w.rec, s = r.inst;
  const abort = () => { w.rec = null; };
  switch (r.step) {
    case 0: if (s.epoch !== r.ep) return abort(); if (w.armed) w.alarm = true; s.stopRequested = true; break;
    case 1: if (s.epoch !== r.ep || s.gateDone) return abort(); s.gateDone = true; s.epoch++; r.g0 = curGen(w, s); break;
    case 2: s.up = false; break;
    case 3: break;                                                   // tunThread.join(500): a scheduling point
    case 4: if (r.g0 === curGen(w, s)) s.fg = false; break;
    case 5: if (r.g0 === curGen(w, s)) stopSelf(w, s, s.lastStartId || null); break;
    case 6: if (r.g0 === curGen(w, s)) w.isRunning = false; return abort();
  }
  r.step++;
}
const drain = w => { for (let i = 0; i < 100 && (w.q.length || w.rec); i++) { if (w.rec && (!w.q.length || i % 2)) recStep(w); else deliver(w); } };

T('crash, Stop and a new Start (alert tap, Setup, Always-on: not label gated) while the recover thread is still in its join: the new run must not be shown as stopped', () => {
  const w = World(); w.q = []; enqueue(w, 'start'); deliver(w); assert(w.isRunning && w.svc.up);
  crash(w); recStep(w); recStep(w); recStep(w); recStep(w);   // steps 0..3 done: tun fd closed, in the join
  tap(w); assert.strictEqual(w.lastTap, 'stop', 'isRunning is still true: the button says Stop'); deliver(w);   // Stop handled by the service: gate spent, stopSelf(id)
  assert.strictEqual(w.svc, null, 'the instance is gone');
  tap(w); assert.strictEqual(w.lastTap, 'stop', 'the Stop did not end the recover thread, so isRunning is still true: the BUTTON cannot start a run in this window'); w.q.pop(); w.latest--;
  enqueue(w, 'start'); deliver(w);                                    // a start that does not read the button (tap on the stopped alert, Setup, Always-on): a new instance opens a new run
  assert(w.svc.up && w.isRunning);
  drain(w);                                                           // the old thread finishes its late steps
  assert(w.svc && w.svc.up, 'the new run is still up');
  assert.strictEqual(w.isRunning, true, 'isRunning flipped to false by the old instance while the new run is up: Home would show Start over a running filter');
});
T('after a Stop with nothing after it, everything is off and disarmed', () => {
  const w = World(); enqueue(w, 'start'); deliver(w); tap(w); drain(w);
  assert(!w.armed && !w.alarm && w.svc === null && !w.isRunning);
});
T('a revoke arrives between two queued starts: the second one is not lost and says why it cannot run', () => {
  const w = World(); enqueue(w, 'start'); deliver(w); enqueue(w, 'start'); revoke(w); w.consent = false; assert(w.svc, 'the queued start keeps the service alive (numbered stopSelf)');
  drain(w); assert(!w.armed && !w.isRunning && w.svc === null);
});
T('random: isRunning follows the real tunnel, nothing stays alive without one, a final Stop is final', () => {
  for (let seed = 1; seed <= 600; seed++) {
    let x = seed * 2654435761 >>> 0; const rnd = n => { x = (x * 1664525 + 1013904223) >>> 0; return x % n; };
    const w = World(); const log = [];
    for (let step = 0; step < 120; step++) {
      const e = rnd(10); log.push(e);
      if (e <= 2) tap(w); else if (e === 3) { if (w.q.length) deliver(w); } else if (e === 4) { if (w.rec) recStep(w); } else if (e === 5) crash(w);
      else if (e === 6) { if (w.armed && w.alarm) { w.alarm = false; enqueue(w, 'wd'); } } else if (e === 7) revoke(w); else if (e === 8) w.ok = !w.ok; else w.consent = rnd(4) !== 0;
      if (w.q.length > 6) deliver(w);
    }
    drain(w); const c = 'seed ' + seed + ' ' + log.join('');
    const up = !!(w.svc && w.svc.up);
    assert.strictEqual(w.isRunning, up, 'isRunning vs tunnel ' + c);
    assert(w.svc === null || w.svc.up, 'service alive without a tunnel ' + c);
    if (up) assert(w.armed, 'a running filter is armed ' + c);
  }
});
console.log(fail ? 'FAIL ' + fail + ' of ' + ran : 'ALL GREEN (' + ran + ' checks)');
process.exitCode = fail ? 1 : 0;
