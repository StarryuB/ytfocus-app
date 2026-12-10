// JS side of tests/fixtures/channel-match-vectors.json. Kotlin: ChannelMatchVectorsTest reads the same file. Run: node tools/channel-match-vectors-test.js
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) + '; return {chanKw,kwMatches,norm};')();
const V = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/channel-match-vectors.json'), 'utf8'));
let fail = 0;
for (const v of V.match) {
  let got;
  try { const h = E.norm(v.channel); got = !!v.channel && E.chanKw(v.chs).some(k => E.kwMatches(k, h)); }
  catch (e) { fail++; console.log('FAIL threw ' + e + ' for ' + JSON.stringify(v.chs)); continue; }
  if (got !== v.match) { fail++; console.log('FAIL chs=' + JSON.stringify(v.chs) + ' channel=' + JSON.stringify(v.channel) + ' got=' + got + ' want=' + v.match); }
}
console.log('channel-match-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + V.match.length + ' vectors)');
process.exitCode = fail ? 1 : 0;
