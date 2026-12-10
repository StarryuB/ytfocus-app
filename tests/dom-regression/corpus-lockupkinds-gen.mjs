// lane lockup-kinds oracle: non-video lockupViewModel cards of real-ch-3Blue1Brown. Plain JS, helper lines copied from corpus-modes-gen.mjs. Run: node corpus-lockupkinds-gen.mjs
import { readFileSync, writeFileSync, mkdirSync, existsSync } from 'node:fs'; import zlib from 'node:zlib';
const REAL2 = process.argv[2] || '/data/ytfocus/real2'; const R = new URL('../../', import.meta.url).pathname; const CD = R + 'tests/fixtures/json-corpus/';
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
// ---- lane lockup-kinds: non-video lockupViewModel cards of the real 3Blue1Brown channel answer ----
const doc = JSON.parse(zlib.gunzipSync(readFileSync(CD + 'real-ch-3Blue1Brown.json.gz')).toString());
const cards = []; (function w(n) { if (Array.isArray(n)) n.forEach(w); else if (n && typeof n === 'object') for (const [k, v] of Object.entries(n)) { if (k === 'lockupViewModel' && v && typeof v === 'object' && v.contentType !== 'LOCKUP_CONTENT_TYPE_VIDEO') cards.push(v); w(v); } })(doc);
const videos = []; (function w(n) { if (Array.isArray(n)) n.forEach(w); else if (n && typeof n === 'object') for (const [k, v] of Object.entries(n)) { if (k === 'lockupViewModel' && v && v.contentType === 'LOCKUP_CONTENT_TYPE_VIDEO') videos.push(v); w(v); } })(doc);
const key = c => c.contentType.replace('LOCKUP_CONTENT_TYPE_', '') + '|' + c.contentId + '|' + T('lockupViewModel', c);
const rowInfo = c => (c.metadata?.lockupMetadataViewModel?.metadata?.contentMetadataViewModel?.metadataRows || []).map(r => (r.metadataParts || []).map(p => txt(p.text).join(' ')));
const base = { keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hidePlaylist: false, hideMixes: false };
const CASES = [
  ['control-nothing-set', { ...base, keywords: ['zzqqxx'] }, true],
  ['hidePlaylist-all-list-kinds', { ...base, hidePlaylist: true }, true],
  ['hideChannel-3Blue1Brown', { ...base, hideChannels: ['3Blue1Brown'] }, false],
  ['hideChannel-Khan-Academy', { ...base, hideChannels: ['Khan Academy'] }, true],
  ['hideChannel-podcast-host-not-a-channel', { ...base, hideChannels: ['Grant Sanderson'] }, true],
  ['hideKeyword-channel-word-khan', { ...base, keywords: ['=khan'] }, true],
  ['hideKeyword-title-podcast', { ...base, keywords: ['=podcast'] }, false],
  ['showChannel-Khan-Academy', { ...base, showChannels: ['Khan Academy'] }, false],
];
const out2 = { source: 'real-ch-3Blue1Brown', cards: cards.length, videos: videos.length, kinds: {}, rows: cards.map(c => [key(c), rowInfo(c)[0]]), cases: [] };
for (const c of cards) out2.kinds[c.contentType] = (out2.kinds[c.contentType] || 0) + 1;
for (const [name, cfg, videosUntouched] of CASES) {
  const blocks = mkBlocks(cfg);
  const survivors = cards.filter(c => !removedBy('lockupViewModel', c, cfg, blocks)).map(key).sort();
  const vRemoved = videos.filter(c => removedBy('lockupViewModel', c, cfg, blocks)).length;
  if (videosUntouched && vRemoved) throw new Error(name + ': case flagged videosUntouched removes ' + vRemoved + ' videos');
  out2.cases.push({ name, cfg, videosUntouched, survivors, removedCards: cards.length - survivors.length });
}
writeFileSync(R + 'tests/fixtures/json-lockupkinds-vectors.json.gz', zlib.gzipSync(Buffer.from(JSON.stringify(out2)), { level: 9 }));
console.log(JSON.stringify(out2.kinds)); for (const r of out2.rows) console.log(r[0].slice(0, 60), JSON.stringify(r[1]));
for (const c of out2.cases) console.log(c.name, 'cardsRemoved', c.removedCards, 'of', cards.length, 'survivors', c.survivors.length);
