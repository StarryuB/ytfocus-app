'use strict';
/* Voice Access name collisions: "tap <name>" is ambiguous when two press targets
   on the SAME screen show the same text (Voice Access then overlays numbers).
   The known duplicates are harmless - both targets do the same thing:
   - Home: the attention card's Certificate row and the Certificate list row both
     open the certificate page; the lockdown "Always-on VPN" retry and the
     Always-on list row both open the VPN settings.
   - Status: the attention card's Certificate row and the Certificate list row.
   This pins that set: a NEW duplicate key on a screen fails, and two DIFFERENT
   keys with the same visible text (EN or VI) on one screen fail.
   keyboard-switch-voice-model-test.js pins label-in-name; this pins uniqueness. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const str = (x, k) => { const m = x.match(new RegExp('<string name="' + k + '">([^<]*)</string>')); return m && m[1].replace(/\\'/g, "'"); };
const en = fs.readFileSync(path.join(ROOT, 'app/src/main/res/values/strings.xml'), 'utf8');
const vi = fs.readFileSync(path.join(ROOT, 'app/src/main/res/values-vi/strings.xml'), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
/* the press-target string keys per screen, SCANNED from the source (the same
   functions keyboard-switch-voice-model-test uses), plus the Entry rows an
   attention card can add to Home and Status */
const ui = path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui');
const src = Object.fromEntries(fs.readdirSync(ui).filter(f => f.endsWith('.kt')).map(f => [f, fs.readFileSync(path.join(ui, f), 'utf8')]));
const fn = (s2, name) => { const a = s2.search(new RegExp('\\n(internal |private )?fun ' + name + '\\(')); if (a < 0) return ''; const m = s2.slice(a + 5).search(/\n(@Composable\n)?(internal |private )?fun /); return s2.slice(a, m < 0 ? s2.length : a + 5 + m); };
const keysOf = (s2) => [...s2.matchAll(/\b(?:Entry|Toggle|Action|BigButton)\(\s*stringResource\(\s*R\.string\.(\w+)/g)].map(m => m[1])
  .concat([...s2.matchAll(/\bEntry\(stringResource\(if \([^)]*\) R\.string\.(\w+) else R\.string\.(\w+)\)/g)].flatMap(m => [m[1], m[2]]));
const ATTN = ['setup_cert', 'always_on_title', 'bg_title', 'filters_title'];   /* the Entry rows an attention card can add */
const SCREENS = {
  Home: [...keysOf(fn(src['HomeScreen.kt'], 'HomeScreen')), ...ATTN],
  Status: [...keysOf(fn(src['HomeScreen.kt'], 'StatusPage')), ...ATTN],
  Topics: keysOf(fn(src['TopicsUi.kt'], 'TopicsPage')),
  TopicEdit: keysOf(fn(src['TopicsUi.kt'], 'TopicEditPage')),
  Settings: keysOf(fn(src['SettingsScreen.kt'], 'SettingsScreen')),
  Setup: keysOf(fn(src['SetupScreen.kt'], 'SetupBody')),
  Keywords: keysOf(fn(src['HomeScreen.kt'], 'KeywordsPage')),
};
/* setup_skip repeats across the Setup steps, but the steps are mutually exclusive
   branches of when (step): only one Skip is ever on screen. */
/* setup_skip is drawn on step 1 and again on the VPN step's escape: mutually exclusive branches of when (step), so one on screen */
const KNOWN_DUPES = { Home: ['always_on_title', 'setup_cert'], Status: ['setup_cert'], Topics: [], TopicEdit: [], Settings: [], Setup: ['setup_open_settings', 'setup_skip'], Keywords: [] };
T('the scan found the screens and their controls', () => {
  for (const [screen, keys] of Object.entries(SCREENS)) assert.ok(keys.length > 0, screen + ' scanned empty');
  assert.ok(SCREENS.Home.includes('setup_cert') && SCREENS.Home.includes('always_on_title'), 'Home rows');
});
T('the duplicate keys per screen are exactly the known harmless set', () => {
  for (const [screen, keys] of Object.entries(SCREENS)) {
    const seen = {}, dupes = [];
    for (const k of keys) { seen[k] = (seen[k] || 0) + 1; if (seen[k] === 2) dupes.push(k); }
    assert.deepStrictEqual(dupes.sort(), KNOWN_DUPES[screen], screen + ': ' + JSON.stringify(dupes));
  }
});
T('the Setup steps are mutually exclusive, so two escapes are never on screen at once', () => {
  const su = src['SetupScreen.kt'];
  assert.ok(/when \(step\)/.test(su), 'when (step)');
  const skips = (su.match(/Action\(stringResource\(R\.string\.setup_skip\)\)/g) || []).length;
  const certSkips = (su.match(/Action\(stringResource\(R\.string\.setup_skip_cert\)\)/g) || []).length;
  assert.ok(skips === 2 && certSkips === 1, 'skip Actions: setup_skip ' + skips + ', setup_skip_cert ' + certSkips + ' (one per screen: 1 and the VPN escape use setup_skip, 2 uses setup_skip_cert; the steps are exclusive branches, so no screen carries two)');
});
T('two different keys never show the same text on one screen (EN and VI)', () => {
  for (const [screen, keys] of Object.entries(SCREENS)) {
    for (const [lang, xml] of [['EN', en], ['VI', vi]]) {
      const byText = {};
      for (const k of [...new Set(keys)]) {
        const t = str(xml, k);
        assert.ok(t, lang + ' missing string ' + k);
        (byText[t] = byText[t] || []).push(k);
      }
      const clashes = Object.entries(byText).filter(([, ks]) => ks.length > 1);
      assert.deepStrictEqual(clashes, [], screen + ' ' + lang + ': ' + JSON.stringify(clashes));
    }
  }
});
T('both halves of each known duplicate do the same thing (the ambiguity cannot mis-fire)', () => {
  const hs = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'), 'utf8');
  const certRows = (hs.match(/Entry\(stringResource\(R\.string\.setup_cert\)/g) || []).length;
  assert.ok(certRows >= 2, 'setup_cert rows: ' + certRows);
  const row = hs.slice(hs.indexOf('Attn.CERT_MISSING ->'), hs.indexOf('Attn.CERT_UNTRUSTED ->'));
  assert.ok(/action = openCert/.test(row), 'attention cert row opens the cert page');
  const vpnRows = (hs.match(/openVpnSettings \{ ctx\.startActivity\(Intent\(it\)\) \}/g) || []).length;
  assert.ok(vpnRows >= 4, 'both always_on_title targets open the VPN settings (' + vpnRows + ' openVpnSettings sites)');
});
T('checks can fail', () => {
  assert.deepStrictEqual(['a', 'b'].sort(), ['a', 'b']);
  assert.notDeepStrictEqual(['a', 'b'].sort(), ['b', 'c']);
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
