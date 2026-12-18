// JS side of tests/fixtures/keyword-box-vectors.json. The keyword box and its limits are Kotlin (KeywordText); JS checks what it can:
// (1) every pair that dedupe merges is ONE keyword to the filter (same parseKw result), (2) every stored line / pair member parses without throwing and
// matches itself (NFC vs NFD of the same text hide the same title). Kotlin side: KeywordBoxVectorsTest. Run: node tools/keyword-box-vectors-test.js
const fs = require('fs'), path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) + '; return {parseKw,kwMatches,norm,normExact};')();
const V = JSON.parse(fs.readFileSync(path.join(__dirname, '../tests/fixtures/keyword-box-vectors.json'), 'utf8'));
let fail = 0; const bad = m => { fail++; console.log('FAIL ' + m); };
for (const p of V.dedupe) {
  try {
    const ka = E.parseKw(p.a), kb = E.parseKw(p.b);
    if (p.dup && JSON.stringify(ka) !== JSON.stringify(kb)) bad('dedupe merges ' + JSON.stringify([p.a, p.b]) + ' but the filter reads them differently: ' + JSON.stringify([ka, kb]));
    if (ka && !/[\^!=]/.test(p.a) && !E.kwMatches(ka, E.norm(p.a), E.normExact(p.a))) bad('keyword does not match its own text ' + JSON.stringify(p.a));
    if (p.dup && ka && !E.kwMatches(ka, E.norm(p.b), E.normExact(p.b))) bad('merged pair does not match each other ' + JSON.stringify([p.a, p.b]));
  } catch (e) { bad('threw ' + e + ' for ' + JSON.stringify(p)); }
}
for (const l of V.lines) for (const s of l.lines) {
  try { const k = E.parseKw(s); if (k && s.indexOf('\u0007') < 0 && s.indexOf('\u001f') < 0 && !E.kwMatches(k, E.norm(s), E.normExact(s)) && E.norm(s).trim()) bad('stored line does not match itself: ' + JSON.stringify(s.slice(0, 30)) + ' len ' + s.length); }
  catch (e) { bad('threw ' + e + ' for line of length ' + s.length); }
}
for (const g of V.big) { /* a pasted 1M-char line must not hang or throw the keyword parser even before the box cuts it */
  const s = (g.rep + g.sep).repeat(Math.min(g.n, 300000)); const t0 = Date.now();
  try { E.parseKw(s); } catch (e) { bad('threw on big ' + JSON.stringify(g.rep)); }
  if (Date.now() - t0 > 5000) bad('parseKw slow ' + (Date.now() - t0) + ' ms on big ' + JSON.stringify(g.rep));
}
console.log('keyword-box-vectors-test ' + (fail ? fail + ' FAILED' : 'ok') + ' (' + V.lines.length + ' lines, ' + V.big.length + ' big, ' + V.dedupe.length + ' dedupe)');
process.exitCode = fail ? 1 : 0;
