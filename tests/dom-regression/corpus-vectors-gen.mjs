// Seeded keyword vectors over real youtubei JSON (unauthenticated captures) with an independent oracle (plain JS, no JsonFilter code).
// Output: tests/fixtures/json-corpus/*.json.gz (visitorData scrubbed) and tests/fixtures/json-corpus-vectors.json.
// Run: node corpus-vectors-gen.mjs [CAPDIR=/data/ytfocus/wire-captures] ; read by app/src/test/.../inject/JsonCorpusTest.kt (NOT COMPILED, NOT RUN).
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'; import zlib from 'node:zlib';
const CAP = process.argv[2] || '/data/ytfocus/wire-captures'; const R = new URL('../../', import.meta.url).pathname;
const FILES = ['api-mob-next', 'api-mob-next-cont0', 'api-mob-search', 'api-mob-browse-channel', 'api-desk-next', 'api-desk-next-cont1', 'api-desk-search'];
const SEEDS = 24;
const MODEL = new Set(['lockupViewModel', 'shortsLockupViewModel', 'videoRenderer', 'videoWithContextRenderer', 'compactVideoRenderer', 'endScreenVideoRenderer']);
const CHAN_KEYS = ['bylineText', 'ownerText', 'longBylineText', 'shortBylineText', 'subtitle'];
const scrubIp = t => { for (const ip of new Set([...t.matchAll(/(?:[?&]ip=|remoteHost":")(\d{1,3}(?:\.\d{1,3}){3})/g)].map(m => m[1]))) t = t.split(ip).join('192.0.2.1'); return t; };
function rng(seed) { let a = seed >>> 0; return () => { a = (a + 0x6D2B79F5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }
const norm = s => s.normalize('NFKD').replace(/[\u0300-\u036f]/g, '').toLowerCase().replace(/\u00df/g, 'ss');
function txt(n, out = []) { if (!n || typeof n !== 'object') return out; if (Array.isArray(n)) { n.forEach(x => txt(x, out)); return out; }
  if (typeof n.simpleText === 'string' && n.simpleText) out.push(n.simpleText); if (Array.isArray(n.runs) && n.runs.length) out.push(n.runs.map(r => (r && r.text) || '').join('')); if (typeof n.content === 'string' && n.content) out.push(n.content);
  for (const [k, v] of Object.entries(n)) if (k !== 'runs' && k !== 'simpleText' && k !== 'content') txt(v, out); return out; }
const T = (kind, c) => kind === 'videoWithContextRenderer' ? txt(c.headline).join(' ') : kind === 'lockupViewModel' ? txt(c.metadata?.lockupMetadataViewModel?.title).join(' ') : kind === 'shortsLockupViewModel' ? txt(c.overlayMetadata?.primaryText).join(' ') : [txt(c.title), txt(c.headline)].flat().join(' ');
const CH_ROW = new Set(['LOCKUP_CONTENT_TYPE_VIDEO', 'LOCKUP_CONTENT_TYPE_PLAYLIST', 'LOCKUP_CONTENT_TYPE_COURSE']); // mirrors JsonFilter CHANNEL_ROW_LOCKUP_TYPES (transcribed)
const C = (kind, c) => { const o = []; for (const k of CHAN_KEYS) if (c[k]) o.push(txt(c[k]).join(' ')); const p = c.metadata?.lockupMetadataViewModel?.metadata?.contentMetadataViewModel?.metadataRows?.[0]?.metadataParts?.[0]; if (kind === 'lockupViewModel' && CH_ROW.has(c.contentType) && p) o.push(txt(p.text).join(' ')); return o.join(' '); };
const ID = c => { const s = JSON.stringify(c); const ids = [...new Set([...s.matchAll(/"videoId":"([^"]+)"/g)].map(m => m[1]))].sort(); return ids.length ? ids[0] : (c.contentId || c.entityId || ''); };
// cards owned by the nearest enclosing array; returns list of id lists (one per array that owns >= 1 modeled card)
function owned(doc, keep) {
  const res = [];
  const inElement = (n, bag) => { if (Array.isArray(n)) { arr(n); return; } if (!n || typeof n !== 'object') return; for (const [k, v] of Object.entries(n)) { if (MODEL.has(k) && v && typeof v === 'object' && !Array.isArray(v)) { if (keep(k, v)) bag.push(ID(v)); } else inElement(v, bag); } };
  const arr = a => { const mine = []; for (const e of a) { const bag = []; inElement(e, bag); bag.sort(); mine.push(...bag); } if (mine.length) res.push(mine.join(',')); };
  inElement(doc, []); return res.sort();
}
const cards = doc => { const o = []; const w = n => { if (Array.isArray(n)) n.forEach(w); else if (n && typeof n === 'object') for (const [k, v] of Object.entries(n)) { if (MODEL.has(k) && v && typeof v === 'object') o.push({ k, c: v }); else w(v); } }; w(doc); return o; };
mkdirSync(R + 'tests/fixtures/json-corpus', { recursive: true });
const out = { model: [...MODEL], seeds: SEEDS, files: [], vectors: [] };
for (const f of FILES) {
  let text = scrubIp(readFileSync(`${CAP}/${f}.json`, 'utf8')); text = text.replace(/("visitorData":")[^"]+/g, '$1SCRUBBED').replace(/(X-Goog-Visitor-Id[^"]*":")[^"]+/g, '$1SCRUBBED');
  const doc = JSON.parse(text); const cs = cards(doc).map(x => ({ ...x, t: norm(T(x.k, x.c)), ch: norm(C(x.k, x.c)) }));
  zlib.gzipSync(Buffer.from(JSON.stringify(doc)), { level: 9 }); writeFileSync(`${R}tests/fixtures/json-corpus/${f}.json.gz`, zlib.gzipSync(Buffer.from(JSON.stringify(doc)), { level: 9 }));
  const words = [...new Set(cs.flatMap(x => (x.t.match(/[a-z]{4,}/g) || [])))]; out.files.push({ file: f, cards: cs.length, words: words.length });
  for (let s = 1; s <= SEEDS; s++) {
    const r = rng(s * 7919 + f.length); const n = 1 + Math.floor(r() * 3); const kws = [];
    for (let i = 0; i < n; i++) kws.push(words.length && r() < 0.75 ? words[Math.floor(r() * words.length)] : 'zzq' + Math.floor(r() * 1000));
    const blocked = (kind, c) => { const t = norm(T(kind, c)), ch = norm(C(kind, c)); return kws.some(k => t.includes(k) || (ch && ch.includes(k))); };
    const removed = cs.filter(x => blocked(x.k, x.c)).length;
    out.vectors.push({ file: f, seed: s, keywords: kws, removed, kept: cs.length - removed, expected: owned(doc, (k, c) => !blocked(k, c)) });
  }
}
writeFileSync(R + 'tests/fixtures/json-corpus-vectors.json', JSON.stringify(out));
console.log(JSON.stringify(out.files)); const rem = out.vectors.map(v => v.removed); console.log('vectors', out.vectors.length, 'removed>0:', rem.filter(x => x > 0).length, 'max removed', Math.max(...rem), 'kept==0:', out.vectors.filter(v => v.kept === 0).length);
