// JS side of tests/fixtures/topics-store-vectors.json. JS never sees topics, only the 4 compiled lists: this feeds the expected compiled lists and cards of each scenario
// to the real cardBlocked (injection.js), and checks the lists parse. Kotlin: TopicsStoreVectorsTest does the store ops and Topics.compile. Run: node tools/topics-store-vectors-test.js
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyKw');
const body = 'function arr(x){return Array.isArray(x)?x:[];}var location={pathname:"/",search:""};var LIB_RE=/^$/;function ownWatch(){return false;}function onChannelPage(){return false;}function onLibraryPage(){return false;}' + src.slice(a, b) + '; return {cardBlocked:cardBlocked,norm:norm};';
const V = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/topics-store-vectors.json'), 'utf8'));
let fail = 0, n = 0;
for (const s of V.scenarios) {
  if (!s.compiled || !s.cards) continue;
  let m; try { m = new Function('CFG', body)({ keywords: s.compiled.keywords, hideChannels: s.compiled.hideChannels, showKeywords: s.compiled.showKeywords, showChannels: s.compiled.showChannels }); }
  catch (e) { fail++; console.log('FAIL threw ' + e + ' in ' + s.name); continue; }
  for (const c of s.cards) { n++; const got = !!m.cardBlocked(m.norm(c.title), m.norm(c.channel), false); if (got !== c.blocked) { fail++; console.log('FAIL ' + s.name + ': ' + JSON.stringify(c) + ' got=' + got); } }
}
console.log('topics-store-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + V.scenarios.length + ' scenarios, ' + n + ' cards)');
process.exitCode = fail ? 1 : 0;
