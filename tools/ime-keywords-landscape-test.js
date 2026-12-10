'use strict';
/* Rig finding (IME pass 3, z15 1.39, LatinIME, 720x1280 in landscape, font 2.0): the
   Keywords box sat at 184-530 px, the keyboard top at 315 px, so only 131 of 346 px
   (38%) stayed visible and the page did not scroll on focus; the z22 re-measure still
   read the box bottom at 530 px with the keyboard top at 315 px. Cause: on a window
   that resizes for the keyboard the IME inset reads 0, so a cap gated on
   WindowInsets.ime alone never engages; the resized window height is the measure of
   the space left. The box is capped from the free space (min of the window height and
   the screen minus the IME inset), the cap engages only when the natural box does not
   fit, and the box asks the scroll column to bring it into view on focus.
   Model-only: source pins plus an arithmetic model, no device and no IME run. Do not read this as a measurement:
   RC12 and RC13 (2026-12-10) showed the same pixels before and after the cap; the app was not edge to edge then and the cause is inferred, not measured. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const hs = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'), 'utf8');
const tk = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui/HexTokens.kt'), 'utf8');
const num = k => +new RegExp(k + ' = (\\d+)').exec(tk)[1];
const line = num('InputSp') + num('LineExtraSp'), pad = num('FieldPadDp');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
/* rig measurements, in px: screen 720 high in landscape, keyboard top 315, box 346 tall */
const RIG = { screenPx: 720, imeTopPx: 315, boxPx: 346 };
const natural2xDp = 4 * line * 2 + 2 * pad;              /* minLines 4 at font 2.0 */
const density = RIG.boxPx / natural2xDp;                 /* derived from the rig's own box measurement */
const aboveImeDp = RIG.imeTopPx / density;               /* space above the keyboard */
const CHROME_DP = 96;                                    /* header row 48 + top 8 + spacing 12 + bottom 16 + slack 12 */
T('model: the uncapped box at font 2.0 (' + natural2xDp + ' dp) is taller than the space above the keyboard minus chrome (' + (aboveImeDp - CHROME_DP).toFixed(0) + ' dp) - scrolling alone can never show it', () => {
  assert.ok(natural2xDp > aboveImeDp - CHROME_DP, 'the defect condition must hold at the rig numbers');
});
T('the Keywords box caps its height from the free space above the keyboard (IME inset, falling back to the resized window height), capped only when the natural box cannot fit, floor of 2 lines', () => {
  assert.ok(/WindowInsets\.ime\.getBottom\(/.test(hs), 'no keyboard inset read');
  assert.ok(/kwWinDp = \(androidx\.compose\.ui\.platform\.LocalWindowInfo\.current\.containerSize\.height \/ kwDensity\.density\)\.toInt\(\)/.test(hs), 'no window-height fallback (z22: on a resize window the IME inset reads 0)');
  assert.ok(/kwFreeDp = minOf\(kwWinDp, kwScreenDp - kwImeDp\)/.test(hs), 'free space must work in both window modes: min of resized window and screen minus IME inset');
  assert.ok(/kwNaturalDp = \(4 \* \(HexTokens\.InputSp \+ HexTokens\.LineExtraSp\) \* kwDensity\.fontScale \+ 2 \* HexTokens\.FieldPadDp\)\.toInt\(\)/.test(hs), 'natural height of the box (minLines 4 at the live font scale) missing');
  assert.ok(/kwCapDp = \(kwFreeDp - 96\)\.coerceAtLeast\(2 \* \(HexTokens\.InputSp \+ HexTokens\.LineExtraSp\) \+ 2 \* HexTokens\.FieldPadDp\)/.test(hs), 'cap formula changed');
  assert.ok(/kwCapOn = kwNaturalDp > kwFreeDp - 96/.test(hs), 'cap engages only when the natural box cannot fit (keyboard-closed layouts unchanged)');
  assert.ok(/if \(kwCapOn\) Modifier\.heightIn\(max = kwCapDp\.dp\) else Modifier/.test(hs), 'no conditional height cap');
});
T('the box asks the scroll column to bring it into view when it gains focus', () => {
  assert.ok(/BringIntoViewRequester\(\)/.test(hs) && /bringIntoViewRequester\(kwBring\)/.test(hs) && /onFocusChanged \{ if \(it\.isFocused\) scope\.launch \{ kwBring\.bringIntoView\(\) \} \}/.test(hs), 'no bring-into-view on focus');
});
T('model: with the cap, the whole box fits above the keyboard at the rig numbers in BOTH window modes; with the keyboard closed nothing changes (no cap, other sizes keep their layout)', () => {
  const screenDp = RIG.screenPx / density, imeDp = (RIG.screenPx - RIG.imeTopPx) / density;
  const capFor = (winDp, imeReadDp) => { const free = Math.min(winDp, screenDp - imeReadDp); return { free, cap: Math.max(free - CHROME_DP, 2 * line + 2 * pad), on: natural2xDp > free - CHROME_DP }; };
  const resized = capFor(aboveImeDp, 0);                       /* resize window: inset reads 0, window is the space left (the z22 rig case) */
  const insetMode = capFor(screenDp, imeDp);                   /* inset window: window keeps its size, the inset says where the keyboard starts */
  for (const [mode, m] of [['resized', resized], ['inset', insetMode]]) {
    assert.ok(m.on, mode + ': the cap must engage at the rig numbers');
    assert.ok(m.cap <= m.free - CHROME_DP + 1, mode + ': capped box must fit the space above the keyboard (1 dp tolerance for float rounding)');
    assert.ok(m.cap >= 2 * line + 2 * pad, mode + ': cap never below a 2-line floor');
  }
  const closed = capFor(screenDp, 0);
  assert.ok(!closed.on, 'keyboard closed: natural box fits, no cap');
});
T('the box keeps minLines = 4 and maxLines = 12 (portrait and keyboard-closed layouts unchanged)', () => {
  assert.ok(/minLines = 4/.test(hs) && /maxLines = 12/.test(hs));
});
T('checks can fail', () => {
  assert.ok(!/if \(kwCapOn\) Modifier\.heightIn\(max = kwCapDp\.dp\) else Modifier/.test('no cap here'), 'uncapped sample must fail the cap pin');
  assert.ok(!/LocalWindowInfo\.current\.containerSize/.test('WindowInsets.ime.getBottom(d)'), 'a sample with only the IME inset must fail the window-fallback pin (the z22 defect)');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
