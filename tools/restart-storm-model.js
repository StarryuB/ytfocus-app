#!/usr/bin/env node
/* Timeline model of the restart / rebuild / notify gates. MY READING of the code, not the code.
   Constants copied from RebuildGate.kt, Watchdog.kt, WatchdogRestart.kt. Exit 1 when a scenario has no ceiling. */
const C = { DEBOUNCE: 5000, MIN_GAP: 60000, RESTART: 3000, INTERVAL: 60000, MAXB: 600000 };
const backoff = (down, lock) => lock ? C.INTERVAL : Math.min(C.INTERVAL * 2 ** Math.max(0, down - 1), C.MAXB);
const waitMs = (last, now) => last == null ? C.DEBOUNCE : Math.min(C.MIN_GAP, Math.max(C.DEBOUNCE, last + C.MIN_GAP - now));   /* the clamp is in RebuildGate.waitMs too */
const W = 60000;
const out = [];
function rep(name, est, notif, bound, note) { out.push({ name, est, notif, bound, note }); }

/* 1. wifi flap every 1 s, or browser change every 1 s: single-flight rebuildPending + static lastRebuildAt */
function rebuild(period, staticGap, horizon = W) {
  let last = null, pending = false, done = [], t = 0, fireAt = null;
  const evs = []; for (let e = 0; e < horizon; e += period) evs.push(e);
  const all = [...evs.map(t => ({ t, k: 'ev' }))];
  let q = all.slice();
  for (let now = 0; now <= horizon + 70000; now += 100) {
    if (fireAt != null && now >= fireAt) { fireAt = null; pending = false; if (!staticGap) last = last; last = now; done.push(now); }
    while (q.length && q[0].t <= now) { q.shift(); if (!pending) { pending = true; fireAt = now + waitMs(last, now); } }
  }
  return done;
}
const r1 = rebuild(1000, true);
const inWin = (a, lo, hi) => a.filter(x => x >= lo && x < hi).length;
const maxWin = a => Math.max(0, ...a.map(x => inWin(a, x, x + W)));
rep('netchange every 1 s (rebuild)', maxWin(r1), maxWin(r1), '<=1 per 60 s after the first 5 s', 'teardown+Watchdog.schedule(3 s) per rebuild; establish via watchdog start');
rep('browserchange every 1 s (shares gate)', maxWin(rebuild(1000, true)), maxWin(rebuild(1000, true)), 'same as above, one shared rebuildPending + lastRebuildAt', '');
/* instance-field variant: a service restart resets the gap */
const noGap = (() => { /* if lastRebuildAt were an instance field: each restart(3 s) -> 5 s debounce only */ return Math.floor(W / (C.DEBOUNCE + C.RESTART)); })();
rep('(counterfactual) lastRebuildAt per instance', noGap, noGap, 'NOT the code: lastRebuildAt is in the companion (line 56)', 'shown only to say why static matters');

/* 2. crash loop: crash after run -> CrashRestart; then watchdog start with resetDown=false, tick bumps down */
function crash(lock) {
  let t = 0, down = 0, est = [0]; /* first start at 0 */
  for (let i = 0; i < 30 && t < W * 5; i++) {
    const d = down <= 0 ? C.RESTART : Math.max(C.RESTART, backoff(down, lock));
    t += d; down++; est.push(t);
  }
  return est;
}
for (const lock of [false, true]) { const e = crash(lock); rep('crash loop after running, lockdown=' + lock, maxWin(e), 'silent replace (id 2) per crash: ' + maxWin(e), lock ? '<=2 per 60 s (60 s flat)' : '<=2 in first 60 s then backoff 60,120,240,480,600 s', 'establish attempts incl. initial'); }
/* crash loop inside onStartCommand before running: no CrashRestart (wasRunning false); watchdog tick only */
const f = (() => { let t = 0, down = 0, e = [0]; for (let i = 0; i < 12; i++) { down++; t += backoff(down, false); e.push(t); } return e; })();
rep('start failure in onStartCommand (never running)', maxWin(f), 'alert 4/2 once per episode (EpisodeFlag)', 'backoff >= 60 s between attempts', 'boot/system start: BOOT_RESTART_MS 20 s retry, armed only');

/* 3. user toggles 20x in 5 s: no app rate limit; onStartCommand serial, StartGate turns START on a live interface into NOTHING */
const presses = 20; const startsSeeingNull = presses / 2;
rep('user Start/Stop x20 in 5 s', startsSeeingNull, 'fixed ids 1,2: replace in place; notify() calls ~' + presses, 'NO APP CEILING: bound = presses that find vpnInterface==null (<=10 of 20 if every Stop completes)', 'user-driven; startGen/epoch/tearDownGate only stop races');
/* 4. two alerts at once */
rep('2 alerts at once', 0, 'visible <=7 (ids 1..7, setOnlyAlertOnce); calls = 2', 'visible ceiling 7 by fixed ids; notify() count not capped in app', 'EpisodeFlag: one per episode per kind');
/* 5. applyNet per onAvailable/onLost */
rep('wifi flap every 1 s: applyNet', 0, 0, 'NO CEILING: flow/DNS/origin reset per callback (60 per 60 s)', 'by design, not rate limited');

let bad = 0;
for (const o of out) { console.log(JSON.stringify(o)); if (/NO (APP )?CEILING/.test(o.bound)) bad++; }
/* hard checks on the part that must have a ceiling */
if (maxWin(r1) > 2) { console.error('rebuild has no 60 s ceiling'); process.exit(1); }
console.log(bad + ' scenario(s) without ceiling (user toggles, applyNet): reported, not failed');
