// (shared corpus walker of preset-quality-audit.mjs)
// Evidence test: preset keyword changes must catch the wanted real cards and NOTHING else on the real corpus (no new false hide / false keep).
// baseline = what each preset caught before the change (preset-quality-baseline.json, ids of real cards). WANT = cards a human judged on-topic that the old lists missed.
// Run: node tests/dom-regression/preset-quality-evidence-test.mjs [--write-baseline]
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const ix = s => { const i = src.indexOf(s); if (i < 0) { console.error('FAIL slice', s); process.exit(2); } return i; };
const a = ix('/* ---------- text normalization'), ob = ix('  function onChannelPage()'), cb = ix('  function cardBlocked('), cbe = ix('  function anyKw(hayNorm)');
const body = src.slice(a, ob) + src.slice(cb, cbe) + 'return { norm: norm, cardBlocked: cardBlocked };';
const build = CFG => new Function('CFG', 'arr', 'ownWatch', 'onChannelPage', 'onLibraryPage', body)(CFG, x => (Array.isArray(x) ? x : []), () => false, () => false, () => false);
const text = o => !o ? '' : typeof o === 'string' ? o : o.simpleText || (Array.isArray(o.runs) ? o.runs.map(r => r.text || '').join('') : '') || o.content || '';
const cards = new Map();
const lockCh = o => { try { return o.metadata.lockupMetadataViewModel.metadata.contentMetadataViewModel.metadataRows[0].metadataParts[0].text.content || ''; } catch { return ''; } };
const walk = o => { if (Array.isArray(o)) { o.forEach(walk); return; } if (!o || typeof o !== 'object') return;
  let id = typeof o.videoId === 'string' ? o.videoId : (o.contentType === 'LOCKUP_CONTENT_TYPE_VIDEO' ? o.contentId : null);
  if (id) { let t = text(o.title) || text(o.headline); try { t = t || o.metadata.lockupMetadataViewModel.title.content; } catch {} const c = text(o.ownerText) || text(o.shortBylineText) || text(o.longBylineText) || text(o.bylineText) || lockCh(o);
    if (t && t.trim() && t.length < 300) { const k = id + '|' + t.trim(); if (!cards.has(k) || (c && !cards.get(k).c)) cards.set(k, { id, t: t.trim(), c: (c || '').trim() }); } }
  for (const k in o) walk(o[k]); };
const dir = path.join(root, 'tests/fixtures/json-corpus'); const used = [];
for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.json.gz'))) { try { walk(JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(dir, f))).toString('utf8'))); used.push(f); } catch {} }
for (const f of ['real-card-parity.json']) { try { walk(JSON.parse(fs.readFileSync(path.join(root, 'tests/fixtures', f), 'utf8'))); used.push(f); } catch {} }
const corpus = [...cards.values()];

const presets = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).presets;
const caught = {}; for (const p of presets) { const m = build(p.show ? { showKeywords: p.keywords } : { keywords: p.keywords }); caught[p.id] = corpus.filter(c => p.show ? !m.cardBlocked(m.norm(c.t), m.norm(c.c), false) : m.cardBlocked(m.norm(c.t), m.norm(c.c), false)).map(c => c.id).sort(); }
const bfile = path.join(root, 'tests/dom-regression/preset-quality-baseline.json');
if (process.argv.includes('--write-baseline')) { fs.writeFileSync(bfile, JSON.stringify(caught, null, 1)); console.log('baseline written', Object.fromEntries(Object.entries(caught).map(([k, v]) => [k, v.length]))); process.exit(0); }
const base = JSON.parse(fs.readFileSync(bfile, 'utf8'));
const WANT = { code: ['qbsb9DpdZ6s', 'RQWpF2Gb-gU'], study: ['WUvTyaaNkzM', 'aHXganS0bGY'], games: ['IX6LI83QXiw', 'WHfXvZSYszo', 'wpnb9mJ83SU', 'F2qMcrK4KY0'], drama: [] };
let bad = 0; const say = (ok, m) => { if (!ok) bad++; console.log((ok ? 'PASS ' : 'FAIL ') + m); };
for (const id of Object.keys(base)) {
  const want = new Set(base[id].concat(WANT[id] || [])); const now = new Set(caught[id]);
  for (const w of WANT[id] || []) say(now.has(w), `${id}: catches wanted real card ${w}`);
  const extra = [...now].filter(x => !want.has(x)), lost = [...want].filter(x => !now.has(x) && !(WANT[id] || []).includes(x));
  say(extra.length === 0, `${id}: no new catch beyond baseline+wanted ${extra.length ? 'EXTRA: ' + extra.join(',') : ''}`); say(lost.length === 0, `${id}: nothing lost ${lost.length ? lost.join(',') : ''}`);
}
console.log(bad ? 'FAILED ' + bad : 'ALL PASS'); process.exit(bad ? 1 : 0);
