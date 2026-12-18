// JS side of tests/fixtures/ime-vi-vectors.json ("match" section). Kotlin: ImeViVectorsTest reads the same file. Run: node tools/ime-vi-vectors-test.js
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) + '; return {parseKw,kwMatches,norm,normExact};')();
const V = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/ime-vi-vectors.json'), 'utf8'));
let fail = 0;
for (const v of V.match) {
  const k = E.parseKw(v.kw); const got = !!k && E.kwMatches(k, E.norm(v.title), E.normExact(v.title));
  if (got !== v.hit) { fail++; console.log('FAIL match kw=' + JSON.stringify(v.kw) + ' title=' + JSON.stringify(v.title) + ' got=' + got + ' want=' + v.hit); }
}
console.log('ime-vi-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + V.match.length + ' match vectors)');
process.exitCode = fail ? 1 : 0;
