// Invariant 6: replay the corpus dumped by PropKwTest (app/build/prop-corpus.json) through injection.js; JVM and JS must agree.
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) + '; return {parseKw,kwMatches,norm};')();
const rows = JSON.parse(fs.readFileSync(process.argv[2] || path.join(__dirname, '../../app/build/prop-corpus.json'), 'utf8'));
let diff = 0, ok = 0, t0 = Date.now();
const shown = [];
for (const [k, t, jvm] of rows) {
  let js;
  try { const kw = E.parseKw(k); js = kw === null ? -1 : (E.kwMatches(kw, E.norm(t)) ? 1 : 0); } catch (e) { js = 'throw ' + e; }
  if (js === jvm) ok++; else { diff++; if (shown.length < 15) shown.push(JSON.stringify({ k, t, jvm, js })); }
}
console.log(`propcompare cases=${rows.length} same=${ok} diff=${diff} ${Date.now() - t0}ms`);
shown.forEach(s => console.log('DIFF ' + s));
process.exitCode = diff ? 1 : 0;
