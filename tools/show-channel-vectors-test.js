// JS side of tests/fixtures/show-channel-vectors.json (hideKeywords/hideChannels/showKeywords/showChannels). Kotlin: ShowChannelVectorsTest. Run: node tools/show-channel-vectors-test.js
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyKw');
const mk = cfg => new Function('CFG', 'function arr(x){return Array.isArray(x)?x:[];}var location={pathname:"/",search:""};var LIB_RE=/^$/;function ownWatch(){return false;}function onChannelPage(){return false;}function onLibraryPage(){return false;}' + src.slice(a, b) + '; return {cardBlocked:cardBlocked,norm:norm};')(cfg);
const V = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/show-channel-vectors.json'), 'utf8'));
let fail = 0;
for (const v of V.cases) {
  let got;
  try { const m = mk({ keywords: v.hk, hideChannels: v.hc, showKeywords: v.sk, showChannels: v.sc }); got = !!m.cardBlocked(m.norm(v.title), m.norm(v.channel), v.exempt); }
  catch (e) { fail++; console.log('FAIL threw ' + e + ' ' + JSON.stringify(v)); continue; }
  if (got !== v.blocked) { fail++; console.log('FAIL ' + JSON.stringify(v) + ' got=' + got); }
}
console.log('show-channel-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + V.cases.length + ' vectors)');
process.exitCode = fail ? 1 : 0;
