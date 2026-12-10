// Preset sweep, certain wrong calls (RED-first). Real injection.js matcher + the REAL filters/filters.json drama preset.
// Usage: node tests/dom-regression/preset-sweep-wrong-test.mjs
import fs from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const ix = s => { const i = src.indexOf(s); if (i < 0) { console.error('FAIL slice', s); process.exit(2); } return i; };
const a = ix('/* ---------- text normalization'), b = ix('  var kws = arr(CFG.keywords)'), c0 = ix('  function kwMatches('), c1 = ix('  /* Many keywords: one Aho-Corasick');
const J = new Function('CFG', 'arr', src.slice(a, b) + src.slice(c0, c1) + 'return { norm: norm, parseKw: parseKw, kwMatches: kwMatches };')({}, x => x);
const P = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).presets;
const hides = (id, t, c = '') => { const ks = P.find(p => p.id === id).keywords.map(J.parseKw).filter(Boolean); const nt = J.norm(t), nc = J.norm(c); return ks.some(k => J.kwMatches(k, nt) || (nc && J.kwMatches(k, nc))); };
// [preset, title, channel, hidden?, why]
const T = [
 ['drama', 'Tesla Roadster MỚI: Phản ứng chân thật của tôi', 'Marques Brownlee và Auto Focus', 0, 'REAL card (MKBHD): a car review, not drama'],
 ['drama', 'Phản ứng hóa học của natri với nước', '', 0, 'chemistry'],
 ['drama', 'Phản ứng phụ của thuốc kháng sinh', '', 0, 'medicine'],
 ['drama', 'Phản ứng của cư dân mạng về vụ việc', '', 1, 'drama: still hidden'],
 ['drama', 'Phản ứng của dân mạng sau phát ngôn', '', 1, 'drama: still hidden'],
 ['drama', 'Phản ứng gay gắt khi lộ clip', '', 1, 'drama: still hidden'],
 ['drama', 'Dân mạng phản ứng dữ dội', '', 1, 'drama: still hidden'],
 ['drama', 'Reaction to the finale', '', 1, 'EN reaction keeps hiding (unchanged)'],
];
let bad = 0; for (const [p, t, c, want, why] of T) { const got = hides(p, t, c) ? 1 : 0; if (got !== want) { bad++; console.log(`FAIL ${p} ${JSON.stringify(t)}: want ${want ? 'hidden' : 'kept'}, got ${got ? 'hidden' : 'kept'} -- ${why}`); } }
console.log(bad ? `FAIL ${bad}` : `ALL PASS (${T.length})`); process.exit(bad ? 1 : 0);
