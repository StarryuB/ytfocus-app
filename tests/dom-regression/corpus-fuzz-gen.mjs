// Structure fuzz for JsonFilter.process: depth 198-202 boundary, empty arrays/objects, null and odd values, odd card shapes, duplicate keys. Plain JS oracle, shares no code with JsonFilter.
// Run: node corpus-fuzz-gen.mjs ; output tests/fixtures/json-fuzz-vectors.json.gz ; read by JsonFuzzStructureTest.kt (NOT COMPILED, NOT RUN).
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'; import zlib from 'node:zlib';
const R = new URL('../../', import.meta.url).pathname; const CD = R + 'tests/fixtures/json-corpus/';
const SEEDS = 27;
const MODEL = ['compactPlaylistRenderer', 'lockupViewModel', 'shortsLockupViewModel', 'videoRenderer', 'videoWithContextRenderer', 'compactVideoRenderer', 'gridVideoRenderer', 'endScreenVideoRenderer',
  'channelVideoPlayerRenderer', 'channelFeaturedVideoRenderer', 'gridPlaylistRenderer', 'compactRadioRenderer', 'channelRenderer', 'compactChannelRenderer', 'gridChannelRenderer'];
const MS = new Set(MODEL); const CHANNEL_KINDS = new Set(['channelRenderer', 'compactChannelRenderer', 'gridChannelRenderer']);
const UNKEYED = ['playlistRenderer', 'compactPlaylistRenderer', 'radioRenderer'];
const CHAN_KEYS = ['bylineText', 'ownerText', 'longBylineText', 'shortBylineText', 'subtitle'];
function rng(seed) { let a = seed >>> 0; return () => { a = (a + 0x6D2B79F5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; }; }
const norm = s => s.replace(/\p{Cf}+/gu, '').normalize('NFKD').replace(/[\u0300-\u036f]/g, '').replace(/[\u0111\u0110\u00f0\u00d0]/g, 'd').toLowerCase().replace(/\u00df/g, 'ss')
  .replace(/[\u2018\u2019\u201b\u2032]/g, "'").replace(/[\u201c\u201d\u201f]/g, '"').replace(/\s+/gu, ' ').trim();
const esc = s => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
const wordHit = (t, h) => t.length > 0 && new RegExp('(^|[^\\p{L}\\p{N}\\p{M}])' + esc(t) + '($|[^\\p{L}\\p{N}\\p{M}])', 'u').test(h);
function parseKw(raw) { const parts = raw.trim().split(/(?:^|\s)!/u); let r = parts[0].trim(); let mode = 0; if (r.startsWith('=')) { mode = 1; r = r.slice(1); } else if (r.startsWith('^')) { mode = 2; r = r.slice(1); }
  const ex = parts.slice(1).map(x => { x = x.trim(); const w = x.startsWith('='); if (w) x = x.slice(1); return { t: norm(x), w }; }).filter(e => e.t);
  const phrase = norm(r); return { phrase, test: h => { const hit = mode === 1 ? wordHit(phrase, h) : mode === 2 ? h.startsWith(phrase) : h.includes(phrase); return hit && !ex.some(e => e.w ? wordHit(e.t, h) : h.includes(e.t)); } }; }
const kws = l => l.map(parseKw).filter(k => k.phrase);
const chans = l => l.map(c => parseKw('=' + c.trim().replace(/^[=^]+/, ''))).filter(k => k.phrase);
function mkBlocks(cfg) { const hk = kws(cfg.keywords), hc = chans(cfg.hideChannels), sk = kws(cfg.showKeywords), sc = chans(cfg.showChannels), sa = sk.length + sc.length > 0;
  return (t, c) => { if (!t && !c) return false; const kw = k => (t && k.test(t)) || (c && k.test(c)); if (hk.some(kw) || (c && hc.some(k => k.test(c)))) return true; if (sa) return !(sk.some(kw) || (c && sc.some(k => k.test(c)))); return false; }; }
function txt(n, out = []) { if (!n || typeof n !== 'object') return out; if (Array.isArray(n)) { n.forEach(x => txt(x, out)); return out; }
  if (typeof n.simpleText === 'string' && n.simpleText) out.push(n.simpleText); if (Array.isArray(n.runs) && n.runs.length) out.push(n.runs.map(r => (r && r.text) || '').join('')); if (typeof n.content === 'string' && n.content) out.push(n.content);
  for (const [k, v] of Object.entries(n)) if (k !== 'runs' && k !== 'simpleText' && k !== 'content') txt(v, out); return out; }
const T = (kind, c) => kind === 'videoWithContextRenderer' ? txt(c.headline).join(' ') : kind === 'lockupViewModel' ? txt(c.metadata?.lockupMetadataViewModel?.title).join(' ') : kind === 'shortsLockupViewModel' ? txt(c.overlayMetadata?.primaryText).join(' ') : [txt(c.title), txt(c.headline)].flat().join(' ');
const CH_ROW = new Set(['LOCKUP_CONTENT_TYPE_VIDEO', 'LOCKUP_CONTENT_TYPE_PLAYLIST', 'LOCKUP_CONTENT_TYPE_COURSE']); const LIST_T = new Set(['LOCKUP_CONTENT_TYPE_PLAYLIST', 'LOCKUP_CONTENT_TYPE_COURSE', 'LOCKUP_CONTENT_TYPE_PODCAST']); // mirrors JsonFilter CHANNEL_ROW_LOCKUP_TYPES / LIST_LOCKUP_TYPES (transcribed)
const C = (kind, c) => { const o = []; for (const k of CHAN_KEYS) if (c[k]) o.push(txt(c[k]).join(' ')); if (kind === 'lockupViewModel' && CH_ROW.has(c.contentType)) { const p = c.metadata?.lockupMetadataViewModel?.metadata?.contentMetadataViewModel?.metadataRows?.[0]?.metadataParts?.[0]; if (p) o.push(txt(p.text).join(' ')); } return o.join(' '); };
const ID = c => { const s = JSON.stringify(c); const ids = [...new Set([...s.matchAll(/"videoId":"([^"]+)"/g)].map(m => m[1]))].sort(); return ids.length ? ids[0] : (c.contentId || c.entityId || c.channelId || c.playlistId || ''); };
// what the filter should do with one card
function removedBy(kind, c, cfg, blocks) {
  if (kind === 'gridPlaylistRenderer' && cfg.hidePlaylist) return true; if (kind === 'compactRadioRenderer' && cfg.hideMixes) return true;
  if (kind === 'lockupViewModel' && LIST_T.has(c.contentType)) { if (String(c.contentId || '').startsWith('RD') ? cfg.hideMixes : cfg.hidePlaylist) return true; }
  if (CHANNEL_KINDS.has(kind)) { const t = norm([T(kind, c), C(kind, c)].filter(Boolean).join(' ')); return blocks(t, t); }
  return blocks(norm(T(kind, c)), norm(C(kind, c)));
}
function owned(doc, keep, model) {
  const res = []; const inEl = (n, bag) => { if (Array.isArray(n)) { arr(n); return; } if (!n || typeof n !== 'object') return; for (const [k, v] of Object.entries(n)) { if (model.has(k) && v && typeof v === 'object' && !Array.isArray(v)) { if (keep(k, v)) bag.push(ID(v)); } else inEl(v, bag); } };
  const arr = a => { const mine = []; for (const e of a) { const bag = []; inEl(e, bag); bag.sort(); mine.push(...bag); } if (mine.length) res.push(mine.join(',')); };
  inEl(doc, []); return res.sort();
}
const cards = (doc, model) => { const o = []; const w = n => { if (Array.isArray(n)) n.forEach(w); else if (n && typeof n === 'object') for (const [k, v] of Object.entries(n)) { if (model.has(k) && v && typeof v === 'object') o.push({ k, c: v }); else w(v); } }; w(doc); return o; };
const scrub = t => t.replace(/("visitorData":")[^"]+/g, '$1SCRUBBED').replace(/(X-Goog-Visitor-Id[^"]*":")[^"]+/g, '$1SCRUBBED');
// ---- flags lane: hideShorts, inapt shelves, hideEndscreen, exemptShow, universalWatchCard Mix hero ----
const SECTION_KEYS = new Set(['richSectionRenderer', 'richShelfRenderer', 'gridShelfViewModel', 'shelfRenderer']);
const SHORT_KEYS = new Set(['reelItemRenderer', 'shortsLockupViewModel', 'reelShelfRenderer']);
const PLAIN_VIDEO_KEYS = new Set(['videoRenderer', 'gridVideoRenderer', 'compactVideoRenderer', 'playlistVideoRenderer', 'videoCardRenderer', 'movieRenderer', 'structuredDescriptionVideoLockupRenderer', 'mediaLockupRenderer', 'channelVideoPlayerRenderer']);
/* a regular (non-Shorts) video card anywhere in the subtree; a Shorts card's own inlinePlayerData carries a watchEndpoint payload, so Shorts subtrees are not entered (mirrors JsonFilter.hasPlainVideoLeaf) */
function plainVideoLeaf(n, d = 0) { if (!n || typeof n !== 'object' || d > 8) return false;
  if (Array.isArray(n)) return n.some(e => plainVideoLeaf(e, d + 1));
  for (const [k, v] of Object.entries(n)) {
    if (PLAIN_VIDEO_KEYS.has(k)) return true;
    if (k === 'videoWithContextRenderer' && v && typeof v === 'object' && v.navigationEndpoint && v.navigationEndpoint.watchEndpoint) return true;
    if (k === 'lockupViewModel' && v && typeof v === 'object' && !LIST_T.has(v.contentType)) return true;
    if (SHORT_KEYS.has(k)) continue;
    if (v && typeof v === 'object' && plainVideoLeaf(v, d + 1)) return true; } return false; }
function shortsLeaf(n, d = 0) { if (!n || typeof n !== 'object' || d > 8) return false;
  if (Array.isArray(n)) return n.some(e => shortsLeaf(e, d + 1));
  for (const [k, v] of Object.entries(n)) { if (SHORT_KEYS.has(k)) return true; if (k === 'iconType' && typeof v === 'string' && v.includes('SHORTS')) return true; if (v && typeof v === 'object' && shortsLeaf(v, d + 1)) return true; } return false; }
const INAPT = ['people also search', 'people also watched', 'people also ask', 'searches related to', 'related to your search', 'latest from', 'previously watched', 'from related searches', 'moi nguoi cung tim', 'nguoi dung cung tim', 'tim kiem lien quan', 'moi nhat tu', 'bai dang moi nhat', 'video shorts moi nhat', 'noi dung moi nhat', 'mua sam qua video shorts', 'latest shorts from', 'shop from shorts'];
const shelfText = o => !o ? '' : (typeof o.simpleText === 'string' && o.simpleText) ? o.simpleText : Array.isArray(o.runs) ? o.runs.map(r => (r && r.text) || '').join('') : '';
const inapt = s => [shelfText(s.subtitle), shelfText(s.title)].some(t => { const n = norm(t); return INAPT.some(p => n.startsWith(p)); });
// array elements the walk drops for a non-card reason
function dropEl(e, cfg) { for (const [k, v] of Object.entries(e)) {
  if (SECTION_KEYS.has(k) && cfg.hideShorts && shortsLeaf(v) && !plainVideoLeaf(v)) return true;
  if (k === 'shelfRenderer' && cfg.hideInaptShelves && v && inapt(v)) return true;
  if (SHORT_KEYS.has(k) && cfg.hideShorts) return true;
  if (k === 'richItemRenderer' && cfg.hideShorts && v && v.content && typeof v.content === 'object' && Object.keys(v.content).some(x => SHORT_KEYS.has(x))) return true; } return false; }
function ownedF(doc, keep, model, cfg) {
  const res = []; const inEl = (n, bag) => { if (Array.isArray(n)) { arr(n); return; } if (!n || typeof n !== 'object') return; for (const [k, v] of Object.entries(n)) { if (model.has(k) && v && typeof v === 'object' && !Array.isArray(v)) { if (keep(k, v)) bag.push(ID(v)); } else inEl(v, bag); } };
  const arr = a => { const mine = []; for (const e of a) { if (e && typeof e === 'object' && !Array.isArray(e) && dropEl(e, cfg)) continue; const bag = []; inEl(e, bag); bag.sort(); mine.push(...bag); } if (mine.length) res.push(mine.join(',')); };
  inEl(doc, []); return res.sort();
}
function removedF(kind, c, cfg0, exempt) { const cfg = exempt ? { ...cfg0, showKeywords: [], showChannels: [], hidePlaylist: false } : cfg0; const blocks = mkBlocks(cfg);
  if (kind === 'shortsLockupViewModel' && cfg.hideShorts) return true; return removedBy(kind, c, cfg, blocks); }
// fingerprint of every key and string value (numbers/bools/null only counted): same function in the Kotlin test
function fp(doc) { const items = []; let other = 0; const w = n => { if (Array.isArray(n)) n.forEach(w); else if (n && typeof n === 'object') for (const [k, v] of Object.entries(n)) { items.push('k:' + k); w(v); } else if (typeof n === 'string') items.push('s:' + n); else other++; };
  w(doc); items.sort(); let h = 0x811c9dc5; for (const s of items) { for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 16777619) >>> 0; } h ^= 0; h = Math.imul(h ^ 0, 16777619) >>> 0; } return { n: items.length, other, h: h >>> 0 }; }
const clone = o => JSON.parse(JSON.stringify(o));
// ---- fuzz ----
const KINDS = ['videoRenderer', 'gridVideoRenderer', 'compactVideoRenderer', 'videoWithContextRenderer']; const WORDS = ['alpha', 'bravo', 'candle', 'delta', 'ember', 'fjord', 'gamma'];
const isObj = n => n && typeof n === 'object' && !Array.isArray(n);
// max depth the walk visits (a scalar object value counts, a scalar array element does not): > 200 means the filter must give the text back untouched
function vd(n, d) { let m = d; if (Array.isArray(n)) { for (const e of n) if (e && typeof e === 'object') m = Math.max(m, vd(e, d + 1)); } else if (isObj(n)) { for (const v of Object.values(n)) m = Math.max(m, vd(v, d + 1)); } return m; }
function isEmptied(el) { const ks = Object.keys(el); if (ks.length !== 1) return false; const isr = el.itemSectionRenderer;
  if (isr && Array.isArray(isr.contents) && isr.contents.length === 0) return !(Array.isArray(isr.continuations) && isr.continuations.length > 0);
  const c = el.shelfRenderer && el.shelfRenderer.content; if (!isObj(c)) return false; for (const k of ['horizontalListRenderer', 'verticalListRenderer']) if (isObj(c[k]) && Array.isArray(c[k].items) && c[k].items.length === 0) return true; return false; }
function expectDoc(doc, cfg) { const d = clone(doc); const blocks = mkBlocks(cfg);
  const hit = (k, c) => KINDS.includes(k) && isObj(c) && removedBy(k, c, cfg, blocks);
  const gone = el => { for (const [k, v] of Object.entries(el)) { if (hit(k, v)) return true; if (k === 'richItemRenderer' && isObj(v) && isObj(v.content)) for (const [ck, cv] of Object.entries(v.content)) if (hit(ck, cv)) return true; } return false; };
  const walk = n => { let rem = 0; if (Array.isArray(n)) { for (let i = n.length - 1; i >= 0; i--) { const el = n[i]; if (isObj(el) && gone(el)) { n.splice(i, 1); rem++; } else if (el && typeof el === 'object') { const r = walk(el); rem += r; if (r > 0 && isObj(el) && isEmptied(el)) { n.splice(i, 1); rem++; } } } } else if (isObj(n)) for (const v of Object.values(n)) rem += walk(v); return rem; };
  walk(d); return d; }
const cfgOf = kw => ({ ...{ keywords: [kw], hideChannels: [], showKeywords: [], showChannels: [], hidePlaylist: false, hideMixes: false, hideShorts: false, hideInaptShelves: false } });
const out = { cases: [] };
const add = (name, group, keyword, text, doc, expect) => { const cfg = cfgOf(keyword); const exp = doc === null ? null : fp(expectDoc(doc, cfg)); out.cases.push({ name, group, keyword, text, expect, expectedFp: exp }); };
// 1. depth boundary: card list wrapped until the max visited depth is exactly T
const card = (kind, t) => kind === 'videoWithContextRenderer' ? { [kind]: { headline: { runs: [{ text: t }] } } } : { [kind]: { title: { simpleText: t }, shortBylineText: { runs: [{ text: 'chan' }] } } };
for (const style of ['object', 'alternate', 'arrays']) for (const T of [197, 198, 199, 200, 201, 202, 203]) {
  let doc = { contents: [card('videoRenderer', 'alpha one'), card('gridVideoRenderer', 'keep two'), card('videoRenderer', 'alpha three')] }; const wrap = i => (style === 'object' || vd(doc, 0) + 1 >= T) ? { w: doc } : style === 'arrays' ? [doc] : (i % 2 ? [doc] : { w: doc }); /* the LAST wrap is an object: JsonFilter.processChecked parses JSONObject(text), an array root is not filtered at all (lap 47: depth-alternate-197 'filter must run', 22 expected vs 17 skips) */
  for (let i = 0; vd(doc, 0) < T && i < 400; i++) doc = wrap(i);
  const got = vd(doc, 0); if (got !== T) continue; const text = JSON.stringify(doc); add(`depth-${style}-${T}`, 'depth', 'alpha', text, got > 200 ? null : doc, got > 200 ? 'untouched' : 'filtered'); }
// a bare scalar value at depth 201 (object) vs an array element scalar at the same level
{ let o = { a: 1 }; let doc = { contents: [card('videoRenderer', 'alpha x')], x: o }; for (let i = 0; vd(doc, 0) < 200; i++) doc = { w: doc }; add('depth-scalar-200', 'depth', 'alpha', JSON.stringify(doc), vd(doc, 0) > 200 ? null : doc, vd(doc, 0) > 200 ? 'untouched' : 'filtered'); }
// 2. hand-made oddities
const H = (name, doc, kw = 'alpha') => add(name, 'odd', kw, JSON.stringify(doc), doc, 'filtered');
H('empty-arrays', { contents: [], a: [[], [[]], {}], b: [card('videoRenderer', 'alpha 1'), [], card('videoRenderer', 'keep')] });
H('null-values', { contents: [null, card('videoRenderer', 'alpha 1'), null, { videoRenderer: null }, { videoRenderer: [] }, { videoRenderer: 'alpha' }, 7, true, 'alpha'], t: null });
H('card-without-title', { contents: [{ videoRenderer: {} }, { videoRenderer: { title: null } }, { videoRenderer: { title: 5 } }, { videoRenderer: { title: { runs: [] } } }, card('videoRenderer', 'alpha')] });
H('title-shapes', { contents: [{ videoRenderer: { title: { runs: [{ text: 'al' }, { text: 'pha' }] } } }, { videoRenderer: { title: { simpleText: '' } } }, { videoRenderer: { title: { runs: [{ nope: 1 }, { text: 'alpha' }] } } }, card('videoRenderer', 'safe')] });
H('wrapped-rich', { contents: [{ richItemRenderer: { content: card('videoRenderer', 'alpha').videoRenderer ? { videoRenderer: { title: { simpleText: 'alpha' } } } : {} } }, { richItemRenderer: { content: { videoRenderer: { title: { simpleText: 'keep' } } } } }, { richItemRenderer: {} }, { richItemRenderer: { content: null } }] });
H('section-cascade', { contents: [{ itemSectionRenderer: { contents: [card('videoRenderer', 'alpha 1')] } }, { itemSectionRenderer: { contents: [] } }, { itemSectionRenderer: { contents: [card('videoRenderer', 'alpha 2')], continuations: [{ n: 1 }] } }, { itemSectionRenderer: { contents: [card('videoRenderer', 'keep')] } }, { shelfRenderer: { content: { horizontalListRenderer: { items: [card('gridVideoRenderer', 'alpha 3')] } } } }, { shelfRenderer: { content: { verticalListRenderer: { items: [] } } } }]});
H('sibling-keys', { contents: [{ videoRenderer: { title: { simpleText: 'alpha' } }, trackingParams: 'x' }, { trackingParams: 'y', gridVideoRenderer: { title: { simpleText: 'keep' } } }] });
H('unicode', { contents: [card('videoRenderer', 'ALPHA \u00c9t\u00e9'), card('videoRenderer', '\u1e9e Stra\u00dfe alpha'), card('videoRenderer', '\ud83d\ude00 keep \u4e2d\u6587')] });
H('numbers', { contents: [card('videoRenderer', 'alpha'), card('videoRenderer', 'keep')], n: [0, -0, 1.5e300, 12345678901234567890, 1e-320, 9007199254740993] });
H('empty-object', {});
// a root that is an array is not an object: JSONObject(text) fails and the text goes back untouched (youtubei answers are objects)
add('only-scalars-root-array', 'odd', 'alpha', JSON.stringify([1, 2, 'alpha', null, true]), null, 'untouched'); add('top-array-root', 'odd', 'alpha', JSON.stringify([card('videoRenderer', 'alpha'), card('videoRenderer', 'keep')]), null, 'untouched');
// text-level cases (not expressible as an object)
const raw = (name, text, doc, expect) => add(name, 'text', 'alpha', text, doc, expect);
raw('huge-exponent', '{"contents":[' + JSON.stringify(card('videoRenderer', 'alpha')) + ',' + JSON.stringify(card('videoRenderer', 'keep')) + '],"n":1e999}', { contents: [card('videoRenderer', 'alpha'), card('videoRenderer', 'keep')], n: 0 }, 'filtered');
raw('duplicate-key-card', '{"contents":[{"videoRenderer":{"title":{"simpleText":"keep"}},"videoRenderer":{"title":{"simpleText":"alpha"}}}]}', { contents: [{ videoRenderer: { title: { simpleText: 'alpha' } } }] }, 'either');
raw('duplicate-key-contents', '{"contents":[{"videoRenderer":{"title":{"simpleText":"alpha"}}}],"contents":[{"videoRenderer":{"title":{"simpleText":"keep"}}}]}', { contents: [{ videoRenderer: { title: { simpleText: 'keep' } } }] }, 'either');
raw('not-json', '{"contents":[{"videoRenderer":{"title":{"simpleText":"alpha"}}}', null, 'untouched');
raw('empty-text', '', null, 'untouched'); raw('bare-scalar', '"alpha"', null, 'untouched'); raw('whitespace-doc', ' \n{ "contents" : [ ' + JSON.stringify(card('videoRenderer', 'alpha')) + ' ] }\n ', { contents: [card('videoRenderer', 'alpha')] }, 'filtered');
// 3. seeded random trees
function gen(r, d, ctx) { const pick = a => a[Math.floor(r() * a.length)]; const mkCard = () => { const k = pick(KINDS); const t = r() < 0.12 ? pick([null, 5, [], {}]) : r() < 0.5 ? { simpleText: pick(WORDS) + ' ' + pick(WORDS) } : { runs: [{ text: pick(WORDS) }, { text: ' ' + pick(WORDS) }] };
    const c = k === 'videoWithContextRenderer' ? { headline: t } : { title: t }; if (r() < 0.5) c.shortBylineText = { runs: [{ text: pick(WORDS) }] }; const e = { [k]: c }; if (r() < 0.2) e.trackingParams = 'tp'; return r() < 0.15 ? { richItemRenderer: { content: e } } : e; };
  const list = () => { const a = []; const n = Math.floor(r() * 6); for (let i = 0; i < n; i++) a.push(r() < 0.75 ? mkCard() : gen(r, d + 1, ctx)); return a; };
  if (d > 5) return pick([null, 1, 'x', true, [], {}]); const x = r();
  if (x < 0.3) return { itemSectionRenderer: { contents: list(), ...(r() < 0.2 ? { continuations: [{ c: 1 }] } : {}) } };
  if (x < 0.4) return { shelfRenderer: { content: { [pick(['horizontalListRenderer', 'verticalListRenderer', 'other'])]: { items: list() } } } };
  if (x < 0.6) return { contents: list(), meta: gen(r, d + 1, ctx) }; if (x < 0.75) return list(); if (x < 0.85) return { a: gen(r, d + 1, ctx), b: gen(r, d + 1, ctx) };
  return pick([null, [], {}, 3, 'alpha']); }
for (let s = 1; s <= 80; s++) { const r = rng(s * 2654435761); const doc = { root: [gen(r, 0), gen(r, 0), gen(r, 1)] }; const kw = WORDS[s % WORDS.length]; add(`random-${s}`, 'random', kw, JSON.stringify(doc), doc, 'filtered'); }
writeFileSync(R + 'tests/fixtures/json-fuzz-vectors.json.gz', zlib.gzipSync(Buffer.from(JSON.stringify(out)), { level: 9 }));
const by = {}; for (const c of out.cases) { const b = by[c.group] ||= { n: 0, untouched: 0, either: 0 }; b.n++; if (c.expect === 'untouched') b.untouched++; if (c.expect === 'either') b.either++; }
console.log(JSON.stringify(by)); console.log(out.cases.filter(c => c.group === 'depth').map(c => c.name + ':' + c.expect[0]).join(' '));
let changed = 0; for (const c of out.cases) if (c.group === 'random') { const d = JSON.parse(c.text); if (fp(d).h !== c.expectedFp.h) changed++; } console.log('random cases where the oracle removes something:', changed, '/ 80');
