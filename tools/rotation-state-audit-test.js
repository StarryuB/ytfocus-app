'use strict';
/* Rotation / process-death / in-app-language audit. The manifest has no
   configChanges, so every one of these recreates the activity: only
   rememberSaveable state and ON_STOP flushes survive. This test pins that
   (a) user-typed text is rememberSaveable with the bounded savers, (b) the
   ON_STOP flush writes the latest text on Keywords and the topic editor,
   (c) navigation state is saveable, and (d) every plain `var by remember`
   is on a pinned list of ephemeral names (live readings re-fetched on
   resume, poll ticks, focus/hold flags) - a new unclassified one fails. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
const hs = rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const tu = rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
const ma = rd('app/src/main/java/com/ytfocus/app/MainActivity.kt');
const manifest = rd('app/src/main/AndroidManifest.xml');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
T('the recreate model: no android:configChanges in the manifest (rotation, language and font changes recreate the activity)', () => {
  assert.ok(!/configChanges/.test(manifest), 'configChanges appeared - the saveable/flush audit must be redone');
});
T('navigation survives: screen, editing and certFrom are rememberSaveable in MainActivity', () => {
  for (const v of ['screen', 'editing', 'certFrom']) assert.ok(new RegExp('var ' + v + ' by rememberSaveable').test(ma), v + ' is not saveable');
});
T('topic editor text: name, keywords and channels are rememberSaveable (bounded savers)', () => {
  assert.ok(/var name by rememberSaveable\(index/.test(tu), 'name');
  assert.ok(/var kw by rememberSaveable\(index, stateSaver = BoundedStringSaver\)/.test(tu), 'kw');
  assert.ok(/var ch by rememberSaveable\(index, stateSaver = BoundedStringSaver\)/.test(tu), 'ch');
});
T('keywords page text: keywords, kwCommitted and the field value are rememberSaveable (bounded savers)', () => {
  assert.ok(/var keywords by rememberSaveable\(stateSaver = BoundedNullableStringSaver\)/.test(hs), 'keywords');
  assert.ok(/var kwCommitted by rememberSaveable\(stateSaver = BoundedNullableStringSaver\)/.test(hs), 'kwCommitted');
  assert.ok(/var tfv by rememberSaveable\(stateSaver = BoundedTextFieldValueSaver\)/.test(hs), 'tfv');
});
T('ON_STOP flushes the latest text: keywords page writes the store, topic editor calls the latest flushText', () => {
  assert.ok(/Lifecycle\.Event\.ON_STOP\) \{ kwCommitted = null; scope\.launch(\(kotlinx\.coroutines\.NonCancellable\))? \{ keywords\?\.let \{ if \(!Settings\.setKeywords\(ctx, it\)\) kwSaveFailed = true \} \} \}/.test(hs), 'keywords ON_STOP flush changed (it must cancel the debounce, flush the latest text and read the answer)');
  assert.ok(/rememberUpdatedState\(flushText\)/.test(tu) && /Lifecycle\.Event\.ON_STOP/.test(tu), 'topic editor ON_STOP flush changed');
});
T('every plain var-by-remember is a pinned ephemeral (live reading, poll tick, focus/hold flag); a new unclassified one fails', () => {
  const pinned = {
    'CertScreen.kt': ['tick'],
    'FocusRing.kt': ['armed'],
    'HomeScreen.kt': ['alwaysOn','armed','bgRestricted','browserCount','dns','down','ech','echHits','ev','evidence','filtersBad','filtersKnown','kwFocusedNow','lockdown','notifOn','pausedNow','privateDns','proxyHits','restrictBackgroundStatus','restrictBg','tryHeld'],   // kwFocusedNow: the restore retry already landed the cursor in THIS composition; a recreate starts it again, so losing it is fine
    'BrowsersUi.kt': ['chosen'],   // the picker's working set, seeded from BrowserPrefs on every composition: a recreate re-reads the stored set, so losing it is fine
    'SettingsScreen.kt': ['toReset','undoHeld'],
    'SetupScreen.kt': ['keyUsed','snap','tick'],
    'TopicsUi.kt': ['addFailed','boxCoords','expired','fieldSize','focusedNow','pendingText','refocus','undo','undoHeld'],   // addFailed: a notice about the last tap on Add or a preset; nothing to restore, the next tap raises it again   // focusedNow: the restore retry already landed the cursor in THIS composition; a recreate starts it again, so losing it is fine. fieldSize: the box's measured size, taken again on the first layout after a recreate, so losing it is fine. boxCoords: the request probe's reading, this box's own layout coordinates written by onGloballyPositioned and only read inside the log line, taken again on the first layout after a recreate
  };
  const uiDir = path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui');
  const files = [...fs.readdirSync(uiDir).filter(f => f.endsWith('.kt')).map(f => path.join(uiDir, f)), path.join(ROOT, 'app/src/main/java/com/ytfocus/app/MainActivity.kt')];
  for (const fp of files) {
    const base = path.basename(fp), src = rd(path.relative(ROOT, fp));
    const found = [...src.matchAll(/var (\w+) by remember(?!Saveable)\b/g)].map(m => m[1]);
    for (const v of found) assert.ok((pinned[base] || []).includes(v), base + ': var ' + v + ' by remember is not on the pinned ephemeral list - classify it (lost on recreate is fine for it?)');
    for (const v of pinned[base] || []) assert.ok(found.includes(v), base + ': pinned ephemeral ' + v + ' is gone - update the pin');
  }
});
T('checks can fail', () => {
  assert.ok(!/var name by rememberSaveable\(index\)/.test('var name by remember(index) { mutableStateOf(t.name) }'), 'an unsaveable name field must fail the pin');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
