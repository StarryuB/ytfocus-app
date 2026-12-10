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
for (const f of process.argv.slice(2).length ? process.argv.slice(2) : ["/tmp/wd/desk-watch.html", "/tmp/wd/mob-watch.html.gz"]) {
  const raw = readFileSync(f); const html = (f.endsWith('.gz') ? zlib.gunzipSync(raw) : raw).toString('utf8'); const d = extract(html, 'ytInitialPlayerResponse');
  if (!d) { console.log(f, 'no ytInitialPlayerResponse'); continue; }
  console.log(f, 'keys', Object.keys(d).join(','), '| status', d.playabilityStatus?.status, d.playabilityStatus?.reason || '');
  for (const k of ['endscreen', 'cards', 'autoplay', 'storyboards', 'adPlacements', 'playerAds']) console.log('  ', k, k in d ? JSON.stringify(d[k]).slice(0, 260) : 'absent');
  const titles = []; const w = n => { if (Array.isArray(n)) return n.forEach(w); if (n && typeof n === 'object') { for (const [k, v] of Object.entries(n)) { if ((k === 'title' || k === 'videoTitle') && v) titles.push(v.simpleText || (v.runs || []).map(r => r.text).join('') || ''); w(v); } } }; w(d.endscreen || {}); w(d.cards || {});
  console.log('   endscreen/cards title strings:', JSON.stringify(titles.slice(0, 6)), 'count', titles.length);
}
