// every object holding "videoId" (any key name, any depth) in the real ytInitialData, grouped by the nearest ancestor key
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
const rows = {};
for (const fn of readdirSync(DIR).filter(f => /\.html(\.gz)?$/.test(f)).sort()) {
  const raw = readFileSync(DIR + '/' + fn); const html = (fn.endsWith('.gz') ? zlib.gunzipSync(raw) : raw).toString('utf8'); const d = extract(html, 'ytInitialData'); if (!d) continue;
  const page = fn.replace(/\.html(\.gz)?$/, '');
  // owner = nearest ancestor key that is in VIDEO_KEYS (walk filters it), else nearest key
  const walk = (n, keys) => {
    if (Array.isArray(n)) return n.forEach(x => walk(x, keys));
    if (!n || typeof n !== 'object') return;
    if (typeof n.videoId === 'string') {
      const owner = [...keys].reverse().find(k => VK.has(k)); const near = keys[keys.length - 1] || '(root)';
      const k = owner ? 'under ' + owner : near; const r = rows[page + ' | ' + k + (owner ? '' : ' [' + keys.slice(-3).join('.') + ']')] ||= { n: 0, covered: !!owner }; r.n++;
    }
    for (const [k, v] of Object.entries(n)) walk(v, keys.concat(k));
  };
  walk(d, []);
}
for (const [k, r] of Object.entries(rows)) console.log(r.covered ? 'COVERED  ' : 'UNCOVERED', String(r.n).padStart(3), k);
