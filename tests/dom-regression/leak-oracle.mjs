// Keyword leak oracle: card titles (VIDEO_KEYS cards) that reappear as visible strings OUTSIDE any VIDEO_KEYS card subtree in the same ytInitialData.
import { readFileSync, readdirSync } from 'node:fs'; import zlib from 'node:zlib';
const DIR = process.argv[2] || new URL('./fixtures/wire', import.meta.url).pathname; const R = new URL('../../', import.meta.url).pathname;
const kt = readFileSync(R + 'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt', 'utf8'); const vk = kt.slice(kt.indexOf('val VIDEO_KEYS = setOf('), kt.indexOf(')', kt.indexOf('val VIDEO_KEYS = setOf(') + 20)); const VK = new Set([...vk.matchAll(/"(\w+)"/g)].map(m => m[1]));
function jsStr(src, i) { // JS string literal at src[i] (quote), returns [value, endIndex]
  const q = src[i]; let out = ''; let j = i + 1;
  for (; j < src.length && src[j] !== q; j++) { if (src[j] !== '\\') { out += src[j]; continue; } const c = src[++j]; if (c === 'x') { out += String.fromCharCode(parseInt(src.substr(j + 1, 2), 16)); j += 2; } else if (c === 'u') { out += String.fromCharCode(parseInt(src.substr(j + 1, 4), 16)); j += 4; } else if (c === 'n') out += '\n'; else if (c === 't') out += '\t'; else if (c === 'r') out += '\r'; else out += c; }
  return [out, j];
}
function extract(html, v) {
  const m = new RegExp('(?:var\\s+)?(?:window\\[?[\'"]?)?' + v + '[\'"\\]]?\\s*=\\s*').exec(html); if (!m) return null; let i = m.index + m[0].length;
  if (html[i] === "'" || html[i] === '"') { try { return JSON.parse(jsStr(html, i)[0]); } catch { return null; } }
  if (html.startsWith('JSON.parse(', i)) { i += 11; try { return JSON.parse(jsStr(html, i)[0]); } catch { return null; } }
  if (html[i] !== '{') return null;
  let d = 0, q = false, esc = false, j = i; for (; j < html.length; j++) { const c = html[j]; if (q) { if (esc) esc = false; else if (c === '\\') esc = true; else if (c === '"') q = false; continue; } if (c === '"') q = true; else if (c === '{') d++; else if (c === '}') { d--; if (d === 0) break; } }
  try { return JSON.parse(html.slice(i, j + 1)); } catch { return null; }
}
const tx = x => { if (!x) return ''; if (typeof x === 'string') return x; if (x.simpleText) return x.simpleText; if (x.runs) return x.runs.map(r => r.text || '').join(''); if (typeof x.content === 'string') return x.content; return ''; };
const cardTitle = c => { const t = tx(c.title) || tx(c.headline) || tx(c.videoTitle) || tx(c.metadata?.lockupMetadataViewModel?.title); return t; };
const cardChan = c => { const r = c.metadata?.lockupMetadataViewModel?.metadata?.contentMetadataViewModel?.metadataRows?.[0]?.metadataParts?.[0]?.text; return tx(r) || tx(c.longBylineText) || tx(c.ownerText) || tx(c.shortBylineText) || tx(c.bylineText) || ''; };
const norm = s => s.normalize('NFKD').toLowerCase().replace(/\s+/g, ' ').trim();
const rows = {};
for (const fn of readdirSync(DIR).filter(f => /\.html(\.gz)?$/.test(f)).sort()) {
  const raw = readFileSync(DIR + '/' + fn); const html = (fn.endsWith('.gz') ? zlib.gunzipSync(raw) : raw).toString('utf8'); const d = extract(html, 'ytInitialData'); if (!d) continue; const page = fn.replace(/\.html(\.gz)?$/, '');
  const titles = new Map(), chans = new Map();
  const c1 = n => { if (Array.isArray(n)) return n.forEach(c1); if (n && typeof n === 'object') for (const [k, v] of Object.entries(n)) { if (VK.has(k) && v && typeof v === 'object') { const t = norm(cardTitle(v)); if (t.length >= 8) titles.set(t, k); const c = norm(cardChan(v)); if (c.length >= 4) chans.set(c, k); } c1(v); } };
  c1(d);
  const walk = (n, keys, inCard) => {
    if (Array.isArray(n)) return n.forEach(x => walk(x, keys, inCard));
    if (n && typeof n === 'object') { for (const [k, v] of Object.entries(n)) walk(v, keys.concat(k), inCard || VK.has(k)); return; }
    if (typeof n !== 'string' || inCard || n.length < 8) return; const s = norm(n);
    for (const [t, ck] of titles) if (s.includes(t)) { const g = keys.filter(k => !/^\d+$/.test(k)).slice(-4).join('.'); const r = rows[page + ' | TITLE | ' + g] ||= { n: 0, ex: n.slice(0, 70) }; r.n++; break; }
    for (const [c] of chans) if (s.includes(c) && s.length < 200) { const g = keys.filter(k => !/^\d+$/.test(k)).slice(-4).join('.'); const r = rows[page + ' | CHAN  | ' + g] ||= { n: 0, ex: n.slice(0, 70) }; r.n++; break; }
  };
  walk(d, [], false);
  console.log('#', page, 'card titles', titles.size, 'card channels', chans.size);
}
for (const [k, r] of Object.entries(rows)) console.log(String(r.n).padStart(4), k, '::', JSON.stringify(r.ex));
