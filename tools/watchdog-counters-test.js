// watchdog-counters: model of the persistent CA-failure and no-browser counters (Watchdog.bumpCaFail, Watchdog.bumpNoBrowser, CaFailPolicy,
// NoBrowserCount, StartGate.disarmsOnMissingBrowser) under random sequences of ticks, user starts, boots, Always-on starts, Stops, process kills,
// reboots and clock jumps. The model is a transcription; the source pins at the top fail when the Kotlin drifts from it. Read from the code, not run on a device.
'use strict';
const assert = require('assert'), fs = require('fs'), path = require('path');
const V = path.join(__dirname, '..', 'app/src/main/java/com/ytfocus/app/vpn');
const gate = fs.readFileSync(path.join(V, 'StartGate.kt'), 'utf8'), wdSrc = fs.readFileSync(path.join(V, 'Watchdog.kt'), 'utf8'), svc = fs.readFileSync(path.join(V, 'YtVpnService.kt'), 'utf8');
const flat = s => s.replace(/\s+/g, '');
let fail = 0, ran = 0;
const T = (name, f) => { ran++; try { f(); } catch (e) { fail++; console.log('FAIL', name, '-', e.message.split('\n')[0]); } };

const MAX_RETRIES = +/MAX_RETRIES = (\d+)/.exec(gate)[1];
const MIN_GAP = +/MIN_GAP_MS = ([\d_]+)L/.exec(gate)[1].replace(/_/g, '');
const NB_MAX = +/BROWSER_MISSING_MAX = (\d+)/.exec(gate)[1];
const reanchors = flat(gate).includes('funshouldStore(prev:Int,newCount:Int,last:Long,nowMs:Long):Boolean=newCount!=prev||nowMs<last');

T('source pins: constants and shapes the model relies on', () => {
  assert.strictEqual(MAX_RETRIES, 6); assert.strictEqual(MIN_GAP, 300000); assert.strictEqual(NB_MAX, 2);
  const g = flat(gate), w = flat(wdSrc), s = flat(svc);
  assert(g.includes('Decision(disarm=n>MAX_RETRIES,alert=n==MAX_RETRIES+1)'), 'CaFailPolicy shape');
  assert(g.includes('if(!countable)Decision(disarm=false,alert=false)'), 'a non-watchdog failure never counts');
  assert(g.includes('!(fromWatchdog||fromBoot||systemStart)||missingInARow>=BROWSER_MISSING_MAX'), 'disarmsOnMissingBrowser shape');
  const arm = w.substring(w.indexOf('funarm('), w.indexOf('fundisarm('));
  for (const k of ['putInt(CAFAIL,0)', 'putInt(NOBROWSER,0)', 'putLong(NOBROWSER_AT,0L)', 'putBoolean(CA_ALERTED,false)']) assert(arm.includes(k), 'arm resets ' + k);
  const dis = w.substring(w.indexOf('fundisarm('), w.indexOf('internalfunschedule('));
  for (const k of ['CAFAIL', 'NOBROWSER', 'CA_ALERTED']) assert(!dis.includes(k), 'disarm leaves ' + k + ' alone');
  for (const fn of ['funbumpNoBrowser(', 'funbumpCaFail(']) { const b = w.substring(w.indexOf(fn), w.indexOf(fn) + 420); assert(b.includes('.commit()') && !b.includes('.apply()'), fn + ' commits synchronously'); }
  assert(s.includes('valn=if(fromWatchdog)Watchdog.bumpCaFail(this)else0'), 'only a watchdog start counts a CA failure');
  assert(s.includes('valnoBrowserN=if(fromWatchdog||fromBoot||startedBySystem)Watchdog.bumpNoBrowser(this)else0'), 'user start does not count no-browser');
  assert(s.indexOf('valproxyOk=ensureProxy()') < s.indexOf('valnoBrowserN='), 'CA is checked before the browser');
});
T('source pins: a clock set back is not counted (kept) but re-anchors the stored time, so the count cannot freeze', () => {
  assert(flat(gate).includes('if(lastCountedAtMs==null||nowMs-lastCountedAtMs>=MIN_GAP_MS)prev+1elseprev'), 'next() still does not count a clock that went back');
  assert(reanchors, 'NoBrowserCount.shouldStore must also store when nowMs < last: today only a changed count is stored, so a clock set back leaves the anchor in the future for good');
  const b = flat(wdSrc); const i = b.indexOf('funbumpNoBrowser('); assert(b.substring(i, i + 520).includes('NoBrowserCount.shouldStore(prev,n,last,nowMs)'), 'bumpNoBrowser decides the write through shouldStore');
});

// ---- model
const nbNext = (prev, last, now) => (last === null || now - last >= MIN_GAP) ? prev + 1 : prev;
const shouldStore = (prev, n, last, now) => n !== prev || (reanchors && now < last);
const caDecision = (n, countable) => countable ? { disarm: n > MAX_RETRIES, alert: n === MAX_RETRIES + 1 } : { disarm: false, alert: false };
const disarmsNb = (wd, n, boot, sys) => !(wd || boot || sys) || n >= NB_MAX;
function World() { return { p: { armed: false, cafail: 0, nb: 0, nbAt: 0, caAlerted: false }, up: false, now: 1e12, ca: true, browser: true, alerts: 0, alertsThisEpisode: 0 }; }
function arm(w) { w.p.armed = true; w.p.cafail = 0; w.p.nb = 0; w.p.nbAt = 0; w.p.caAlerted = false; w.alertsThisEpisode = 0; }
function disarm(w) { w.p.armed = false; }
// origin: 'user' | 'wd' | 'boot' | 'aon' | 'sticky'
function start(w, o) {
  const wd = o === 'wd', boot = o === 'boot', sys = o !== 'user';
  if (wd && !w.p.armed) return 'refused'; if (o === 'sticky' && !w.p.armed) return 'refused';
  if (w.up) return 'nothing';
  if (!w.ca) {
    const n = wd ? ++w.p.cafail : 0; const d = caDecision(n, wd);
    if (d.disarm) disarm(w);
    if (d.alert && !w.p.caAlerted) { w.p.caAlerted = true; w.alerts++; w.alertsThisEpisode++; }
    return 'ca';
  }
  if (!w.browser) {
    let n = 0;
    if (wd || boot || sys) { const prev = w.p.nb; n = nbNext(prev, prev === 0 ? null : w.p.nbAt, w.now); if (shouldStore(prev, n, w.p.nbAt, w.now)) { w.p.nb = n; w.p.nbAt = w.now; } }
    if (disarmsNb(wd, n, boot, sys)) disarm(w);
    return 'nobrowser';
  }
  arm(w); w.up = true; return 'ok';
}
const tick = w => { if (w.p.armed) start(w, 'wd'); };

T('a user Start never counts a CA failure and never disarms for it', () => {
  const w = World(); w.ca = false; arm(w); for (let i = 0; i < 20; i++) start(w, 'user');
  assert.strictEqual(w.p.cafail, 0); assert(w.p.armed);
});
T('the seventh watchdog CA failure disarms and alerts once; a fixed CA and a user Start begin a new episode', () => {
  const w = World(); w.ca = false; arm(w);
  for (let i = 1; i <= MAX_RETRIES; i++) { tick(w); assert(w.p.armed, 'still armed after failure ' + i); assert.strictEqual(w.alerts, 0); }
  tick(w); assert(!w.p.armed); assert.strictEqual(w.alerts, 1);
  for (let i = 0; i < 5; i++) tick(w);   // disarmed: the watchdog does nothing, so no second alert
  assert.strictEqual(w.alerts, 1);
  w.ca = true; assert.strictEqual(start(w, 'user'), 'ok'); assert.strictEqual(w.p.cafail, 0); assert(!w.p.caAlerted);
  w.up = false; w.ca = false; for (let i = 0; i <= MAX_RETRIES; i++) tick(w); assert.strictEqual(w.alerts, 2, 'the next episode alerts again');
});
T('a user Start with no browser disarms at once; a boot miss and a tick a minute later are one miss', () => {
  let w = World(); w.browser = false; arm(w); start(w, 'user'); assert(!w.p.armed);
  w = World(); w.browser = false; arm(w); start(w, 'boot'); assert(w.p.armed); assert.strictEqual(w.p.nb, 1);
  w.now += 60000; tick(w); assert(w.p.armed, 'Chrome mid-update: still armed'); assert.strictEqual(w.p.nb, 1);
  w.browser = true; tick(w); assert(w.p.armed && w.up && w.p.nb === 0, 'the browser came back: the count is reset');
});
T('a browser missing for good ends disarmed within 12 one-minute ticks, even if the clock is set back after the first miss', () => {
  for (const jump of [0, -86400000, -1, 3600000]) {
    const w = World(); w.browser = false; arm(w); start(w, 'boot'); w.now += jump;
    for (let i = 0; i < 12 && w.p.armed; i++) { w.now += 60000; tick(w); }
    assert(!w.p.armed, 'still armed after 12 ticks with clock jump ' + jump + ' (nb=' + w.p.nb + ')');
  }
});
T('a process kill or a reboot keeps the counters: they live in committed prefs', () => {
  const w = World(); w.ca = false; arm(w); for (let i = 0; i < 3; i++) tick(w); const before = JSON.stringify(w.p);
  w.up = false; assert.strictEqual(JSON.stringify(w.p), before); tick(w); assert.strictEqual(w.p.cafail, 4);
});
T('random sequences keep the counter invariants', () => {
  for (let seed = 1; seed <= 400; seed++) {
    let x = seed * 2654435761 >>> 0; const rnd = n => { x = (x * 1664525 + 1013904223) >>> 0; return x % n; };
    const w = World(); const log = [];
    for (let step = 0; step < 250; step++) {
      const e = rnd(12); log.push(e);
      if (e === 0) start(w, 'user'); else if (e === 1) start(w, 'boot'); else if (e === 2) start(w, 'aon'); else if (e === 3) start(w, 'sticky');
      else if (e <= 5) tick(w);
      else if (e === 6) { w.p.armed = false; w.up = false; }              // user Stop
      else if (e === 7) w.up = false;                                      // kill or crash
      else if (e === 8) w.now += rnd(2) ? 60000 : 400000;
      else if (e === 9) w.now += (rnd(2) ? 1 : -1) * rnd(100000000);       // clock jump
      else if (e === 10) w.ca = !w.ca; else w.browser = !w.browser;
      const c = 'seed ' + seed + ' ' + log.join(',');
      assert(w.p.cafail <= MAX_RETRIES + 1, 'cafail bound ' + c);
      assert(w.p.cafail <= MAX_RETRIES || !w.p.armed || w.up, 'past the limit the watchdog is off ' + c);
      assert(w.alertsThisEpisode <= 1, 'one CA alert per episode ' + c);
      if (w.p.armed) assert(w.p.nb < NB_MAX, 'armed with a no-browser count at the limit ' + c);
      if (w.up && w.p.armed && w.ca && w.browser && w.p.cafail !== 0 && w.p.nb !== 0) assert.fail('counters not reset by a successful start ' + c);
    }
  }
});
console.log(fail ? 'FAIL ' + fail + ' of ' + ran : 'ALL GREEN (' + ran + ' checks)');
process.exitCode = fail ? 1 : 0;
