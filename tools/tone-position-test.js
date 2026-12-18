// Vietnamese writes the tone mark of a diphthong in two places, and both are correct: "hoà" / "hòa", "khoẻ" / "khỏe",
// "thuỷ" / "thủy". A keyword in one spelling must match a title in the other. This is NOT the accent rule (an accented
// keyword still matches its own accents only) and NOT accent folding: the same tone, only its position on the pair.
//
// Scope, as the owner set it (2026-12-17): only the pairs whose spelling really varies, both directions, and nothing
// else. A different tone still misses, and an unaccented keyword still matches every variant through the fold form.
//
// Usage: NODE_PATH=<jsdom> node tools/tone-position-test.js      (INJ=<path> to test another injection.js)
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(process.env.INJ || path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) +
  '; return {parseKw:parseKw,kwMatches:kwMatches,norm:norm,normExact:typeof normExact==="function"?normExact:null};')();
const fail = [];
const check = (cond, what) => { if (!cond) fail.push(what) };
const hit = (kw, title) => { const k = E.parseKw(kw); return !!k && E.kwMatches(k, E.norm(title), E.normExact(title)); };

// 1. both spellings must fold to the same exact form
for (const [x, y] of [['hoà', 'hòa'], ['khoẻ', 'khỏe'], ['thuỷ', 'thủy'], ['Hoà Bình', 'Hòa Bình'], ['KHOẺ', 'KHỎE']]) {
  check(E.normExact(x) === E.normExact(y), 'normExact(' + JSON.stringify(x) + ') = ' + JSON.stringify(E.normExact(x)) +
    ' but normExact(' + JSON.stringify(y) + ') = ' + JSON.stringify(E.normExact(y)));
}

// 2. a keyword in one spelling hides a title in the other, both directions, both cases
const pairs = [
  ['hoà bình', 'Hòa Bình'], ['hòa bình', 'Hoà Bình'], ['hoà bình', 'hoà bình'], ['hòa', 'HOÀ'],
  ['khoẻ', 'khỏe mạnh'], ['khỏe', 'khoẻ mạnh'],
  ['thuỷ', 'thủy tinh'], ['thủy', 'thuỷ tinh'],
];
for (const [kw, title] of pairs) check(hit(kw, title) === true, 'kw ' + JSON.stringify(kw) + ' does not match title ' + JSON.stringify(title));

// 3. what must NOT move: a different tone, an unaccented title for an accented keyword, and a pair the rule leaves alone
check(hit('thuỷ', 'thuý tinh') === false, 'kw "thuỷ" matched "thuý" (a different tone must still miss)');
check(hit('khoẻ', 'khoẹ') === false, 'kw "khoẻ" matched "khoẹ" (a different tone must still miss)');
check(hit('hoà', 'hoa') === false, 'kw "hoà" matched the unaccented "hoa" (accent rule: accented keyword keeps its accents)');
check(hit('hoà', 'hòa bình xa') === true, 'kw "hoà" did not match "hòa bình xa" (substring of the other spelling)');
check(hit('hoà', 'hà nội') === false, 'kw "hoà" matched "hà nội"');
// the unaccented keyword still folds every variant (the other half of the accent rule)
check(hit('hoa binh', 'Hoà Bình') === true, 'unaccented "hoa binh" did not match "Hoà Bình"');
check(hit('thuy tinh', 'thuỷ tinh') === true, 'unaccented "thuy tinh" did not match "thuỷ tinh"');

if (fail.length) { console.log('FAIL tone-position-test:\n  ' + fail.join('\n  ')); process.exit(1) }
console.log('PASS tone-position-test (3 pairs both directions, 7 must-not-move cases)');
