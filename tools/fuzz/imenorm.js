// Replays app/build/ime-norm-corpus.json (written by ImeNormFuzzTest) through injection.js norm() and compares with the Kotlin result.
// usage: node tools/fuzz/imenorm.js [corpus.json] [injection.js]   exit 1 on any difference or throw
const fs = require('fs');
const cf = process.argv[2] || 'app/build/ime-norm-corpus.json';
const jf = process.argv[3] || 'app/src/main/assets/injection.js';
const src = fs.readFileSync(jf, 'utf8');
const a = src.indexOf('  function norm(s) {'), b = src.indexOf('  /* ---------- keyword parsing');
if (a < 0 || b < a) { console.log('norm() not found in ' + jf); process.exit(2); }
const norm = new Function(src.slice(a, b) + ';return norm;')();
const rows = JSON.parse(fs.readFileSync(cf, 'utf8'));
const hex = s => Array.from(s).map(c => c.codePointAt(0).toString(16)).join(' ');
let diff = 0, thr = 0; const ex = [];
for (const [s, k] of rows) {
  let j; try { j = norm(s); } catch (e) { thr++; continue; }
  if (j !== k) { diff++; if (ex.length < 10) ex.push('in=' + hex(s) + '\n  kt=' + hex(k) + '\n  js=' + hex(j)); }
}
console.log('rows', rows.length, 'jsThrown', thr, 'kotlinVsJsDiff', diff); ex.forEach(x => console.log(x));
process.exit(diff || thr ? 1 : 0);
