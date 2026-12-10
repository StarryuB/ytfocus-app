'use strict';
/* RC14 (2026-12-10, real device, portrait f1.0, 720x1280): the topic Tu khoa box scrolls above the keyboard when the page
   is opened and the box is tapped directly, but NOT when the keyboard is first opened on the Ten box, hidden with BACK,
   and then the Tu khoa box is tapped: that box ends up under the keyboard with its caret out of sight. Same build, same
   box, two entry paths, two results.
   RC15 (same rig, tip 8b4e2f07) measured the same pixels again: the effect did re-run and did scroll, but it stopped with
   the box 54 px under the keyboard, so the request was consumed against a viewport that was still growing.
   The mechanism these pins guard: a LaunchedEffect restarts exactly when one of its keys changes. The effect keys on the
   ime inset, but the page frame pads with safeDrawing (Page.kt safeDrawingPadding), so the last step of the keyboard
   animation changes the padding without changing the key: no further request, and the box stays where an early request
   left it. The key list is the fix, so the key list is what this pin checks, plus a probe that prints the numbers the next
   device run needs (ime, safeDrawing bottom, frame bottom, box bottom) so the mechanism can be measured, not inferred.
   Model-only: source pins plus a model of the effect's restart rule. No device and no IME run here; the device numbers
   live in the rig runs (RC12, RC13, RC14, RC15). */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const tu = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'), 'utf8');
const field = tu.slice(tu.indexOf('private fun Field('), tu.indexOf('/** Typing mistakes'));
const start = field.indexOf('LaunchedEffect(imePx');
const end = field.indexOf('LaunchedEffect(Unit)');
const block = start >= 0 && end > start ? field.slice(start, end) : '';
const head = block.slice(0, block.indexOf('{'));
const keys = head.replace(/^LaunchedEffect\(/, '').replace(/\)\s*$/, '').split(',').map(s => s.trim()).filter(Boolean);
const guard = /if \(!focusedNow\) return@LaunchedEffect/.test(block);

/* the state the effect reads, with the values a phone has: no keyboard, no focus, a laid out box, no padded inset yet */
const fresh = () => ({ focusedNow: false, imePx: 0, fieldSize: 100, safeBottomPx: 0 });
const focusOn = s => { s.focusedNow = true; };
const imeUp = s => { s.imePx = 300; };
const imeDown = s => { s.imePx = 0; };
const resized = s => { s.fieldSize = 200; };
const padMid = s => { s.safeBottomPx = 574; };      /* the frame's padded bottom mid animation (RC15 numbers) */
const padFinal = s => { s.safeBottomPx = 628; };    /* the same padding once the keyboard is fully up */

/* one effect run: it asks for a scroll only when it is allowed to reach the request, and the request only counts when the
   box has focus and the keyboard is really up, which is the state the user needs */
function runOnce(s, log) {
  const blocked = guard && !s.focusedNow;
  if (blocked) return;
  log.requests += 1;
  if (s.focusedNow && s.imePx > 0) { log.good += 1; log.marks.push({ focusedNow: s.focusedNow, imePx: s.imePx, safeBottomPx: s.safeBottomPx }); }
}
function simulate(keyList, events) {
  const s = fresh();
  const log = { requests: 0, good: 0, marks: [] };
  const read = () => JSON.stringify(keyList.map(k => (k in s ? s[k] : null)));
  let seen = read();
  runOnce(s, log);                                /* the first composition runs it once */
  for (const ev of events) {
    ev(s);
    const now = read();
    if (now !== seen) { seen = now; runOnce(s, log); }
  }
  return log;
}

let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };

T('the re-scroll effect is still there, still guarded by focus, and still asks for the box itself', () => {
  assert.ok(block.length > 0, 'no LaunchedEffect(imePx...) block in Field');
  assert.ok(guard, 'the focus guard changed shape: this pin models `if (!focusedNow) return@LaunchedEffect`');
  assert.ok(/bring\.bringIntoView\(\)/.test(block), 'the effect no longer asks to bring the box into view');
});

T('the re-scroll effect keys on the focus state as well as the keyboard inset and the box size, so a focus change restarts it', () => {
  assert.ok(keys.includes('imePx'), 'the effect no longer keys on the keyboard inset: ' + JSON.stringify(keys));
  assert.ok(keys.includes('fieldSize'), 'the effect no longer keys on the box size: ' + JSON.stringify(keys));
  assert.ok(keys.includes('focusedNow'), 'the effect does not key on focusedNow, so focus arriving without an inset change never re-runs it: ' + JSON.stringify(keys));
});

T('the re-scroll effect keys on the inset the frame actually pads with (safeDrawing), so the last step of the keyboard animation re-runs it', () => {
  assert.ok(/WindowInsets\.safeDrawing\.getBottom\(boxDensity\)/.test(field), 'Field does not read the safeDrawing inset');
  assert.ok(keys.includes('safeBottomPx'), 'the effect keys on the ime inset only, so a padding step that does not move the ime inset never re-runs it: ' + JSON.stringify(keys));
  const page = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui/Page.kt'), 'utf8');
  assert.ok(/safeDrawingPadding\(\)/.test(page), 'the page frame no longer pads with safeDrawing, so this pin guards nothing');
});

T('model: focus first, then the keyboard (the path RC14 measured PASS) issues a scroll once both are true', () => {
  const log = simulate(keys, [focusOn, imeUp]);
  assert.ok(log.good >= 1, 'no scroll request while focused with the keyboard up (requests=' + log.requests + ')');
});

T('model: the keyboard first, then focus (the RC14 path that failed: BACK hides the keyboard, then the Tu khoa box is tapped) issues a scroll once both are true', () => {
  const log = simulate(keys, [imeUp, focusOn]);
  assert.ok(log.good >= 1, 'no scroll request while focused with the keyboard up (requests=' + log.requests + '): the inset landed before the focus and nothing changed afterwards');
});

T('model: keyboard already open and focus moving to another box (no inset change at all) issues a scroll', () => {
  const seq = simulate(keys, [imeUp, imeUp, focusOn]);
  assert.ok(seq.good >= 1, 'no scroll request for a box that takes focus while the keyboard is already up');
});

T('model: the padding growing after focus and ime are already final issues one more scroll (RC15: the box stopped 54 px under the keyboard)', () => {
  const log = simulate(keys, [imeUp, focusOn, padMid, padFinal]);
  assert.ok(log.good >= 2, 'the last padding step issued no request (requests=' + log.requests + ')');
  const last = log.marks[log.marks.length - 1];
  assert.strictEqual(last.safeBottomPx, 628, 'the last request was issued while the padded inset was still ' + last.safeBottomPx + ', not 628');
});

T('model: a box that never takes focus is never scrolled, and the keyboard closing changes nothing for it', () => {
  const log = simulate(keys, [imeUp, resized, imeDown, padMid, padFinal]);
  assert.strictEqual(log.good, 0, 'a box without focus asked to be scrolled');
});

T('each request logs the four numbers the next device run needs, on a debuggable build only (Dbg)', () => {
  assert.ok(/Dbg\.i\("ytf-ime"/.test(block), 'no request probe in the effect');
  for (const k of ['req=', 'ime=', 'safeBottom=', 'frameBottom=', 'boxBottom=']) assert.ok(block.includes(k), 'the probe does not log ' + k);
});

const focusFollows = /focusedNow = it\.isFocused|focusedNow = false/.test(field);

/* two boxes on the same page: the Ten box has the cursor and the keyboard is up, then the cursor moves to the Tu khoa box
   and the frame's padding takes its last step. A box that lost the cursor must never ask for a scroll: RC16 (2026-12-10)
   logged both boxes asking in the same burst, and the box that lost the cursor won, so the page scrolled 186 px instead of
   503 px and stopped with the focused box under the keyboard. */
function twoBoxes(keyList, followsFocus) {
  const mk = () => ({ focusedNow: false, imePx: 622, fieldSize: 100, safeBottomPx: 574 });
  const boxes = { A: mk(), B: mk() };
  boxes.A.focusedNow = true;
  const owner = { v: 'A' };
  const log = { bad: 0, good: 0 };
  const keyOf = s => JSON.stringify(keyList.map(k => (k in s ? s[k] : null)));
  const seen = { A: keyOf(boxes.A), B: keyOf(boxes.B) };
  const run = name => {
    const s = boxes[name];
    if (guard && !s.focusedNow) return;
    if (s.focusedNow && owner.v !== name) log.bad += 1;
    else if (s.focusedNow && s.imePx > 0) log.good += 1;
  };
  const step = mut => {
    mut();
    for (const name of ['A', 'B']) {
      const k = keyOf(boxes[name]);
      if (k !== seen[name]) { seen[name] = k; run(name); }
    }
  };
  step(() => { owner.v = 'B'; boxes.B.focusedNow = true; boxes.A.focusedNow = followsFocus ? false : true; });
  step(() => { boxes.A.safeBottomPx = 628; boxes.B.safeBottomPx = 628; });
  return log;
}

T('the focus state follows the focus both ways, so a box that lost the cursor stops asking for scrolls', () => {
  assert.ok(focusFollows, 'focusedNow is only ever set to true, so a box that lost the cursor keeps running its re-scroll and competes with the box that has it');
});

T('model: after the cursor moves to the second box only that box asks for a scroll (RC16: both asked, the Ten box won and the page stopped 186 px short)', () => {
  const log = twoBoxes(keys, focusFollows);
  assert.strictEqual(log.bad, 0, log.bad + ' request(s) came from a box that no longer has the cursor');
  assert.ok(log.good >= 1, 'the box with the cursor never asked for a scroll');
});

T('model: a latched focus flag makes the box that lost the cursor ask, so this model can fail', () => {
  const log = twoBoxes(keys, false);
  assert.ok(log.bad >= 1, 'a latched focus flag must produce a request from the box that lost the cursor');
});

T('the probe names the box on both sides, so a log says who wrote which bottom and who read it', () => {
  assert.ok(/reading box=\$label/.test(block), 'the request line does not print which box the request came from');
  assert.ok(/write box=\$label bottom=/.test(field), 'nothing logs the write side, so two boxes writing their own bottoms cannot be told from one shared value');
  assert.ok(/focused=\$focusedNow/.test(field), 'the probe does not print the focus state at the moment of the write or the read');
});

T('checks can fail', () => {
  const without = keys.filter(k => k !== 'focusedNow');
  assert.strictEqual(simulate(without, [imeUp, focusOn]).good, 0, 'a key list without focusedNow must issue no request on the failing path');
  assert.strictEqual(simulate(['imePx', 'focusedNow'], [imeUp, focusOn]).good, 1, 'a key list with focusedNow must issue one');
  const noPad = ['imePx', 'fieldSize', 'focusedNow'];
  const l = simulate(noPad, [imeUp, focusOn, padMid, padFinal]);
  assert.ok(l.marks.every(m => m.safeBottomPx !== 628), 'a key list without the padded inset must never ask once the padding is final');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
