// The two forms the matcher compares against, in both layers: [fold] drops the accents (an unaccented keyword matches
// it) and [exact] keeps them (a keyword that carries an accent of its own matches only its own accents, the owner's
// rule of 2026-12-17). normExact() and capMarks() are the two functions that rule added to inject/JsonFilter.kt, so
// this test names them and holds the Kotlin side to the behaviour the page script has: same mark cap, cap before
// normalising, accents kept in the exact form and folded in the other.
//
// Usage: node tools/jsonfilter-accent-parity-test.js
const fs = require('fs'), path = require('path');
const { fnSlice } = require('./src-slice');
const root = path.join(__dirname, '..');
const js = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const kt = fs.readFileSync(path.join(root, 'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt'), 'utf8');

// the page script's own norm/capMarks/normExact, lifted piece by piece (the block between norm and anyKw also holds
// module-level statements that need the page's CFG, so only the four function bodies are taken)
const cut = (from, to) => { const i = js.indexOf(from), j = js.indexOf(to); if (i < 0 || j < i) { console.log('FAIL jsonfilter-accent-parity-test: cannot slice ' + from); process.exit(1) } return js.slice(i, j) };
const page = new Function(cut('function norm(s)', 'var WSC') + cut('var WSC', 'var KEEP_BASE_RE') +
  cut('var KEEP_BASE_RE', 'function capMarks') + cut('function capMarks', 'var D_STROKE') +
  ';return {norm:norm, normExact:normExact, capMarks:capMarks};')();

const fail = [];
const check = (cond, what) => { if (!cond) fail.push(what) };

// --- 1. the two forms, on the page script (the behaviour the rule was written for) ---
check(page.norm('Toán') === 'toan', 'norm("Toán") should fold the accent, got ' + JSON.stringify(page.norm('Toán')));
check(page.normExact('Toán') === 'toán', 'normExact("Toán") should keep the accent, got ' + JSON.stringify(page.normExact('Toán')));
check(page.normExact('MÁ') === 'má', 'normExact("MÁ") should case-fold and keep the accent, got ' + JSON.stringify(page.normExact('MÁ')));
check(page.norm('MÁ') === 'ma', 'norm("MÁ") should fold, got ' + JSON.stringify(page.norm('MÁ')));

// --- 2. capMarks bounds a long mark run and folds nothing ---
const longRun = 'a' + '\u0301'.repeat(40);
const capped = page.capMarks(longRun);
const marks = (capped.match(/\u0301/g) || []).length;
check(marks === 16, 'capMarks should bound a 40-mark run at 16 marks, kept ' + marks);
check(capped.charAt(0) === 'a', 'capMarks must not fold the base letter away');

// --- 3. the Kotlin side: capMarks and normExact say the same thing ---
// capMarks has an expression body whose lambda holds val declarations, so take it as text up to the next doc comment
const ktCap = (() => { const i = kt.indexOf('fun capMarks'); if (i < 0) return ''; const j = kt.indexOf('/**', i); return kt.slice(i, j < 0 ? kt.length : j) })();
const ktExact = fnSlice(kt, 'normExact');
const ktNorm = fnSlice(kt, 'norm');
const capNum = s => { const m = />\s*(\d+)/.exec(s) || /length\s*>\s*(\d+)/.exec(s); return m ? +m[1] : null };
check(capNum(ktCap) === 16, 'Kotlin capMarks should bound the run at 16 marks, found ' + capNum(ktCap));
check(/16/.test(js.slice(js.indexOf('function capMarks'), js.indexOf('function normExact'))),
  'injection.js capMarks should use the same 16-mark cap');
check(ktExact.includes('capMarks('), 'Kotlin normExact must go through capMarks()');
check(ktExact.includes('NFKC'), 'Kotlin normExact must compose with NFKC');
check(!ktExact.includes('foldMarks('), 'Kotlin normExact must not strip accents through foldMarks()');
check(ktExact.indexOf('capMarks(') < ktExact.indexOf('NFKC'), 'Kotlin normExact must cap marks BEFORE normalising (the cap exists to bound NFKC reordering)');
check(ktNorm.includes('foldMarks(') && ktNorm.includes('NFKD'), 'Kotlin norm must fold marks and use NFKD');
check(!ktNorm.includes('capMarks('), 'Kotlin norm folds the marks away, so it needs no cap of its own');

// --- 4. the page script and the filter agree on which characters fold to what ---
const pairs = [['Toán', 'toan'], ['Đặng', 'dang'], ['STRAẞE', 'strasse'], ['ΣΟΦΊΑ', 'σοφια']];
for (const [input, want] of pairs) {
  check(page.norm(input) === want, 'norm(' + JSON.stringify(input) + ') = ' + JSON.stringify(page.norm(input)) + ', want ' + JSON.stringify(want));
}
check(page.normExact('Đặng') === 'đặng', 'normExact("Đặng") should keep the d-stroke, got ' + JSON.stringify(page.normExact('Đặng')));

if (fail.length) { console.log('FAIL jsonfilter-accent-parity-test:\n  ' + fail.join('\n  ')); process.exit(1) }
console.log('PASS jsonfilter-accent-parity-test (fold vs exact, 16-mark cap, both layers)');
