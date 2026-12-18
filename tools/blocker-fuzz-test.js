// Differential fuzz, JS side: runs the real cardBlocked from injection.js on tests/fixtures/blocker-fuzz.json.
// --write fills "blocked" (the JS answer, which BlockerFuzzTest.kt must reproduce). Default: checks the file still equals what injection.js says.
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyKw');
/* the page hands cardBlocked both forms of a text (folded + accents kept); this harness does the same, so the answers
   in the fixture are the page's answers, not a folded-only approximation */
const body = 'function arr(x){return Array.isArray(x)?x:[];}var location={pathname:"/",search:""};var LIB_RE=/^$/;function ownWatch(){return false;}function onChannelPage(){return false;}function onLibraryPage(){return false;}' + src.slice(a, b) + '; return {cardBlocked:cardBlocked,norm:norm,normExact:typeof normExact==="function"?normExact:null};';
const fi = process.argv.indexOf('--file');
const f = fi > 0 ? process.argv[fi + 1] : path.join(__dirname, '../tests/fixtures/blocker-fuzz.json');
const V = JSON.parse(fs.readFileSync(f, 'utf8'));
let fail = 0, thrown = 0, blockedN = 0;
for (const v of V.cases) {
  let got;
  try {
    const m = new Function('CFG', body)({ keywords: v.hk, hideChannels: v.hc, showKeywords: v.sk, showChannels: v.sc });
    const hay = x => m.normExact ? { f: m.norm(x), e: m.normExact(x) } : m.norm(x);
    got = !!m.cardBlocked(hay(v.title || ''), hay(v.channel || ''), v.exempt);
  }
  catch (e) { thrown++; got = null; }
  if (got) blockedN++;
  if (process.argv.includes('--write')) v.blocked = got; else if (v.blocked !== got) fail++;
}
if (process.argv.includes('--write')) fs.writeFileSync(f, JSON.stringify(V));
console.log('blocker-fuzz-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + V.cases.length + ' cases, ' + blockedN + ' blocked, ' + thrown + ' threw in JS)');
process.exitCode = fail || thrown ? 1 : 0;
