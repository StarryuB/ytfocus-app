// Preset sweep over the real corpus: for EVERY preset in filters/filters.json, list every card it catches (Hide preset: hidden; Show preset: kept) with the keyword that did it, for a manual right/wrong call.
// Usage: node tests/dom-regression/preset-sweep.mjs [--tsv FILE] [--all]   (--all also lists the cards a Show preset hides)
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const ix = s => { const i = src.indexOf(s); if (i < 0) { console.error('FAIL slice', s); process.exit(2); } return i; };
const a = ix('/* ---------- text normalization'), b = ix('  var kws = arr(CFG.keywords)'), c0 = ix('  function kwMatches('), c1 = ix('  /* Many keywords: one Aho-Corasick');
const J = new Function('CFG', 'arr', src.slice(a, b) + src.slice(c0, c1) + 'return { norm: norm, parseKw: parseKw, kwMatches: kwMatches };')({}, x => x);
const text = o => !o ? '' : typeof o === 'string' ? o : o.simpleText || (Array.isArray(o.runs) ? o.runs.map(r => r.text || '').join('') : '') || o.content || '';
const lockCh = o => { try { return o.metadata.lockupMetadataViewModel.metadata.contentMetadataViewModel.metadataRows[0].metadataParts[0].text.content || ''; } catch { return ''; } };
const cards = new Map();
const walk = o => { if (Array.isArray(o)) { o.forEach(walk); return; } if (!o || typeof o !== 'object') return; const id = typeof o.videoId === 'string' ? o.videoId : (o.contentType === 'LOCKUP_CONTENT_TYPE_VIDEO' ? o.contentId : null);
  if (id) { let t = text(o.title) || text(o.headline); try { t = t || o.metadata.lockupMetadataViewModel.title.content; } catch {} const c = (text(o.ownerText) || text(o.shortBylineText) || text(o.longBylineText) || text(o.bylineText) || lockCh(o)).trim(); if (t && t.trim() && t.length < 300) cards.set(id + '|' + t.trim(), { id, t: t.trim(), c }); } for (const k in o) walk(o[k]); };
const dir = path.join(root, 'tests/fixtures/json-corpus');
for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.json.gz'))) { try { walk(JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(dir, f))).toString('utf8'))); } catch {} }
try { walk(JSON.parse(fs.readFileSync(path.join(root, 'tests/fixtures/real-card-parity.json'), 'utf8'))); } catch {}
const ti = process.argv.indexOf('--tsv'); if (ti > 0) for (const line of fs.readFileSync(process.argv[ti + 1], 'utf8').split('\n')) { if (!line || line[0] === '#') continue; const f = line.split('\t'); if (f.length >= 6) cards.set(f[3] + '|' + f[4], { id: f[3], t: f[4], c: f[5] }); }
const corpus = [...cards.values()];
const presets = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).presets;
console.log(`corpus ${corpus.length} cards; presets in filters.json: ${presets.map(p => p.id + (p.show ? '(show)' : '(hide)')).join(', ')}`);
for (const p of presets) {
  const kws = p.keywords.map(k => ({ k, p: J.parseKw(k) })).filter(x => x.p);
  const by = c => { const nt = J.norm(c.t), nc = J.norm(c.c); return kws.filter(x => (nt && J.kwMatches(x.p, nt)) || (nc && J.kwMatches(x.p, nc))).map(x => x.k); };
  const rows = corpus.map(c => ({ c, by: by(c) })); const hit = rows.filter(r => r.by.length);
  console.log(`\n== ${p.id} (${p.show ? 'Show-only: a hit keeps the card' : 'Hide: a hit hides the card'}); keywords ${p.keywords.length}; cards caught ${hit.length} of ${corpus.length}; ${p.show ? 'hidden by the preset ' + (corpus.length - hit.length) : 'hidden ' + hit.length}`);
  for (const r of (p.show && !process.argv.includes('--all') ? hit : hit)) console.log(`  ${r.c.id} | ${r.c.t.slice(0, 80)} | ${r.c.c.slice(0, 26)} | by: ${r.by.slice(0, 3).join(' ; ')}`);
}
