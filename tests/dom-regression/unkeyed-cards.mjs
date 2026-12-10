// Oracle: every object that is a video card (videoId or watchEndpoint, plus a title) in the real ytInitialData, grouped by owning *Renderer/*ViewModel key,
// marked in VIDEO_KEYS (JsonFilter walks it) or not, and whether it sits under a subtree JsonFilter drops wholesale (endScreen, autoplay).
import { readFileSync, readdirSync } from 'node:fs'; import zlib from 'node:zlib';
const DIR = process.argv[2] || new URL('./fixtures/wire', import.meta.url).pathname; const R = new URL('../../', import.meta.url).pathname;
const kt = readFileSync(R + 'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt', 'utf8'); const vk = kt.slice(kt.indexOf('val VIDEO_KEYS = setOf('), kt.indexOf(')', kt.indexOf('val VIDEO_KEYS = setOf(') + 20)); const VIDEO_KEYS = new Set([...vk.matchAll(/"(\w+)"/g)].map(m => m[1]));
const SHORTS = new Set(['reelItemRenderer','shortsLockupViewModel','reelShelfRenderer']);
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

// subtrees the Kotlin side drops wholesale: OLD = endScreen (hideEndscreen) + contents.*.autoplay (disableAutoplay); NEW (this lane) also playerOverlays.playerOverlayRenderer.autoplay
const oldDrop = p => p.includes('endScreen') || (p[0] === 'contents' && p.includes('autoplay')); const newDrop = p => oldDrop(p) || (p[0] === 'playerOverlays' && p.includes('autoplay'));
const txt = n => { let o = []; const w = (x, d) => { if (d > 12 || !x) return; if (typeof x === 'string') return; if (Array.isArray(x)) return x.forEach(y => w(y, d + 1)); if (x.simpleText) o.push(x.simpleText); if (typeof x.content === 'string') o.push(x.content); if (x.text && typeof x.text === 'string') o.push(x.text); if (x.runs) x.runs.forEach(r => r.text && o.push(r.text)); for (const k of Object.keys(x)) if (!/endpoint|command|menu|accessib|thumbnail/i.test(k)) w(x[k], d + 1); }; w(n, 0); return o.join(' | ').slice(0, 90); };
const isCard = n => n.videoId || (n.navigationEndpoint && n.navigationEndpoint.watchEndpoint) || (n.onTap && JSON.stringify(n.onTap).includes('watchEndpoint')) || (n.rendererContext && JSON.stringify(n.rendererContext).includes('watchEndpoint')) || (n.contentId && n.contentType);
const all = [];
for (const fn of readdirSync(DIR).filter(f => /\.html(\.gz)?$/.test(f)).sort()) {
  const raw = readFileSync(DIR + '/' + fn); const html = (fn.endsWith('.gz') ? zlib.gunzipSync(raw) : raw).toString('utf8'); const d = extract(html, 'ytInitialData'); if (!d) { console.log(fn, 'no ytInitialData'); continue; }
  const by = {};
  const walk = (n, path, owner) => {
    if (Array.isArray(n)) return n.forEach((x, i) => walk(x, path, owner));
    if (!n || typeof n !== 'object') return;
    for (const [k, v] of Object.entries(n)) {
      if (v && typeof v === 'object' && !Array.isArray(v) && /(Renderer|ViewModel|Lockup|Model)$/.test(k) && isCard(v) && !owner.nested) {
        const dropped = oldDrop(path); const nd = newDrop(path);
        const key = k; const e = by[key] ||= { n: 0, inKeys: VIDEO_KEYS.has(k) || SHORTS.has(k), dropped: 0, sample: '', paths: new Set() };
        e.n++; if (dropped) e.dropped++; if (nd) e.nd = (e.nd || 0) + 1; if (!e.sample) e.sample = txt(v); e.paths.add(path.slice(-4).join('.'));
        walk(v, path.concat(k), { nested: false }); continue;
      }
      walk(v, path.concat(k), owner);
    }
  };
  walk(d, [], {});
  for (const [k, e] of Object.entries(by).sort((a, b) => b[1].n - a[1].n)) all.push({ page: fn.replace(/\.html(\.gz)?$/, ''), key: k, n: e.n, inVIDEO_KEYS: e.inKeys, droppedOLD: e.dropped, droppedNEW: e.nd || 0, paths: [...e.paths].slice(0, 2).join(' ; '), sample: e.sample });
}
console.log(JSON.stringify(all.filter(r => !r.inVIDEO_KEYS || process.argv[3] === 'all'), null, 0).replace(/\},\{/g, '},\n{'));
