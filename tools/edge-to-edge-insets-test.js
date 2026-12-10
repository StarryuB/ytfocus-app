'use strict';
/* a11y-edge-to-edge-insets: the app draws edge to edge, so the system bars and the keyboard are insets the app applies
   itself, from ONE place. Measured on RC12 and RC13 (2026-12-10, 720x1280): with decor fits system windows the IME inset
   read 0, the scroll viewport stayed the full window height, and a focused box under the keyboard never scrolled -
   bringIntoView was a no-op in all four scenes (landscape f1.0, portrait f1.0, landscape f2.0, portrait f2.0), so the box
   bottom sat 6 px (portrait) or 415 px (landscape) past the keyboard top. targetSdk is 36, so Android 15+ forces edge to
   edge anyway: one mechanism has to be right for both groups of devices.
   Source pins only: the inset values themselves need a device, and the two IME pins this file mentions are model-only. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const main = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/MainActivity.kt'), 'utf8');
const manifest = fs.readFileSync(path.join(ROOT, 'app/src/main/AndroidManifest.xml'), 'utf8');
const uiDir = path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui');
const files = fs.readdirSync(uiDir).filter(f => f.endsWith('.kt'));
const src = Object.fromEntries(files.map(f => [f, fs.readFileSync(path.join(uiDir, f), 'utf8')]));
const strip = s => s.split('\n').filter(l => !/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };

T('MainActivity turns on edge to edge in onCreate, before setContent, so the keyboard is a real inset on every API level', () => {
  const on = main.indexOf('enableEdgeToEdge()');
  const set = main.indexOf('setContent {');
  assert.ok(on > 0, 'no enableEdgeToEdge() in MainActivity');
  assert.ok(on < set, 'enableEdgeToEdge() must run before setContent');
  assert.ok(/override fun onCreate\(savedInstanceState: Bundle\?\) \{[\s\S]{0,400}?enableEdgeToEdge\(\)/.test(main), 'enableEdgeToEdge() is not in onCreate');
});

T('one place applies the insets: PageScaffold pads by safeDrawing (system bars + keyboard + cutout); nothing else pads and nothing adds a bar inset by hand', () => {
  const sites = [];
  for (const [f, s] of Object.entries(src)) for (const [i, l] of strip(s).split('\n').entries())
    if (/safeDrawingPadding|systemBarsPadding|statusBarsPadding|navigationBarsPadding|windowInsetsPadding|imePadding|WindowInsets\.(statusBars|navigationBars|ime|systemBars)/.test(l))
      sites.push(f + ':' + (i + 1) + ' ' + l.trim().slice(0, 200));
  assert.ok(sites.some(x => /^Page\.kt:\d+ .*safeDrawingPadding/.test(x)), 'PageScaffold no longer pads by safeDrawing');
  /* the two getBottom reads are triggers for the box cap and the re-scroll, not a second padding site */
  const others = sites.filter(x => !/^Page\.kt:/.test(x) && !/WindowInsets\.ime\.getBottom/.test(x));
  assert.deepStrictEqual(others, [], 'a second inset site: ' + others.join(' | '));
});

T('every screen draws through PageScaffold and none has its own full-size root, so the one inset site covers it', () => {
  for (const f of ['HomeScreen.kt', 'SetupScreen.kt', 'TopicsUi.kt', 'CertScreen.kt', 'SettingsScreen.kt'])
    assert.ok(/PageScaffold\(/.test(src[f]), f + ' does not draw through PageScaffold');
  const roots = Object.entries(src).filter(([f, s]) => f !== 'Page.kt' && /fillMaxSize|fillMaxHeight/.test(strip(s))).map(r => r[0]);
  assert.deepStrictEqual(roots, [], 'a screen has its own full-size root outside PageScaffold');
});

T('the manifest leaves the keyboard mode to the app: no windowSoftInputMode, so the platform neither pans nor resizes the window under edge to edge', () => {
  assert.ok(!/windowSoftInputMode/.test(manifest), 'windowSoftInputMode is back in the manifest');
});

T('the pins that only model the numbers say so, so nobody reads them as a device measurement', () => {
  for (const f of ['ime-keywords-landscape-test.js', 'ime-topic-box-cap-test.js']) {
    const s = fs.readFileSync(path.join(__dirname, f), 'utf8');
    assert.ok(/model-only/i.test(s), f + ' does not say it is model-only');
  }
});

T('checks can fail', () => {
  assert.ok(!/enableEdgeToEdge\(\)/.test('class MainActivity : ComponentActivity() {'), 'a sample without the call must fail the first pin');
  assert.ok(/windowSoftInputMode/.test('<activity android:windowSoftInputMode="adjustResize"/>'), 'a sample with the attribute must fail the manifest pin');
});

if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
