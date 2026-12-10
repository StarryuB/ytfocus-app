// Preset quality vs REAL titles. REAL filters/filters.json presets + REAL injection.js matcher over every video title/channel in tests/fixtures (real captures only).
// Usage: node tests/dom-regression/preset-quality-audit.mjs [--json]. Ground truth does not exist for the corpus: ORACLES below are independent keyword regexes written for this audit
// (broad, not the preset lists), so "miss" = the oracle says on-topic and the preset does not catch it. Read the examples, the oracle is a heuristic.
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
const strip = s => s.normalize('NFD').replace(/\p{M}/gu, '').replace(/[đĐ]/g, 'd').toLowerCase();
const ORACLE = {
  code: /\b(python|kotlin|java|javascript|typescript|programming|programmer|coding|compiler|algorithm|software|developer|rust|golang|c\+\+|c#|html|css|linux|database|sql|android|api|framework|react|git|debug|function|variable|data structure|code)\b/,
  study: /\b(lecture|course|tutorial|lesson|explained|learn|learning|how to|math|physics|chemistry|calculus|algebra|geometry|exam|study|university|school|education|khoa hoc|bai giang|toan|hoc)\b/,
  games: /\b(game|games|gaming|gameplay|minecraft|fortnite|roblox|pubg|playthrough|walkthrough|speedrun|let's play|esports|steam|ps5|xbox|nintendo|boss fight)\b/,
  drama: /\b(drama|prank|clickbait|reaction|reacts|scandal|exposed|beef|roast|you won't believe|gone wrong|shocking)\b/
};
const rep = {}; const ex = (l, n = 10) => l.slice(0, n).map(c => `${c.id} | ${c.t.slice(0, 70)} | ${c.c.slice(0, 28)}`);
for (const p of presets) {
  const m = build(p.show ? { showKeywords: p.keywords } : { keywords: p.keywords });
  const caught = c => p.show ? !m.cardBlocked(m.norm(c.t), m.norm(c.c), false) : m.cardBlocked(m.norm(c.t), m.norm(c.c), false); // "caught" = the preset treats it as on-topic (Show keeps / Hide hides)
  const on = c => ORACLE[p.id].test(strip(c.t + ' ' + c.c));
  const hit = corpus.filter(caught), oracleYes = corpus.filter(on);
  const falseCatch = hit.filter(c => !on(c)), miss = oracleYes.filter(c => !caught(c));
  rep[p.id] = { show: p.show, n: corpus.length, hit: hit.length, oracleYes: oracleYes.length, falseCatch: falseCatch.length, miss: miss.length, falseCatchEx: ex(falseCatch), missEx: ex(miss) };
  // per keyword: how many corpus cards it alone catches that the oracle calls off-topic
  const perKw = p.keywords.map(k => { const mk = build({ keywords: [k] }); const h = corpus.filter(c => mk.cardBlocked(mk.norm(c.t), mk.norm(c.c), false)); return { k, hits: h.length, off: h.filter(c => !on(c)).length }; }).filter(x => x.hits);
  rep[p.id].perKw = perKw.sort((x, y) => y.off - x.off || y.hits - x.hits).slice(0, 8);
}
if (process.argv.includes('--json')) { console.log(JSON.stringify(rep, null, 1)); process.exit(0); }
console.log(`corpus: ${corpus.length} distinct video cards (id+title) from ${used.length} real files; channel known for ${corpus.filter(c => c.c).length}`);
console.log('| preset | kind | corpus | preset catches | oracle on-topic | catches but oracle off-topic ("false catch") | oracle on-topic but preset misses ("miss") |\n|---|---|---|---|---|---|---|');
for (const [id, r] of Object.entries(rep)) console.log(`| ${id} | ${r.show ? 'Show-only' : 'Hide'} | ${r.n} | ${r.hit} | ${r.oracleYes} | ${r.falseCatch} (${(100 * r.falseCatch / Math.max(1, r.hit)).toFixed(0)}% of catches) | ${r.miss} (${(100 * r.miss / Math.max(1, r.oracleYes)).toFixed(0)}% of oracle) |`);
for (const [id, r] of Object.entries(rep)) { console.log(`\n## ${id}: false catch examples (id | title | channel)`); r.falseCatchEx.forEach(x => console.log('  ' + x)); console.log(`## ${id}: miss examples`); r.missEx.forEach(x => console.log('  ' + x)); console.log(`## ${id}: keywords with most false catches (kw: hits / off-topic)`); r.perKw.forEach(x => console.log(`  ${x.k.slice(0, 40)}: ${x.hits} / ${x.off}`)); }
