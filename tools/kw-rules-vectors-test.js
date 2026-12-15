// Keyword rule vectors, JS side: runs tests/fixtures/kw-rules-vectors.json through the REAL cardBlocked/parseKw of injection.js.
// The same table runs through JsonFilter.Blocker in KeywordRuleVectorsTest.kt, so the page and the JSON filter cannot drift.
// Run: node tools/kw-rules-vectors-test.js   (no jsdom needed: the matcher slice is evaluated on its own)
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyKw');
if (a < 0 || b < 0 || b < a) { console.log('FAIL: the matcher slice of injection.js was not found'); process.exit(1); }
const stubs = 'function arr(x){return Array.isArray(x)?x:[];}var location={pathname:"/",search:""};var LIB_RE=/^$/;' +
  'function ownWatch(){return false;}function onChannelPage(){return false;}function onLibraryPage(){return false;}';
const body = stubs + src.slice(a, b) + '; return {cardBlocked:cardBlocked,norm:norm,parseList:parseList};';
const fx = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/kw-rules-vectors.json'), 'utf8'));
let pass = 0, fail = 0;
const check = (n, ok, extra) => { ok ? pass++ : fail++; if (!ok) console.log(' FAIL', n, extra === undefined ? '' : JSON.stringify(extra)); };
for (const c of fx.cases) {
  const lines = c.lines || [c.kw];
  const o = c.opts || {};
  const cfg = { keywords: lines, hideChannels: [], showKeywords: [], showChannels: [], kw: { word: !!o.word, regex: o.regex !== false, viIy: !!o.viIy } };
  let got, err = null;
  try {
    const m = new Function('CFG', body)(cfg);
    got = !!m.cardBlocked(m.norm(c.title), m.norm(c.channel), false);
  } catch (e) { err = String(e && e.message || e); got = null; }
  check('vector: ' + c.name, err === null && got === c.blocked, { want: c.blocked, got: got, err: err });
}
// the syntax the vectors rely on must be the one the page parses: a refused pattern is not in the list at all
{
  const m = new Function('CFG', body)({ keywords: ['re:[', 're:(a+)+', 'ok'], kw: { word: false, regex: true, viIy: false } });
  const p = m.parseList(['re:[', 're:(a+)+', 'ok']);
  check('an invalid or unsafe pattern is dropped at parse time', p.lit.length === 1 && p.lit[0].text === 'ok' && p.re.length === 0, p);
  const q = m.parseList(['#@Chan A', 'x', 're:^y']);
  check('scoped lines land in the scoped lists', q.lit.length === 0 && q.scoped.length === 1 && q.reScoped.length === 1, { scoped: q.scoped.length, reScoped: q.reScoped.length });
  const r = m.parseList(Array.from({ length: 60 }, (_, i) => 're:^a' + i));
  check('regex lines are capped at 50', r.re.length === 50, r.re.length);
}
console.log(fail ? `FAIL ${fail} of ${pass + fail} checks` : `OK ${pass} checks`);
process.exit(fail ? 1 : 0);
