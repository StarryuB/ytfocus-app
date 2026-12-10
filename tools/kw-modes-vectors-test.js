// JS side of tests/fixtures/kw-modes-vectors.json. Kotlin: KwModesVectorsTest reads the same file. A keyword is plain text: nothing a user types may throw or act as a pattern.
// Run: node tools/kw-modes-vectors-test.js
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) + '; return {parseKw,kwMatches,norm};')();
const V = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/kw-modes-vectors.json'), 'utf8'));
let fail = 0;
for (const v of V.match) {
  let got;
  try { const h = E.norm(v.title); got = v.kws.some(kw => { const k = E.parseKw(kw); return !!k && E.kwMatches(k, h); }); }
  catch (e) { fail++; console.log('FAIL threw ' + e + ' for ' + JSON.stringify(v.kws)); continue; }
  if (got !== v.hit) { fail++; console.log('FAIL kws=' + JSON.stringify(v.kws.map(k => k.length > 20 ? k.slice(0, 6) + '...(' + k.length + ')' : k)) + ' title=' + JSON.stringify(v.title.length > 30 ? v.title.slice(0, 8) + '...(' + v.title.length + ')' : v.title) + ' got=' + got + ' want=' + v.hit); }
}
console.log('kw-modes-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + V.match.length + ' vectors)');
process.exitCode = fail ? 1 : 0;
