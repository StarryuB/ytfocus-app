// Kotlin / JS parity for the Vietnamese keyword fuzz: replays the files ImeViFuzzTest writes (app/build/ime-vi-corpus.json, app/build/ime-vi-norm.json)
// through injection.js. Usage: node tools/fuzz/ime-vi-compare.js [corpus.json norm.json]
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) + '; return {parseKw,kwMatches,norm};')();
const corpus = JSON.parse(fs.readFileSync(process.argv[2] || path.join(__dirname, '../../app/build/ime-vi-corpus.json'), 'utf8'));
const norms = JSON.parse(fs.readFileSync(process.argv[3] || path.join(__dirname, '../../app/build/ime-vi-norm.json'), 'utf8'));
let diff = 0; const shown = [];
const cp = s => Array.from(s).map(c => c.codePointAt(0).toString(16)).join(' ');
for (const [k, t, jvm] of corpus) {
  let js; try { const kw = E.parseKw(k); js = kw === null ? -1 : (E.kwMatches(kw, E.norm(t)) ? 1 : 0); } catch (e) { js = 'throw ' + e; }
  if (js !== jvm) { diff++; if (shown.length < 15) shown.push('MATCH ' + JSON.stringify({ k: cp(k), t: cp(t), jvm, js })); }
}
let ndiff = 0;
for (const [s, jvm] of norms) {
  let js; try { js = E.norm(s); } catch (e) { js = 'throw ' + e; }
  if (js !== jvm) { ndiff++; if (shown.length < 30) shown.push('NORM ' + JSON.stringify({ s: cp(s), jvm: cp(jvm), js: cp(js) })); }
}
console.log(`ime-vi-compare match=${corpus.length} diff=${diff} norm=${norms.length} diff=${ndiff}`);
shown.forEach(x => console.log(x));
process.exitCode = diff || ndiff ? 1 : 0;
