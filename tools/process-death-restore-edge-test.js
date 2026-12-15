'use strict';
/* Process-death restore edge: what survives a kill with a saved bundle (not rotation).
   Typed text rides two paths: the bundle (rememberSaveable, bounded) and the store
   (the ON_STOP NonCancellable flush runs before a background kill can happen).
   An over-limit text is not bundled (the saver returns null) and the page then starts
   from the store. Scroll survives because rememberScrollState is rememberSaveable
   (ScrollState.Saver). Source-text and model checks; nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const act = rd('app/src/main/java/com/ytfocus/app/MainActivity.kt');
const page = rd('app/src/main/java/com/ytfocus/app/ui/Page.kt');
const setup = rd('app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt');
const home = rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const st = rd('app/src/main/java/com/ytfocus/app/ui/SettingsScreen.kt');
T('the open screen survives the kill: screen, editing, certFrom are rememberSaveable', () => {
  assert.ok(/var editing by rememberSaveable \{ mutableStateOf\(-1\) \}/.test(act));
  assert.ok(/var screen by rememberSaveable \{ mutableStateOf\(/.test(act));
  assert.ok(/var certFrom by rememberSaveable \{ mutableStateOf\("home"\) \}/.test(act));
});
T('scroll survives: pages scroll with rememberScrollState (rememberSaveable inside), never a bare ScrollState', () => {
  assert.ok(/verticalScroll\(androidx\.compose\.runtime\.saveable\.rememberSaveable\(saver = androidx\.compose\.foundation\.ScrollState\.Saver\) \{ androidx\.compose\.foundation\.ScrollState\(0\) \}\)/.test(page));
  for (const f of ['app/src/main/java/com/ytfocus/app/ui/Page.kt', 'app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt', 'app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt', 'app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt', 'app/src/main/java/com/ytfocus/app/ui/SettingsScreen.kt']) {
    assert.ok(!/remember \{ (androidx\.compose\.foundation\.)?ScrollState/.test(rd(f)), f);
  }
});
T('Setup skip flags survive (a skipped step is not shown again after a kill)', () => {
  assert.ok(/var skippedBattery by rememberSaveable/.test(setup));
  assert.ok(/var skippedNotif by rememberSaveable/.test(setup));
  assert.ok(/var skippedCert by rememberSaveable/.test(setup));
});
T('an over-limit keywords text (not bundled) starts from the store the ON_STOP flush wrote', () => {
  assert.ok(/var tfv by rememberSaveable\(stateSaver = BoundedTextFieldValueSaver\) \{ mutableStateOf\(androidx\.compose\.ui\.text\.input\.TextFieldValue\(rawKw!!\.joinToString\("\\n"\)\)\) \}/.test(home));
});
T('the Settings undo state survives as undoOpen; the restored window ends by dropping the disk copy', () => {
  assert.ok(/var undoOpen by rememberSaveable \{ mutableStateOf\(false\) \}/.test(st));
  assert.ok(/if \(undoOpen\) \{ kotlinx\.coroutines\.delay\([\s\S]{0,160}undoOpen = false; kotlinx\.coroutines\.withContext\(Dispatchers\.IO\) \{ com\.ytfocus\.app\.inject\.Filters\.dropUndoCopy\(ctx\) \}/.test(st));
});
T('the Setup step itself is derived from system reads, not saved', () => {
  /* 1.68: the step also honours the skips stored on disk, so a reopen after Back lands on the same step */
  assert.ok(/val step = SetupFlow\.stepFor\(notif, cert, running, battery,\s*skippedBattery \|\| first\.skipBattery, skippedNotif \|\| first\.skipNotif, skippedCert \|\| first\.skipCert\)/.test(setup));
});
T('checks can fail', () => {
  assert.ok(!/var screen by rememberSaveable/.test('var screen by remember { mutableStateOf("home") }'));
  assert.ok(/remember \{ ScrollState/.test('remember { ScrollState(0) }'));
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
