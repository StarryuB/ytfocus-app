// Independent check of JsonPropTest output: every filtered output must JSON.parse, matching cards gone, other cards present.
const fs = require('fs'), path = require('path');
const rows = JSON.parse(fs.readFileSync(process.argv[2] || path.join(__dirname, '../../app/build/jsonprop-corpus.json'), 'utf8'));
let bad = 0;
const ids = (n, s) => { if (Array.isArray(n)) n.forEach(x => ids(x, s)); else if (n && typeof n === 'object') for (const k of Object.keys(n)) { if (k === 'videoId' || k === 'contentId') s.add(n[k]); ids(n[k], s); } };
for (const [i, r] of rows.entries()) {
  let j; try { j = JSON.parse(r.out); } catch (e) { bad++; if (bad < 10) console.log('INVALID', i, String(e).slice(0, 100)); continue; }
  const s = new Set(); ids(j, s);
  for (const g of r.gone) if (s.has(g)) { bad++; if (bad < 10) console.log('NOT REMOVED', i, g); }
  for (const k of r.keep) if (!s.has(k)) { bad++; if (bad < 10) console.log('REMOVED', i, k); }
}
console.log(`jsoncheck docs=${rows.length} bad=${bad}`);
process.exitCode = bad ? 1 : 0;
