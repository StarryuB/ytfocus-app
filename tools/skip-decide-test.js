'use strict';
// The Shorts skip flow decides, over and over, whether to keep trying to leave
// a blocked Short, escalate, or give up. Those decisions are pure arithmetic on
// elapsed time and a little state, but they only run on a real /shorts/ page
// with keywords that match, and only after real time has passed - so no saved
// capture can reach them and nothing in the suite covered them.
//
// skipDecide() is that decision, pulled out of skipBlockedShort() with the
// clock passed in, so it can be driven here directly. The side effects (the
// media listeners, the ytf-skipping class, the Next click, the timers) stay in
// skipBlockedShort(), which this file does not exercise.
//
// The thresholds are read out of injection.js too, not copied: a change to
// SKIP_ESCALATE_MS, SKIP_SAFETY_MS, SKIP_SETTLE_MS or SKIP_WAIT_BTN has to be
// deliberate and has to show up as a failing line here.
const fs = require('fs');
const path = require('path');

const SRC = path.join(__dirname, '..', 'app', 'src', 'main', 'assets', 'injection.js');
const src = fs.readFileSync(SRC, 'utf8');

function fnSlice(marker) {
  const i = src.indexOf(marker);
  if (i < 0) return null;
  const j = src.indexOf('\n  }\n', i);
  if (j < 0) return null;
  return src.slice(i, j + 4);
}
function constLine(re, name) {
  const m = src.match(re);
  if (!m) {
    console.error('FAIL: could not find ' + name + ' in injection.js - the source moved, fix this test');
    process.exit(2);
  }
  return m[0];
}

const fnSrc = fnSlice('  function skipDecide(');
if (!fnSrc) {
  console.error('FAIL: skipDecide() is not in injection.js - either it was removed or it was inlined again');
  process.exit(2);
}
const cWait = constLine(/^  var SKIP_WAIT_BTN = [^\n]*$/m, 'SKIP_WAIT_BTN');
const cSettle = constLine(/^  var SKIP_SETTLE_MS = [^\n]*$/m, 'SKIP_SETTLE_MS');
const cEsc = constLine(/^  var SKIP_ESCALATE_MS = [^\n]*$/m, 'SKIP_ESCALATE_MS');

const skipDecide = new Function(cWait + '\n' + cSettle + '\n' + cEsc + '\n' + fnSrc + '\n return skipDecide;')();

let fails = 0;
function eq(what, got, want) {
  if (got !== want) { console.error('FAIL ' + what + ': got ' + JSON.stringify(got) + ' want ' + JSON.stringify(want)); fails++; }
  else console.log('ok   ' + what);
}

// the thresholds themselves
eq('SKIP_ESCALATE_MS is 600', /=\s*600\b/.test(cEsc), true);
eq('SKIP_SETTLE_MS is 600 and SKIP_SAFETY_MS is 15000', /=\s*600,\s*SKIP_SAFETY_MS\s*=\s*15000\b/.test(cSettle), true);
eq('SKIP_WAIT_BTN is 1500', /=\s*1500\b/.test(cWait), true);

const P = '/shorts/abcdefghijk';
function st(over) {
  return Object.assign({
    path: P, t: 1000, gaveUp: '', waitPath: '', waitT: 0, sigT: 1000,
    navInFlight: false, mediaStalled: false, waitTimer: 0, escalated: 0
  }, over || {});
}

// inside the settle window nothing has happened yet: look again, do not escalate
eq('settling (age 200) waits', skipDecide(st(), P, 1200, true, false), 'recheck');
// sigT unset falls back to t, so the settle window still holds
eq('settle window uses t when sigT is 0', skipDecide(st({ sigT: 0 }), P, 1200, true, false), 'recheck');
// exactly at the escalate threshold, escalate - and escalate wins over "busy"
eq('age 600 escalates even while media is busy', skipDecide(st(), P, 1600, true, true), 'escalate');
// one millisecond earlier it does not escalate (settle window is over here,
// so this isolates the escalate threshold from the settle one)
eq('age 599 does not escalate', skipDecide(st({ sigT: -9000 }), P, 1599, true, false), 'giveup');
// two escalations is the cap: after that, give up instead of looping
eq('after two escalations it gives up', skipDecide(st({ escalated: 2, sigT: -9000 }), P, 1700, true, false), 'giveup');
// the safety cutoff ends the flow even while still busy
eq('past SKIP_SAFETY_MS a busy page still gives up', skipDecide(st({ navInFlight: true, sigT: -9000 }), P, 1000 + 15000, true, false), 'giveup');
// no Next button yet: start waiting, then retry, then give up
eq('no Next button starts the wait', skipDecide(st({ path: '', waitPath: '' }), P, 1000, false, false), 'wait-start');
eq('still waiting 1499 ms later retries', skipDecide(st({ path: '', waitPath: P, waitT: 1000 }), P, 2499, false, false), 'wait-retry');
eq('no Next button after 1500 ms gives up', skipDecide(st({ path: '', waitPath: P, waitT: 1000 }), P, 2500, false, false), 'giveup');
// a button and a new path: start skipping
eq('Next button on a new path starts', skipDecide(st({ path: '', waitPath: '' }), P, 1000, true, false), 'start');
// a path already given up on is left alone
eq('a given-up path is left alone', skipDecide(st({ path: '', gaveUp: P }), P, 5000, true, true), 'stop');


// --- skipWatchMedia(): the media-event wiring -------------------------------
// Reached only through a real <video> on a blocked Shorts page, so the function
// is read out of the source and given a fake element and a fake state. What is
// worth pinning is the asymmetry between its two handlers: a "still loading"
// event only means something while a skip is running, while a "playing" event
// always clears the flag.
const mediaSrc = fnSlice('  function skipWatchMedia(');
if (!mediaSrc) {
  console.error('FAIL: skipWatchMedia() is not in injection.js');
  process.exit(2);
}
let stillLoading = 0;
const mst = { path: '', waitPath: '', mediaStalled: false };
const vids = [];
const fakeDoc = {
  querySelector(sel) {
    if (sel !== 'video') return null;
    if (!vids.length) vids.push({ _ytfSkipWatched: 0, listeners: {}, addEventListener(ev, fn) { (this.listeners[ev] = this.listeners[ev] || []).push(fn); } });
    return vids[0];
  }
};
const skipWatchMedia = new Function('document', 'skipState', 'skipStillLoading',
  mediaSrc + '\n return skipWatchMedia;')(fakeDoc, mst, function () { stillLoading++; });
skipWatchMedia();
const v = vids[0];
const fire = (ev) => (v.listeners[ev] || []).forEach((f) => f());
eq('skipWatchMedia wires 11 media events', Object.keys(v.listeners).length, 11);
eq('and marks the video so it is not wired twice', v._ytfSkipWatched, 1);
skipWatchMedia();
eq('a second call adds no listeners', Object.keys(v.listeners).reduce((n, k) => n + v.listeners[k].length, 0), 11);
fire('waiting');
eq('a stall event with no skip running changes nothing', mst.mediaStalled, false);
eq('and does not recheck', stillLoading, 0);
mst.path = P;
fire('waiting');
eq('a stall event during a skip sets the flag', mst.mediaStalled, true);
eq('and asks for a recheck', stillLoading, 1);
fire('playing');
eq('playing clears the flag', mst.mediaStalled, false);
fire('error');
eq('an error clears the flag too', mst.mediaStalled, false);
mst.path = ''; mst.mediaStalled = true;
fire('playing');
eq('playing clears the flag even with no skip running', mst.mediaStalled, false);

if (fails) { console.error('skip-decide-test: ' + fails + ' failing'); process.exit(1); }
console.log('skip-decide-test: all green');
