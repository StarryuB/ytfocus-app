import { readFileSync } from 'node:fs'; import zlib from 'node:zlib';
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
const f = process.argv[2]; const raw = readFileSync(f); const html = (f.endsWith('.gz') ? zlib.gunzipSync(raw) : raw).toString('utf8'); const d = extract(html, 'ytInitialData');
const find = (n, key, path, out) => { if (Array.isArray(n)) return n.forEach((x, i) => find(x, key, path + '[' + i + ']', out)); if (n && typeof n === 'object') for (const [k, v] of Object.entries(n)) { if (k === key) out.push([path + '.' + k, v]); find(v, key, path + '.' + k, out); } return out; };
const pf = find(d, 'webPrefetchData', '', []);
for (const [p, v] of pf) { console.log('PATH', p); console.log(JSON.stringify(v).slice(0, 700)); }
const ids = new Set(); const walk = n => { if (Array.isArray(n)) return n.forEach(walk); if (n && typeof n === 'object') { if (n.watchEndpoint?.videoId) ids.add(n.watchEndpoint.videoId); for (const v of Object.values(n)) walk(v); } }; pf.forEach(([, v]) => walk(v)); console.log('prefetch ids', [...ids]);
const owners = {}; const w2 = (n, keys) => { if (Array.isArray(n)) return n.forEach(x => w2(x, keys)); if (n && typeof n === 'object') { if (typeof n.videoId === 'string' && ids.has(n.videoId) && !keys.includes('webPrefetchData')) { const o = [...keys].reverse().find(k => /(Renderer|ViewModel)$/.test(k)) || keys.slice(-1)[0]; (owners[n.videoId] ||= new Set()).add(o); } for (const [k, v] of Object.entries(n)) w2(v, keys.concat(k)); } };
w2(d, []); for (const [id, s] of Object.entries(owners)) console.log(id, '->', [...s].join(', '));
// card ids by VIDEO_KEYS-ish cards
