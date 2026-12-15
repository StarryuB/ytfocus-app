// Modes oracle over real + synthetic youtubei JSON. Plain JS, shares no code with JsonFilter.
// Modes: "=" exact word, "^" prefix, "!" exclusion, hideChannels, show-only (keywords / channels), hide+show, hidePlaylist/hideMixes flags.
// Output: tests/fixtures/json-corpus/{real-*,synthetic-*}.json.gz (scrubbed) and tests/fixtures/json-corpus-modes-vectors.json.gz
// Run: node corpus-modes-gen.mjs [REAL2=/work/ytf/real2] ; read by app/src/test/.../inject/JsonModesTest.kt (NOT COMPILED, NOT RUN).
import { readFileSync, writeFileSync, mkdirSync, existsSync } from 'node:fs'; import zlib from 'node:zlib';
const REAL2 = process.argv[2] || '/work/ytf/real2'; const R = new URL('../../', import.meta.url).pathname; const CD = R + 'tests/fixtures/json-corpus/';
const SEEDS = 27;
const MODEL = ['lockupViewModel', 'shortsLockupViewModel', 'videoRenderer', 'videoWithContextRenderer', 'compactVideoRenderer', 'gridVideoRenderer', 'endScreenVideoRenderer',
  'channelVideoPlayerRenderer', 'channelFeaturedVideoRenderer', 'gridPlaylistRenderer', 'compactRadioRenderer', 'channelRenderer', 'compactChannelRenderer', 'gridChannelRenderer'];
const MS = new Set(MODEL); const CHANNEL_KINDS = new Set(['channelRenderer', 'compactChannelRenderer', 'gridChannelRenderer']);
const UNKEYED = ['playlistRenderer', 'compactPlaylistRenderer', 'radioRenderer'];
const CHAN_KEYS = ['bylineText', 'ownerText', 'longBylineText', 'shortBylineText', 'subtitle'];
const scrubIp = t => { for (const ip of new Set([...t.matchAll(/(?:[?&]ip=|remoteHost":")(\d{1,3}(?:\.\d{1,3}){3})/g)].map(m => m[1]))) t = t.split(ip).join('192.0.2.1'); return t; };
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
/* The channel a channel page's cards belong to. Those cards carry no byline (their metadata row 0 is views + age), so without this
   model every card on a channel capture had an empty channel and the Show-only rule removed all of them, while the filter substitutes
   the page channel (JsonFilter.channelPageName / injection.js pageChannel) and judges the card against it. Read the same three places. */
let PAGE_CH = '';
const pageChannelOf = doc => { const h = doc && doc.header; if (!h) return '';
  const flat = x => typeof x === 'string' ? x : txt(x).join(' ');   /* pageTitle is a plain string in the captures, the other two are objects */
  const p = h.pageHeaderRenderer && h.pageHeaderRenderer.pageTitle; if (p) return flat(p);
  const v = h.pageHeaderViewModel && h.pageHeaderViewModel.title; if (v) return flat(v);
  const c4 = h.c4TabbedHeaderRenderer && h.c4TabbedHeaderRenderer.title; if (c4) return flat(c4);
  return ''; };
const CH_ROW = new Set(['LOCKUP_CONTENT_TYPE_VIDEO', 'LOCKUP_CONTENT_TYPE_PLAYLIST', 'LOCKUP_CONTENT_TYPE_COURSE']); const LIST_T = new Set(['LOCKUP_CONTENT_TYPE_PLAYLIST', 'LOCKUP_CONTENT_TYPE_COURSE', 'LOCKUP_CONTENT_TYPE_PODCAST']); // mirrors JsonFilter CHANNEL_ROW_LOCKUP_TYPES / LIST_LOCKUP_TYPES (transcribed)
/* The channel of a card is its byline and nothing else. A channel page's cards carry no byline: metadataRows[0] is views + age
   ("2,7 Tr lượt xem", "13 giờ trước"), so reading it as the channel made the oracle treat a view count as a channel name - the
   vector showChannels ["4,5 tr luot xem"] kept a card for that reason. JsonFilterChannelPageTest.theStatsRowIsNeverReadAsTheChannel
   pins the opposite, and the filter itself stopped reading the stats row in the kw6 lane (real-chv-MKBHD: "tr" hid 28 of 30 cards
   before that fix). Row 0 is therefore dropped from the oracle's channel text; the page channel is not modelled here. */
/* Row 0 of a VIDEO/PLAYLIST/COURSE lockup holds the channel ("3Blue1Brown", "Khan Academy") - except on a channel page, where it holds the
   stats ("2,7 Tr lượt xem", "13 giờ trước"). Mirrors JsonFilter.lockupVideoChannel + STATS_PART: the row is read only when it is not a stats
   part. Dropping the row outright (the first attempt) took the channel away from every real playlist card. */
const STATS_PART = /^\s*(?:[\d.,]+\s*(?:[kmb]|tr|nghin|trieu)?\s*)?(?:luot xem|views?)\b|^\s*\d+\s*\S+\s*(?:truoc|ago)\b|^\s*\d+\s*(?:videos?|bai hat|tap|shorts?)\b|^(?:playlist|mix|album|podcast|course|view full playlist|danh sach phat)$|^\s*\d+(?:[.,]\d+)?\s*[kmb]?(?:\s*(?:watching|viewers?|nguoi xem))?\s*$/i;
const C = (kind, c) => { const o = []; for (const k of CHAN_KEYS) if (c[k]) o.push(txt(c[k]).join(' '));
  if (kind === 'lockupViewModel' && CH_ROW.has(c.contentType)) { const p = c.metadata?.lockupMetadataViewModel?.metadata?.contentMetadataViewModel?.metadataRows?.[0]?.metadataParts?.[0]; if (p) { const v = txt(p.text).join(' '); if (v && !STATS_PART.test(norm(v))) o.push(v); } }
  const s = o.join(' '); if (s) return s;
  /* the page channel stands in only for the kinds whose channel the filter models (JsonFilter.pageChannelApplies): a PODCAST/MOVIE/ALBUM
     lockup has no channel row, so it keeps an empty channel there and a channel rule must not hide it */
  if (CHANNEL_KINDS.has(kind)) return '';
  if (kind === 'lockupViewModel' && !CH_ROW.has(c.contentType)) return '';
  return PAGE_CH; };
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
const scrub = t => scrubIp(t).replace(/("visitorData":")[^"]+/g, '$1SCRUBBED').replace(/(X-Goog-Visitor-Id[^"]*":")[^"]+/g, '$1SCRUBBED');
// ---- synthetic documents (hand-built shapes, NOT captures; names start with synthetic-) ----
const POOL = ['gadget', 'cooking', 'kernel', 'piano', 'garden', 'rocket', 'marble', 'violin', 'lantern', 'harbor', 'puzzle', 'jungle', 'copper', 'meadow', 'saturn', 'bamboo', 'quartz', 'falcon', 'velvet', 'tundra'];
const CHPOOL = ['Acme Labs', 'Blue Heron', 'Quartz TV', 'Old Mill', 'Nova Kids', 'Tundra Films'];
function synth(seed, kinds, wrap) { const r = rng(seed); const pick = a => a[Math.floor(r() * a.length)]; const title = () => pick(POOL) + ' ' + pick(POOL) + (r() < 0.3 ? ' ' + pick(POOL) : ''); const arrays = [];
  for (let a = 0; a < 3; a++) { const arr = []; for (let i = 0; i < 16; i++) { const kind = kinds[(a * 16 + i) % kinds.length]; const t = title(), ch = pick(CHPOOL), id = 'syn' + seed + 'x' + a + 'x' + i; let card;
    if (kind === 'lockupViewModel') card = { contentType: 'LOCKUP_CONTENT_TYPE_PLAYLIST', contentId: (i % 2 ? 'RD' : 'PL') + id, metadata: { lockupMetadataViewModel: { title: { content: t } } } };
    else if (CHANNEL_KINDS.has(kind)) card = { channelId: 'UC' + id, title: { simpleText: ch + ' ' + pick(POOL) }, subtitle: { simpleText: '@' + pick(POOL) } };
    else if (kind === 'radioRenderer' || kind === 'playlistRenderer' || kind === 'compactPlaylistRenderer') card = { playlistId: id, title: { simpleText: t }, shortBylineText: { runs: [{ text: ch }] } };
    else card = { videoId: id, playlistId: kind === 'gridPlaylistRenderer' || kind === 'compactRadioRenderer' ? 'PL' + id : undefined, title: kind === 'videoRenderer' ? { runs: [{ text: t }] } : { simpleText: t }, shortBylineText: { runs: [{ text: ch }] } };
    arr.push(wrap && i % 2 ? { richItemRenderer: { content: { [kind]: JSON.parse(JSON.stringify(card)) } } } : { [kind]: JSON.parse(JSON.stringify(card)) }); } arrays.push({ itemSectionRenderer: { contents: arr } }); }
  return { contents: { sectionListRenderer: { contents: arrays } } }; }
const SYN_MAIN = synth(11, ['videoRenderer', 'compactVideoRenderer', 'gridVideoRenderer', 'channelVideoPlayerRenderer', 'channelFeaturedVideoRenderer', 'compactRadioRenderer', 'gridPlaylistRenderer', 'lockupViewModel', 'channelRenderer', 'compactChannelRenderer', 'gridChannelRenderer']);
const SYN_UNKEYED = synth(12, UNKEYED, true);
mkdirSync(CD, { recursive: true });
const FILES = [];
const add = (name, doc, real) => { writeFileSync(`${CD}${name}.json.gz`, zlib.gzipSync(Buffer.from(JSON.stringify(doc)), { level: 9 })); FILES.push({ name, doc, real }); };
for (const f of ['api-mob-next', 'api-mob-next-cont0', 'api-mob-search', 'api-mob-browse-channel', 'api-desk-next', 'api-desk-next-cont1', 'api-desk-search']) FILES.push({ name: f, doc: JSON.parse(zlib.gunzipSync(readFileSync(`${CD}${f}.json.gz`)).toString('utf8')), real: true });
for (const [n, f] of [['real-ch-MKBHD', 'ch_MKBHD'], ['real-ch-3Blue1Brown', 'ch_3Blue1Brown'], ['real-ch-3Blue1Brown-c1', 'ch_3Blue1Brown_c1'], ['real-chv-MKBHD', 'chv_MKBHD'], ['real-mob-mkbhd-videos', 'mob_mkbhd_videos'], ['real-desk-mkbhd-videos', 'desk_mkbhd_videos']]) add(n, JSON.parse(scrub(readFileSync(`${REAL2}/${f}.json`, 'utf8'))), true);
add('synthetic-kinds', SYN_MAIN, false);
const ALLM = new Set([...MODEL]); const UNK = new Set(UNKEYED);
const MODES = ['word', 'prefix', 'excl', 'hideCh', 'show', 'showCh', 'hideAndShow', 'flags', 'wordExcl'];
const out = { model: MODEL, unkeyed: UNKEYED, modes: MODES, files: [], vectors: [], unkeyedFile: 'synthetic-unkeyed', unkeyedVectors: [] };
for (const { name, doc, real } of FILES) {
  PAGE_CH = norm(pageChannelOf(doc));   /* a channel page's cards inherit the page's channel, like the filter */
  const cs = cards(doc, ALLM).map(x => ({ ...x, t: norm(T(x.k, x.c)), ch: norm(C(x.k, x.c)) })); const kinds = {}; cs.forEach(x => kinds[x.k] = (kinds[x.k] || 0) + 1);
  out.files.push({ file: name, real, cards: cs.length, kinds });
  const withT = cs.filter(x => x.t); const chNames = [...new Set(cs.map(x => x.ch).filter(c => c && c.length <= 40))]; const wordsOf = t => t.match(/[a-z]{4,}/g) || [];
  const words = [...new Set(withT.flatMap(x => wordsOf(x.t)))];
  for (let s = 1; s <= SEEDS; s++) {
    const r = rng(s * 104729 + name.length * 31); const pick = a => a[Math.floor(r() * a.length)]; const mode = MODES[(s - 1) % MODES.length];
    const word = () => words.length && r() < 0.85 ? pick(words) : 'zzq' + Math.floor(r() * 1000); const chn = () => chNames.length && r() < 0.9 ? pick(chNames) : 'zzqchan';
    const cfg = { keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hidePlaylist: false, hideMixes: false };
    if (mode === 'word') cfg.keywords = [1, 2].slice(0, 1 + Math.floor(r() * 2)).map(() => '=' + word());
    else if (mode === 'prefix') { const x = withT.length ? pick(withT).t : 'zzq'; cfg.keywords = ['^' + x.slice(0, 3 + Math.floor(r() * 4)).trim()]; }
    else if (mode === 'excl' || mode === 'wordExcl') { const x = withT.length ? pick(withT) : null; const w = x ? wordsOf(x.t) : []; const a = w.length ? pick(w) : word(); const b = w.length > 1 ? pick(w.filter(q => q !== a).concat(a)) : word();
      cfg.keywords = [mode === 'excl' ? `${a} !${b}` : `=${a} !=${b}`]; }
    else if (mode === 'hideCh') cfg.hideChannels = [1, 2].slice(0, 1 + Math.floor(r() * 2)).map(chn);
    else if (mode === 'show') cfg.showKeywords = [1, 2].slice(0, 1 + Math.floor(r() * 2)).map(() => word());
    else if (mode === 'showCh') cfg.showChannels = [chn()];
    else if (mode === 'hideAndShow') { cfg.keywords = [word()]; cfg.showKeywords = [word(), word()]; }
    else if (mode === 'flags') { cfg.keywords = [word()]; cfg.hidePlaylist = r() < 0.7; cfg.hideMixes = r() < 0.7; }
    const blocks = mkBlocks(cfg); const rm = x => removedBy(x.k, x.c, cfg, blocks); const removed = cs.filter(rm).length;
    out.vectors.push({ file: name, seed: s, mode, cfg, removed, kept: cs.length - removed, expected: owned(doc, (k, c) => !removedBy(k, c, cfg, blocks), MS) });
  }
}
// cards that only obey the hidePlaylist / hideMixes flags in the current walk; a hide keyword should still hide them (predicted RED, see test)
{ const doc = SYN_UNKEYED; const cs = cards(doc, UNK); const words = [...new Set(cs.flatMap(x => (norm(T(x.k, x.c)).match(/[a-z]{4,}/g) || [])))];
  for (let s = 1; s <= 8; s++) { const r = rng(s * 7 + 99); const kw = words[Math.floor(r() * words.length)]; const cfg = { keywords: ['=' + kw], hideChannels: [], showKeywords: [], showChannels: [], hidePlaylist: false, hideMixes: false }; const blocks = mkBlocks(cfg);
    const removed = cs.filter(x => blocks(norm(T(x.k, x.c)), norm(C(x.k, x.c)))).length; out.unkeyedVectors.push({ seed: s, cfg, removed, kept: cs.length - removed, expected: owned(doc, (k, c) => !blocks(norm(T(k, c)), norm(C(k, c))), UNK) }); }
  writeFileSync(`${CD}synthetic-unkeyed.json.gz`, zlib.gzipSync(Buffer.from(JSON.stringify(doc)), { level: 9 })); out.unkeyedCards = cs.length; }
writeFileSync(R + 'tests/fixtures/json-corpus-modes-vectors.json.gz', zlib.gzipSync(Buffer.from(JSON.stringify(out)), { level: 9 }));
for (const f of out.files) console.log(f.file, f.cards, JSON.stringify(f.kinds));
const by = {}; for (const v of out.vectors) { const b = by[v.mode] ||= { n: 0, rem: 0, max: 0, all: 0 }; b.n++; if (v.removed) b.rem++; b.max = Math.max(b.max, v.removed); if (v.kept === 0) b.all++; }
console.log('vectors', out.vectors.length, JSON.stringify(by)); console.log('unkeyed', out.unkeyedCards, out.unkeyedVectors.map(v => v.removed).join(','));
