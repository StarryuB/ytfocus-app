// Apostrophe word-boundary model. Runs the REAL norm() and wordHit() sliced out of injection.js.
// Rule under test: ' and U+2019 are word SEPARATORS (not letters), so "=dev" matches "DEV's". Kotlin mirrors it (JsonFilter.isWordCp / wordHit).
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
const here = path.dirname(fileURLToPath(import.meta.url));
const src = fs.readFileSync(path.join(here, '../../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('/* ---------- text normalization');
const k = src.indexOf('  var kws = arr(CFG.keywords)');
const l = src.indexOf('  var LN_RE =');
const endMark = src.indexOf('function wordHit(text, hay)');
const b = src.indexOf('\n  }\n', endMark) + 4;
if (a < 0 || k < a || l < k || endMark < l) { console.error('FAIL cannot slice injection.js'); process.exit(2); }
const arr = x => (Array.isArray(x) ? x : []);
const api = new Function('arr', src.slice(a, k) + src.slice(l, b) + '; return { norm: norm, wordHit: wordHit };')(arr);
// [haystack, keyword text (after "="), expected]
const CASES = [
  ["DEV's Expertise", 'dev', true],
  ["dev's", 'dev', true],
  ["dev's", 's', true],
  ["devs", 'dev', false],
  ["don't stop", 'dont', false],
  ["don't stop", 'don', true],
  ["don't stop", 't', true],
  ["l'\u00e9t\u00e9", 'l', true],
  ["l'\u00e9t\u00e9", 'ete', true],
  ["l'\u00e9t\u00e9", 'lete', false],
  ["O'Reilly", 'reilly', true],
  ["O'Reilly", 'o', true],
  ["O'Reilly", 'oreilly', false],
  ["DEV\u2019s Expertise", 'dev', true],
  ["DEV\u2019s Expertise", "dev's", true],
  ["O\u2019Reilly", 'reilly', true],
  ["dev_ops", 'dev', true],
  ["dev-ops", 'dev', true],
  ["devops", 'dev', false],
];
let bad = 0;
for (const [hay, kw, want] of CASES) {
  const got = api.wordHit(api.norm(kw), api.norm(hay));
  if (got !== want) { bad++; console.log('FAIL', JSON.stringify(hay), '=' + kw, 'want', want, 'got', got); }
}
console.log(bad ? 'FAILED ' + bad + '/' + CASES.length : 'OK ' + CASES.length + ' cases');
process.exit(bad ? 1 : 0);
