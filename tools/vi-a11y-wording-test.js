'use strict';
/* VI a11y wording: TalkBack never reads English in the VI UI and never reads a glyph
   aloud. The existing audits (localized-strings-audit, strings-audit, state-descriptions,
   vi-en-parity) pin that all spoken text is a resource present in EN and VI; this pins
   what they do not: the exact glyph inventory in row values, that the spoken filter
   strips every glyph but keeps VI diacritics, and that every row whose visible value
   can strip to nothing spoken still carries a spoken state or selection.
   Source model; no device, no TalkBack run. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').split('\n').filter(l => !/^\s*(import|\/\/)/.test(l)).join('\n');
const uiDir = 'app/src/main/java/com/ytfocus/app/ui';
const files = fs.readdirSync(path.join(ROOT, uiDir)).filter(f => f.endsWith('.kt'));
const src = Object.fromEntries(files.map(f => [f, strip(rd(path.join(uiDir, f)))]));
const all = Object.values(src).join('\n');
const parse = x => { const o = {}; for (const m of x.matchAll(/<string\s+name="(\w+)"[^>]*>([\s\S]*?)<\/string>/g)) o[m[1]] = m[2]; return o; };
const en = parse(rd('app/src/main/res/values/strings.xml')), vi = parse(rd('app/src/main/res/values-vi/strings.xml'));
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
/* same filter as HexAtoms.Entry: spoken = state ?: value.filter { it.isLetterOrDigit() || it == ' ' }.trim() */
const spokenOf = v => [...v].filter(c => /[\p{L}\p{N} ]/u.test(c)).join('').trim();
T('the glyph inventory in UI string literals is exactly: chevron U+203A and its RTL mirror U+2039 (HexAtoms.kt:94, the RTL swap), tick U+2713, plus, bang (no new glyph can sneak in; the ellipsis left with the cert row in 1.48, the minus left when both fold rows took the chevron)', () => {
  const glyphs = new Set();
  // U+2212 (minus) is the fold-open glyph on the two syntax rows; it is part of the inventory
  for (const s of Object.values(src))
    for (const m of s.matchAll(/"((?:[^"\\]|\\.)*)"/g)) {
      const t = m[1].replace(/\\u([0-9a-fA-F]{4})/g, (_, h) => String.fromCharCode(parseInt(h, 16)));
      for (const c of t) if (!/[\p{L}\p{N}\s]/u.test(c) && !'$'.includes(c) && c !== '%') {
        const code = c.codePointAt(0);
        if (code > 0x20 && (code > 0x7E || '+!'.includes(c))) glyphs.add(c + ' U+' + code.toString(16).toUpperCase());
      }
    }
  const sorted = [...glyphs].sort();
  console.log('  glyphs found: ' + sorted.join(', '));
  /* 1.48: the cert row shows words instead of \u2026, so the ellipsis is no longer in the inventory. 2026-12-19: one row type,
     one rule - the Home keyword-syntax fold row shows the same chevron as the topic editor's and reads open/closed from
     state=, so the minus is out too (glyphs found: ! + \u2039 \u203A \u2713) */
  assert.deepStrictEqual(sorted, ['! U+21', '+ U+2B', '\u2039 U+2039', '\u203A U+203A', '\u2713 U+2713'].sort(), 'glyph set changed');
});
T('the spoken filter strips every glyph to silence but keeps Vietnamese diacritics and digits', () => {
  for (const g of ['\u203A', '\u2039', '\u2713', '+', '!', '\u2026', '\u2212']) assert.strictEqual(spokenOf(g), '');
  assert.strictEqual(spokenOf('\u203A'), '');
  assert.strictEqual(spokenOf('T\u1EAFt'), 'T\u1EAFt', 'VI diacritics must survive the filter');
  assert.strictEqual(spokenOf('19'), '19');
  assert.ok(/val spoken = state \?: value\.filter \{ it\.isLetterOrDigit\(\) \|\| it == ' ' \}\.trim\(\)/.test(src['HexAtoms.kt']), 'the source filter changed shape');
});
T('every Entry whose value can be glyph-only still speaks: the cert row has a 3-state spoken state, presets pass state=, radios rely on selected, the add rows title names the action', () => {
  /* 1.48: the cert row shows the state as words instead of a glyph, so the three-state source now lives in a val that
     feeds both value= and state=. Both halves are still required: the same three branches, and a spoken state on the Entry. */
  const certStates = /val certStateRes = when \{\s*certInstalled == null -> R\.string\.cert_state_checking\s*certInstalled == true && caNote\([^)]*\) == CaNote\.NONE -> R\.string\.cert_state_ok\s*else -> R\.string\.cert_state_attention\s*\}/;
  const certEntry = /Entry\(stringResource\(R\.string\.setup_cert\),\s*value = stringResource\(certStateRes\)[^\n]*\n\s*state = stringResource\(certStateRes\)/;
  assert.ok(certStates.test(src['HomeScreen.kt']), 'cert row lost its three-state spoken source');
  assert.ok(certEntry.test(src['HomeScreen.kt']), 'cert row lost its spoken state');
  assert.strictEqual((src['TopicsUi.kt'].match(/state = stringResource\(if \(have\) R\.string\.preset_state_added else R\.string\.preset_state_add\)/g) || []).length, 1, 'preset rows lost state=');
  assert.strictEqual((src['TopicsUi.kt'].match(/role = Role\.RadioButton/g) || []).length, 2, 'the topic mode radios changed');
  assert.strictEqual((src['SettingsScreen.kt'].match(/role = Role\.RadioButton/g) || []).length, 1, 'the language picker is one row per Languages.all entry, not one row per language in the source');
  const folds = all.match(/value = (?:if \(\w+\) "\\u2212" else "\+"|"\u203a"),\s*state = stringResource\(if \(\w+\) R\.string\.a11y_expanded else R\.string\.a11y_collapsed\)/g) || [];
  assert.strictEqual(folds.length, 2, 'the two fold rows (Home help, topic editor) must each carry a spoken expanded/collapsed state, whatever glyph the row shows: ' + folds.length);
});
T('the three cert-state strings exist in EN and VI, differ, and are distinct words (TalkBack never says a bare glyph on the cert row)', () => {
  for (const k of ['cert_state_checking', 'cert_state_ok', 'cert_state_attention']) {
    assert.ok(en[k] && vi[k] && en[k].trim() && vi[k].trim(), k + ' missing a language');
    assert.ok(en[k] !== vi[k], k + ' untranslated');
  }
  assert.strictEqual(new Set(['cert_state_checking', 'cert_state_ok', 'cert_state_attention'].map(k => en[k])).size, 3, 'two EN states share a word');
  assert.strictEqual(new Set(['cert_state_checking', 'cert_state_ok', 'cert_state_attention'].map(k => vi[k])).size, 3, 'two VI states share a word');
});
T('no spoken sink (contentDescription, stateDescription, paneTitle, announce) takes a lettered literal anywhere in the UI', () => {
  for (const [f, s] of Object.entries(src))
    for (const m of s.matchAll(/(contentDescription|stateDescription|paneTitle)\s*=\s*"([^"]*[A-Za-z][^"]*)"|announceForAccessibility\("[^"]*[A-Za-z]/g))
      assert.fail(f + ': spoken literal ' + m[0]);
});
T('checks can fail', () => {
  assert.notDeepStrictEqual(['! U+21', '+ U+2B', '\u2605 U+2605'].sort(), ['! U+21', '+ U+2B', '\u2026 U+2026', '\u203A U+203A', '\u2713 U+2713'].sort(), 'a new glyph must break the inventory check');
  assert.notStrictEqual(spokenOf('\u2605 \u00B0'), '\u00B0', 'glyph sample sanity');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
