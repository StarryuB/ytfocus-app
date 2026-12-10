// Flags oracle (hideShorts, inapt shelves, hideEndscreen, exemptShow, universalWatchCard Mix hero) over the corpus from corpus-modes-gen.mjs. Plain JS, shares no code with JsonFilter.
// Run AFTER corpus-modes-gen.mjs: node corpus-flags-gen.mjs ; output tests/fixtures/json-corpus-flags-vectors.json.gz + synthetic-shelves/synthetic-watchcard gz; read by JsonFlagsTest.kt (NOT COMPILED, NOT RUN).
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs'; import zlib from 'node:zlib';
const R = new URL('../../', import.meta.url).pathname; const CD = R + 'tests/fixtures/json-corpus/';
const SEEDS = 27;
const MODEL = ['lockupViewModel', 'shortsLockupViewModel', 'videoRenderer', 'videoWithContextRenderer', 'compactVideoRenderer', 'gridVideoRenderer', 'endScreenVideoRenderer',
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
  if (kind === 'videoWithContextRenderer' && cfg.hideShorts && c.navigationEndpoint && c.navigationEndpoint.reelWatchEndpoint) return true;   /* mirrors JsonFilter.isReelVideoCard: mobile search ships Shorts as plain videoWithContextRenderer (api-mob-search: 10 of 19) */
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
// ---- synthetic docs ----
function shelvesDoc() { const T = [['People also search for'], ['Latest from Acme Labs'], ['Mọi người cũng tìm kiếm'], ['Tìm kiếm liên quan'], ['Mới nhất từ Blue Heron'], ['Previously watched'], ['Searches related to piano'], ['Uploads'], ['Latest videos'], ['Popular'], ['Videos people also like'], ['People also love this'], ['Cats', 'People also watched'], ['Dogs', 'Trending now'], ['Latest shorts from Quartz TV'], ['Shop from Shorts']];
  const sections = T.map(([title, sub], i) => { const shelf = { title: { runs: [{ text: title }] }, content: { horizontalListRenderer: { items: [0, 1, 2].map(j => ({ gridVideoRenderer: { videoId: `shelf${i}v${j}`, title: { simpleText: `clip ${i} ${j}` }, shortBylineText: { runs: [{ text: 'Acme Labs' }] } } })) } } };
    if (sub) shelf.subtitle = { simpleText: sub }; if (i === 14) shelf.content.horizontalListRenderer.items.push({ reelItemRenderer: { videoId: 'shelfshort', headline: { simpleText: 'a short' } } });
    return { itemSectionRenderer: { contents: [{ shelfRenderer: shelf }] } }; });
  return { contents: { sectionListRenderer: { contents: sections } } }; }
function watchCardDoc() { const hero = (pl, extra) => ({ watchCardHeroVideoRenderer: { title: { simpleText: 'hero ' + pl }, navigationEndpoint: { watchEndpoint: { videoId: 'hv' + pl, playlistId: pl } }, ...extra } });
  const card = (id, cta) => ({ universalWatchCardRenderer: { header: { watchCardRichHeaderRenderer: { title: { simpleText: 'card ' + id } } }, ...(cta ? { callToAction: cta } : {}), sections: [{ watchCardSectionSequenceRenderer: { lists: [{ verticalWatchCardListRenderer: { items: [{ watchCardCompactVideoRenderer: { title: { simpleText: 'row ' + id } } }] } }] } }] } });
  return { contents: { twoColumnSearchResultsRenderer: { primaryContents: { sectionListRenderer: { contents: [{ itemSectionRenderer: { contents: [card('a', hero('RDmixA')), card('b', hero('PLlistB')), card('c', hero('RDmixC', { style: 'x' })), card('d', { somethingElse: { title: { simpleText: 'other cta' } } }), card('e', null), card('f', hero(''))] } }] } } } } }; }
const SYN_SHELVES = shelvesDoc(); const SYN_WATCH = watchCardDoc();
const putGz = (name, doc) => writeFileSync(`${CD}${name}.json.gz`, zlib.gzipSync(Buffer.from(JSON.stringify(doc)), { level: 9 }));
putGz('synthetic-shelves', SYN_SHELVES); putGz('synthetic-watchcard', SYN_WATCH);
const loadGz = n => JSON.parse(zlib.gunzipSync(readFileSync(`${CD}${n}.json.gz`)).toString('utf8'));
const NAMES = ['api-mob-next', 'api-mob-next-cont0', 'api-mob-search', 'api-mob-browse-channel', 'api-desk-next', 'api-desk-next-cont1', 'api-desk-search', 'real-ch-MKBHD', 'real-ch-3Blue1Brown', 'real-ch-3Blue1Brown-c1', 'real-chv-MKBHD', 'real-mob-mkbhd-videos', 'real-desk-mkbhd-videos', 'synthetic-kinds'];
const ALLM = new Set(MODEL); const MS2 = new Set(MODEL);
const out = { model: MODEL, files: [], vectors: [], shelfVectors: [], endscreen: [], watchcard: [] };
const baseCfg = () => ({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hidePlaylist: false, hideMixes: false, hideShorts: false, hideInaptShelves: false });
const MODES = ['shorts', 'shortsKw', 'exempt', 'shortsExempt'];
for (const name of NAMES) { const doc = loadGz(name); const cs = cards(doc, ALLM).map(x => ({ ...x, t: norm(T(x.k, x.c)) })); const nShorts = cs.filter(x => x.k === 'shortsLockupViewModel').length;
  const words = [...new Set(cs.flatMap(x => (x.t.match(/[a-z]{4,}/g) || [])))]; const chN = [...new Set(cards(doc, ALLM).map(x => norm(C(x.k, x.c))).filter(c => c && c.length <= 40))];
  out.files.push({ file: name, cards: cs.length, shorts: nShorts, shortsLeaf: JSON.stringify(doc).includes('Shorts') || nShorts > 0 });
  for (let s = 1; s <= 12; s++) { const r = rng(s * 15485863 + name.length * 17); const pick = a => a[Math.floor(r() * a.length)]; const mode = MODES[(s - 1) % MODES.length]; const cfg = baseCfg(); let exempt = false;
    const word = () => words.length && r() < 0.85 ? pick(words) : 'zzq' + Math.floor(r() * 1000);
    if (mode === 'shorts') cfg.hideShorts = true;
    if (mode === 'shortsKw') { cfg.hideShorts = true; cfg.keywords = [word()]; }
    if (mode === 'exempt') { exempt = true; cfg.keywords = [word()]; cfg.showKeywords = [word()]; if (chN.length) cfg.showChannels = [pick(chN)]; cfg.hidePlaylist = true; cfg.hideMixes = r() < 0.5; }
    if (mode === 'shortsExempt') { exempt = true; cfg.hideShorts = true; cfg.showKeywords = [word()]; cfg.hidePlaylist = true; }
    const eff = exempt ? { ...cfg, showKeywords: [], showChannels: [], hidePlaylist: false } : cfg; const rm = (k, c) => removedF(k, c, cfg, exempt); const removed = cs.filter(x => rm(x.k, x.c)).length;
    const ex = ownedF(doc, (k, c) => !rm(k, c), MS2, eff); const kept = ex.reduce((n, x) => n + x.split(',').length, 0); out.vectors.push({ file: name, seed: s, mode, cfg, exempt, removed: cs.length - kept, kept, expected: ex }); } }
{ const doc = SYN_SHELVES; const cs = cards(doc, ALLM); for (let s = 1; s <= 12; s++) { const r = rng(s * 977 + 5); const cfg = baseCfg(); cfg.hideInaptShelves = true; cfg.hideShorts = r() < 0.5; if (r() < 0.4) cfg.keywords = ['clip ' + Math.floor(r() * 16)];
    const rm = (k, c) => removedF(k, c, cfg, false); const ex = ownedF(doc, (k, c) => !rm(k, c), MS2, cfg); const kept = ex.reduce((n, x) => n + x.split(',').length, 0); out.shelfVectors.push({ seed: s, cfg, removed: cs.length - kept, cards: cs.length, expected: ex }); } out.shelves = INAPT.length; }
// hideEndscreen: filter must run (a keyword switch on) for the post-step to run (decision 12:32, docs/KNOWN_LIMITS.md)
for (const name of ['api-mob-next', 'api-desk-next']) { const doc = loadGz(name); const has = !!doc.playerOverlays?.playerOverlayRenderer?.endScreen; const stripped = clone(doc); delete stripped.playerOverlays.playerOverlayRenderer.endScreen;
  for (const hideEndscreen of [true, false]) for (const keyed of [true, false]) { const gone = hideEndscreen && keyed && has; out.endscreen.push({ file: name, hideEndscreen, keyed, hadEndScreen: has, endScreenGone: gone, expectedFp: fp(gone ? stripped : doc) }); } }
{ const doc = SYN_WATCH; const heroKey = 'callToAction'; const edit = () => { const d = clone(doc); const arr = d.contents.twoColumnSearchResultsRenderer.primaryContents.sectionListRenderer.contents[0].itemSectionRenderer.contents; for (const e of arr) { const c = e.universalWatchCardRenderer; const pl = c[heroKey]?.watchCardHeroVideoRenderer?.navigationEndpoint?.watchEndpoint?.playlistId || ''; if (pl.startsWith('RD')) delete c[heroKey]; } return d; };
  const on = edit(); const hcount = d => JSON.stringify(d).split('"watchCardHeroVideoRenderer":').length - 1; for (const hideMixes of [true, false]) for (const exempt of [false, true]) out.watchcard.push({ hideMixes, exempt, expectedFp: fp(hideMixes ? on : doc), heroesLeft: hcount(hideMixes ? on : doc) }); }
writeFileSync(R + 'tests/fixtures/json-corpus-flags-vectors.json.gz', zlib.gzipSync(Buffer.from(JSON.stringify(out)), { level: 9 }));
const by = {}; for (const v of out.vectors) { const b = by[v.mode] ||= { n: 0, rem: 0, max: 0 }; b.n++; if (v.removed) b.rem++; b.max = Math.max(b.max, v.removed); }
console.log('vectors', out.vectors.length, JSON.stringify(by)); console.log('shelves', out.shelfVectors.map(v => `${v.removed}/${v.cards}`).join(' ')); console.log('endscreen', JSON.stringify(out.endscreen.map(e => [e.file, e.hideEndscreen, e.keyed, e.hadEndScreen, e.endScreenGone]))); console.log('watch', JSON.stringify(out.watchcard.map(w => [w.hideMixes, w.exempt, w.expectedFp.n])));
console.log('shortsFiles', JSON.stringify(out.files.map(f => [f.file, f.shorts])));
