// HTML side: ytInitialData inside the 4 committed mobile wire pages, same oracle as the json lanes. Plain JS, shares no code with JsonFilter.
// Run: node corpus-html-gen.mjs ; output tests/fixtures/json-html-vectors.json.gz ; read by JsonHtmlSideTest.kt (NOT COMPILED, NOT RUN).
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
// ---- HTML pages ----
const W = R + 'tests/dom-regression/fixtures/wire/';
const decodeLit = html => { const m = /ytInitialData\s*=\s*(['{])/.exec(html); let a = m.index + m[0].length - 1;
  if (html[a] === "'") { a++; let k = a; while (html[k] !== "'") { if (html[k] === '\\') k++; k++; } return JSON.parse(new Function("return '" + html.slice(a, k) + "'")()); }
  let d = 0, ins = false, k = a; for (; k < html.length; k++) { const c = html[k]; if (ins) { if (c === '\\') k++; else if (c === '"') ins = false; } else if (c === '"') ins = true; else if (c === '{') d++; else if (c === '}' && --d === 0) break; }
  return JSON.parse(html.slice(a, k + 1)); };
const PAGES = ['mob-channel', 'mob-home', 'mob-search', 'mob-watch', 'desk-search', 'desk-watch'];
const removedH = (kind, c, cfg0, exempt) => { const cfg = exempt ? { ...cfg0, showKeywords: [], showChannels: [], hidePlaylist: false } : cfg0; if (kind === 'compactPlaylistRenderer') { if (cfg.hidePlaylist) return true; return mkBlocks(cfg)(norm(T(kind, c)), norm(C(kind, c))); } return removedF(kind, c, cfg0, exempt); };
const base = () => ({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hidePlaylist: false, hideMixes: false, hideShorts: false, hideInaptShelves: false });
const out = { model: MODEL, pages: [], vectors: [], endscreen: [], scrubbed: true };
for (const p of PAGES) {
  const html = zlib.gunzipSync(readFileSync(`${W}${p}.html.gz`)).toString('utf8'); if (/"visitorData":"(?!SCRUBBED)/.test(html) || /visitorData\\x22:\\x22(?!SCRUBBED)/.test(html) || /VISITOR_DATA":"(?!SCRUBBED)/.test(html) || /(?:remoteHost":"|[?&]ip=)(?!192\.0\.2\.1)\d/.test(html)) out.scrubbed = false;
  const doc = decodeLit(html); const ALLM = new Set(MODEL); const cs = cards(doc, ALLM).map(x => ({ ...x, t: norm(T(x.k, x.c)), ch: norm(C(x.k, x.c)) }));
  const kinds = {}; cs.forEach(x => kinds[x.k] = (kinds[x.k] || 0) + 1); out.pages.push({ page: p, cards: cs.length, kinds });
  const words = [...new Set(cs.flatMap(x => (x.t.match(/[a-z]{4,}/g) || [])))].sort(); const r = rng(p.length * 99991); const pick = a => a[Math.floor(r() * a.length)];
  const chN = [...new Set(cs.map(x => x.ch).filter(c => c && c.length <= 40))].sort();
  const cfgs = [['hideShorts', { hideShorts: true }, false], ['kw', { keywords: [pick(words || ['zzq'])] }, false], ['hidePlaylist', { hidePlaylist: true }, false], ['hidePlaylistExempt', { hidePlaylist: true }, true],
    ['showOnly', { showKeywords: [pick(words)] }, false], ['showOnlyExempt', { showKeywords: [pick(words)] }, true], ['showChannel', { showChannels: chN.length ? [pick(chN)] : ['zzqchan'] }, false],
    ['showChannelExempt', { showChannels: chN.length ? [pick(chN)] : ['zzqchan'] }, true], ['hideChannel', { hideChannels: chN.length ? [pick(chN)] : ['zzqchan'] }, false], ['kwWord', { keywords: ['=' + pick(words)] }, false]];
  if (cs.length) for (const [mode, over, exempt] of cfgs) { const cfg = { ...base(), ...over }; const eff = exempt ? { ...cfg, showKeywords: [], showChannels: [], hidePlaylist: false } : cfg; const rm = (k, c) => removedH(k, c, cfg, exempt);
    const ex = ownedF(doc, (k, c) => !rm(k, c), ALLM, eff); const kept = ex.reduce((n, x) => n + x.split(',').length, 0);
    out.vectors.push({ page: p, mode, cfg, exempt, removed: cs.length - kept, kept, expected: ex }); }
  const eo = doc.playerOverlays?.playerOverlayRenderer; const has = !!eo?.endScreen; const stripped = clone(doc); if (has) delete stripped.playerOverlays.playerOverlayRenderer.endScreen;
  for (const hideEndscreen of [true, false]) for (const keyed of [true, false]) { const gone = hideEndscreen && keyed && has; out.endscreen.push({ page: p, hideEndscreen, keyed, hadEndScreen: has, endScreenGone: gone, expectedFp: fp(gone ? stripped : doc) }); }
}
writeFileSync(R + 'tests/fixtures/json-html-vectors.json.gz', zlib.gzipSync(Buffer.from(JSON.stringify(out)), { level: 9 }));
console.log('scrubbed', out.scrubbed, JSON.stringify(out.pages.map(p => [p.page, p.cards, p.kinds])));
const by = {}; for (const v of out.vectors) { const b = by[v.mode] ||= { n: 0, rem: 0 }; b.n++; if (v.removed) b.rem++; } console.log(JSON.stringify(by)); console.log('endscreen', JSON.stringify(out.endscreen.map(e => [e.page, e.hadEndScreen, e.endScreenGone])));
