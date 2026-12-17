'use strict';
/* Telex/VNI keystroke timeline into the text boxes, modeled from the code.
   The IME delivers TextFieldValue snapshots; the app cannot influence which
   glyphs a keyboard composes ("ddaaw" -> the Telex word is the keyboard's
   business). What the app controls, and what this models:
   - only committed snapshots (composition == null) arm the 300 ms debounce;
   - a keystroke is never a write: one debounced write per typing pause;
   - the store converges to the final committed text even when a pause saves
     a partial word first ("pho" stored, then "phở" overwrites it);
   - ON_STOP / Back while the IME still composes saves the on-screen text
     (composing letters included) and a stale debounce cannot overwrite it.
   VNI produces the same event stream (numbers instead of letters), so one
   model covers both. Source pins plus the model; no IME or device run. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
/* events: ['c', text] committed snapshot, ['k', text] composing snapshot,
   ['t'] debounce timer fires (300 ms pause), ['s'] ON_STOP, ['l'] leave (Back).
   Returns { stored, writes }. */
function run(events) {
  let latest = '', pending = null, stored = '', writes = 0;
  for (const [k, v] of events) {
    if (k === 'c') { latest = v; pending = v; }
    else if (k === 'k') { latest = v; }
    else if (k === 't') { if (pending !== null) { stored = pending; pending = null; writes++; } }
    else if (k === 's') { pending = null; if (latest !== stored) { stored = latest; writes++; } }
    else if (k === 'l') { if (latest !== stored) { stored = latest; writes++; } }
  }
  return { stored, writes };
}
T('model: a pause mid-word saves the partial, the finished word overwrites it (pho -> phở)', () => {
  const r = run([['c', 'p'], ['c', 'ph'], ['c', 'pho'], ['t'], ['k', 'phor'], ['c', 'phở'], ['t']]);
  assert.strictEqual(r.stored, 'phở');
});
T('model: fast typing is one write per pause, not one per keystroke (ddaaw-style transcript)', () => {
  const r = run([['c', 'd'], ['k', 'dd'], ['c', 'đ'], ['c', 'đa'], ['k', 'đaa'], ['c', 'đâ'], ['k', 'đâw'], ['c', 'đẫ'], ['c', 'đẫy'], ['t']]);
  assert.strictEqual(r.writes, 1);
  assert.strictEqual(r.stored, 'đẫy');
});
T('model: backspace mid-composition only moves the latest text; nothing is written until a pause', () => {
  const r = run([['c', 'pho'], ['k', 'phor'], ['k', 'pho'], ['k', 'phof'], ['c', 'phò'], ['t']]);
  assert.strictEqual(r.stored, 'phò');
  assert.strictEqual(r.writes, 1);
});
T('model: ON_STOP while composing saves the on-screen text and the stale debounce cannot overwrite it', () => {
  const r = run([['c', 'pho'], ['k', 'phor'], ['s'], ['t']]);
  assert.strictEqual(r.stored, 'phor');
});
T('model: after the stop-flush, typing again writes normally', () => {
  const r = run([['c', 'pho'], ['k', 'phor'], ['s'], ['t'], ['c', 'phở'], ['t']]);
  assert.strictEqual(r.stored, 'phở');
});
T('model: Back inside the debounce window loses nothing and writes once', () => {
  const r = run([['c', 'tieng'], ['c', 'tieng v'], ['l']]);
  assert.strictEqual(r.stored, 'tieng v');
  assert.strictEqual(r.writes, 1);
});
T('model: leave with nothing unsaved writes nothing', () => {
  const r = run([['c', 'abc'], ['t'], ['l']]);
  assert.strictEqual(r.writes, 1);
});
const hs = rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const tu = rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
T('Home keywords box: the debounce is 300 ms and writes only the committed state', () => {
  assert.ok(/LaunchedEffect\(kwCommitted\) \{\s*val k = kwCommitted \?: return@LaunchedEffect\s*delay\(300\)\s*kwSaveFailed = !Settings\.setKeywords\(ctx, k\)/.test(hs));
});
T('Home: Back and ON_STOP flush the LATEST text (keywords), never only the committed state', () => {
  /* leave must save the latest text, and since 2026-12-17 it also reads the answer so a refused write is said on screen */
  assert.ok(/val leave: \(\) -> Unit = \{ scope\.launch \{ keywords\?\.let \{ if \(!Settings\.setKeywords\(ctx, it\)\) kwSaveFailed = true \}; back\(\) \} \}/.test(hs));
  assert.ok(/ON_STOP\) \{ kwCommitted = null; scope\.launch\(kotlinx\.coroutines\.NonCancellable\) \{ keywords\?\.let \{ if \(!Settings\.setKeywords\(ctx, it\)\) kwSaveFailed = true \} \}/.test(hs));
});
T('Topics editor: the debounce is 300 ms and a newer pending text survives a finished write', () => {
  assert.ok(/LaunchedEffect\(pendingText\) \{\s*val p = pendingText \?: return@LaunchedEffect\s*delay\(300\)/.test(tu));
  assert.ok(/pendingText = ImeCommit\.pendingAfterWrite\(pendingText, p\)/.test(tu));
});
T('checks can fail', () => {
  assert.ok(!/delay\(300\)/.test('delay(150)'));
  const r = run([['c', 'a'], ['t'], ['t']]);
  assert.strictEqual(r.writes, 1, 'a timer with nothing pending writes nothing');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
