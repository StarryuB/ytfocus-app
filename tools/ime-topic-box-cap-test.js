'use strict';
/* Rig finding (IME pass 3, z22 1.39, LatinIME, 720x1280 in landscape, font 2.0): the Home Keywords box was capped from
   the free space above the keyboard (tools/ime-keywords-landscape-test.js), but the topic editor's boxes were not: the
   Từ khóa box in the topic editor keeps its natural 3-line height (154 dp at font 2.0) while only ~82 dp is left above
   the keyboard, so the page can scroll the caret into view and still leave the lower half of the box under the keyboard.
   The topic Field now caps its box from the same free space (window height fallback, IME inset), engages only when the
   natural box cannot fit, and keeps the 48 dp target and the pinned fieldKeys chain.
   Model-only: source pins plus an arithmetic model, no device and no IME run. Do not read this as a measurement:
   RC12 and RC13 (2026-12-10) showed the same pixels before and after the cap; the app was not edge to edge then and the cause is inferred, not measured. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const tu = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'), 'utf8');
const tk = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui/HexTokens.kt'), 'utf8');
const num = k => +new RegExp(k + ' = (\\d+)').exec(tk)[1];
const line = num('InputSp') + num('LineExtraSp'), pad = num('FieldPadDp');
const field = tu.slice(tu.indexOf('private fun Field('), tu.indexOf('/** Typing mistakes'));
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
/* the same rig numbers as the Home box: screen 720 px high in landscape, keyboard top 315 px, the 4-line Home box 346 px */
const RIG = { screenPx: 720, imeTopPx: 315, boxPx: 346 };
const natural4Dp = 4 * line * 2 + 2 * pad;
const density = RIG.boxPx / natural4Dp;
const aboveImeDp = RIG.imeTopPx / density;
const CHROME_DP = 96;
const natural3Dp = 3 * line * 2 + 2 * pad;                 /* the topic Từ khóa / Kênh box at font 2.0 */
T('model: the topic keywords box at font 2.0 (' + natural3Dp + ' dp) is taller than the space above the keyboard minus chrome (' + (aboveImeDp - CHROME_DP).toFixed(0) + ' dp), so scrolling alone leaves its lower half under the keyboard', () => {
  assert.ok(natural3Dp > aboveImeDp - CHROME_DP, 'the defect condition must hold at the rig numbers');
});
T('the topic box caps its height from the free space above the keyboard (IME inset, falling back to the resized window height), capped only when the natural box cannot fit, floor of 2 lines', () => {
  assert.ok(/boxImeDp = \(WindowInsets\.ime\.getBottom\(boxDensity\) \/ boxDensity\.density\)\.toInt\(\)/.test(field), 'no keyboard inset read');
  assert.ok(/boxWinDp = \(androidx\.compose\.ui\.platform\.LocalWindowInfo\.current\.containerSize\.height \/ boxDensity\.density\)\.toInt\(\)/.test(field), 'no window-height fallback (on a resize window the IME inset reads 0)');
  assert.ok(/boxFreeDp = minOf\(boxWinDp, boxScreenDp - boxImeDp\)/.test(field), 'free space must work in both window modes: min of resized window and screen minus IME inset');
  assert.ok(/boxNaturalDp = \(minLines \* \(HexTokens\.InputSp \+ HexTokens\.LineExtraSp\) \* boxDensity\.fontScale \+ 2 \* HexTokens\.FieldPadDp\)\.toInt\(\)/.test(field), 'natural height of the box (its own minLines at the live font scale) missing');
  assert.ok(/boxCapDp = \(boxFreeDp - 96\)\.coerceAtLeast\(2 \* \(HexTokens\.InputSp \+ HexTokens\.LineExtraSp\) \+ 2 \* HexTokens\.FieldPadDp\)/.test(field), 'cap formula changed');
  assert.ok(/boxCapOn = boxNaturalDp > boxFreeDp - 96/.test(field), 'cap engages only when the natural box cannot fit (keyboard-closed layouts unchanged)');
  assert.ok(/then\(if \(boxCapOn\) Modifier\.heightIn\(max = boxCapDp\.dp\) else Modifier\)/.test(field), 'no conditional height cap on the box');
});
T('the cap sits on the text box and leaves the pinned chain alone: 48 dp target, 16 dp padding inside, fieldKeys after it', () => {
  assert.ok(/Modifier\.fillMaxWidth\(\)\.then\(if \(boxCapOn\) Modifier\.heightIn\(max = boxCapDp\.dp\) else Modifier\)\.heightIn\(min = 48\.dp\)\.padding\(horizontal = 16\.dp\)\.fieldKeys\(focus\)/.test(field), 'the capped chain changed shape');
  assert.ok(/maxLines = if \(singleLine\) 1 else 6/.test(field), 'the 6-line scroll cap must stay a literal (3 pins read it)');
});
T('model: with the cap the whole box fits above the keyboard at the rig numbers in BOTH window modes; keyboard closed leaves it uncapped', () => {
  const screenDp = RIG.screenPx / density, imeDp = (RIG.screenPx - RIG.imeTopPx) / density;
  const capFor = (winDp, imeReadDp) => { const free = Math.min(winDp, screenDp - imeReadDp); return { free, cap: Math.max(free - CHROME_DP, 2 * line + 2 * pad), on: natural3Dp > free - CHROME_DP }; };
  const resized = capFor(aboveImeDp, 0);                    /* resize window: inset reads 0, the window is the space left */
  const insetMode = capFor(screenDp, imeDp);                /* inset window: the inset says where the keyboard starts */
  for (const [mode, m] of [['resized', resized], ['inset', insetMode]]) {
    assert.ok(m.on, mode + ': the cap must engage at the rig numbers');
    assert.ok(m.cap <= m.free - CHROME_DP + 1, mode + ': capped box must fit the space above the keyboard (1 dp tolerance for float rounding)');
    assert.ok(m.cap >= 2 * line + 2 * pad, mode + ': cap never below a 2-line floor');
  }
  const closed = capFor(screenDp, 0);
  assert.ok(!closed.on, 'keyboard closed: the natural box fits, no cap');
});
T('the re-scroll repeats over a few frames and asks for the box plus a margin below it, so a late inset or rounding cannot leave the bottom edge under the keyboard (RC12 portrait: 6 px)', () => {
  const ime = field.slice(field.indexOf('LaunchedEffect(imePx'), field.indexOf('LaunchedEffect(Unit)'));
  assert.ok(/repeat\(4\) \{[\s\S]{0,160}?withFrameNanos \{ \}/.test(ime), 'the re-scroll still asks once, so a request that lands on the old viewport stops short');
  assert.ok(/bring\.bringIntoView\(boxRect\)/.test(ime), 'no request for the box plus its bottom margin');
  assert.ok(/boxRect = androidx\.compose\.ui\.geometry\.Rect\(0f, 0f, fieldSize\.width\.toFloat\(\), fieldSize\.height \+ tailPx\)/.test(field), 'the margin rect is not built from the box size');
  assert.ok(/tailPx = with\(boxDensity\) \{ 8\.dp\.toPx\(\) \}/.test(field), 'no 8 dp bottom margin');
});
T('the box still scrolls inside itself and keeps minLines for the box it was asked for', () => {
  assert.ok(/minLines = minLines/.test(field), 'the box no longer takes its minLines');
});
T('checks can fail', () => {
  assert.ok(!/then\(if \(boxCapOn\) Modifier\.heightIn\(max = boxCapDp\.dp\) else Modifier\)/.test('Modifier.fillMaxWidth().heightIn(min = 48.dp)'), 'an uncapped sample must fail the cap pin');
  assert.ok(!/boxWinDp = \(androidx\.compose\.ui\.platform\.LocalWindowInfo/.test('val boxImeDp = WindowInsets.ime.getBottom(d)'), 'a sample with only the IME inset must fail the window-fallback pin');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
