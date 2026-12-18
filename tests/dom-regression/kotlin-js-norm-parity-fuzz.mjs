// JS (injection.js, real) vs Kotlin (JsonFilter.norm / Kw, SIMULATED in JS from the Kotlin source, line by line). No JVM: a divergence in a Java library
// (Normalizer, lowercase, Unicode tables) cannot be found here; only structural / ordering / rule divergences can.
// Usage: node tests/dom-regression/kotlin-js-norm-parity-fuzz.mjs [--tsv FILE] [--red] [--emit DIR]
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const ix = s => { const i = src.indexOf(s); if (i < 0) { console.error('FAIL slice', s); process.exit(2); } return i; };
/* One slice covers norm..cardBlocked, which holds norm, normExact, tonePos, capMarks, parseKw and kwMatches; the
   markers this used to pin (a section comment and the Aho-Corasick note) no longer exist in injection.js, so --emit
   could not run at all. The page hands every text in both forms (folded + accents kept), so the harness does too. */
const a = ix('  function norm(s)'), b = ix('  function cardBlocked(');
const J = new Function('CFG', 'arr', src.slice(a, b) + 'return { norm: norm, normExact: normExact, parseKw: parseKw, kwMatches: kwMatches };')({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], whitelist: [], whitelistOn: false }, x => Array.isArray(x) ? x : []);
// ---- Kotlin simulation (JsonFilter.kt) ----
const CF = /\p{Cf}+/gu, LONG = /\p{M}{17,}/gu, MARK_RUN = /(\P{M})(\p{M}+)|^\p{M}+/gu, KEEP = /^(?![\p{Script=Latin}\p{Script=Greek}\p{Script=Cyrillic}])\p{L}$/u;
const KWS = /[\s\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]+/g; // Kotlin WS_RE (Java \s is ASCII only, the rest listed)
const kTrim = s => { let i = 0, j = s.length; const ws = ch => /[\s\u001C-\u001F\u2007\u202F\u00A0]/.test(ch); while (i < j && ws(s[i])) i++; while (j > i && ws(s[j - 1])) j--; return s.slice(i, j); }; // Kotlin String.trim() = isWhitespace || isSpaceChar
const kFold = t => t.replace(MARK_RUN, (m, b, ms) => { if (b === undefined) return ''; if (KEEP.test(b)) { const arr = Array.from(ms); return arr.length > 16 ? b + arr.slice(0, 16).join('') : m; } return b; });
const kNorm = s => { let t = kFold(s.replace(CF, '').replace(/\u2122/g, '').replace(/\u2120/g, '')).normalize('NFKD'); t = t.replace(CF, ''); t = kFold(t); t = t.normalize('NFC'); t = t.replace(/đ/g, 'd').replace(/Đ/g, 'd').replace(/ð/g, 'd').replace(/Ð/g, 'd');
  t = t.toLowerCase().replace(/\u00DF/g, 'ss').replace(/\u03C2/g, '\u03C3').replace(/\u0131/g, 'i').replace(/[\u2018\u2019\u201B\u2032]/g, "'").replace(/[\u201C\u201D\u201F]/g, '"').replace(KWS, ' '); return kTrim(t); };
const isWordCp = cp => /[\p{L}\p{N}\p{M}]/u.test(String.fromCodePoint(cp));
const kWordHit = (text, hay) => { if (!text) return false; let from = 0; for (;;) { const at = hay.indexOf(text, from); if (at < 0) return false; const end = at + text.length;
  const split = (at > 0 && /[\uDC00-\uDFFF]/.test(hay[at]) && /[\uD800-\uDBFF]/.test(hay[at - 1])) || (end < hay.length && /[\uD800-\uDBFF]/.test(hay[end - 1]) && /[\uDC00-\uDFFF]/.test(hay[end]));
  const before = at === 0 ? null : hay.codePointAt(at - 1 - ((hay.charCodeAt(at - 1) >= 0xDC00 && hay.charCodeAt(at - 1) <= 0xDFFF && at > 1 && hay.charCodeAt(at - 2) >= 0xD800 && hay.charCodeAt(at - 2) <= 0xDBFF) ? 1 : 0));
  if (!split && (at === 0 || !isWordCp(before)) && (end >= hay.length || !isWordCp(hay.codePointAt(end)))) return true; from = at + 1; } };
const EXCL = /(?:^|[\t\n\u000B\f\r \u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\uFEFF])!/;
// ---- the accent rule of 2026-12-17, as JsonFilter.kt implements it: normExact keeps the accents, a rule that carries
//      an accent of its own is compared against that form, every other rule against the folded one ----
const kCap = t => t.replace(MARK_RUN, (m, b, ms) => { if (b === undefined) return ''; const arr = Array.from(ms); return arr.length > 16 ? b + arr.slice(0, 16).join('') : m; });
const TONE = '[\u0300\u0301\u0309\u0303\u0323]';
const kTone = t => t.normalize('NFD').replace(new RegExp('([oO])(' + TONE + ')([aAeEyY])', 'g'), '$1$3$2').replace(new RegExp('([uU])(' + TONE + ')([yY])', 'g'), '$1$3$2').normalize('NFC');
const kNormExact = s => { let t = kTone(kCap(s.replace(CF, '').replace(/\u2122/g, '').replace(/\u2120/g, ''))).normalize('NFKC'); t = t.replace(CF, ''); t = t.normalize('NFC');
  t = t.toLowerCase().replace(/\u00DF/g, 'ss').replace(/\u03C2/g, '\u03C3').replace(/\u0131/g, 'i').replace(/[\u2018\u2019\u201B\u2032]/g, "'").replace(/[\u201C\u201D\u201F]/g, '"').replace(KWS, ' '); return kTrim(t); };
const kAccented = s => /[\u0111\u0110]/.test(s) || /\p{M}/u.test(s.normalize('NFD'));
const kForm = (x, foldAll) => (!foldAll && kAccented(x)) ? kNormExact(x) : kNorm(x);
const kKw = (raw0, foldAll = false) => { const parts = kTrim(raw0.replace(LONG, m => Array.from(m).slice(0, 16).join('')).replace(/\u2122/g, '').replace(/\u2120/g, '').normalize('NFKC').replace(/\p{Cf}/gu, '')).split(EXCL);
  const excl = parts.slice(1).map(x => { x = kTrim(x); const w = x.startsWith('='); if (w) x = x.slice(1); const t = kForm(x, foldAll); return t ? { t, w, ex: !foldAll && kAccented(x) } : null; }).filter(Boolean);
  let r = kTrim(parts[0]), mode = 0; if (r.startsWith('=')) { r = r.slice(1); mode = 1; } else if (r.startsWith('^')) { r = r.slice(1); mode = 2; }
  const exact = !foldAll && kAccented(r), phrase = kForm(r, foldAll); return phrase ? { mode, phrase, exact, excl } : null; };
const kMatches = (k, h) => { const hay = k.exact ? h.exact : h.fold; if (!hay) return false;
  const hit = k.mode === 1 ? kWordHit(k.phrase, hay) : k.mode === 2 ? hay.startsWith(k.phrase) : hay.includes(k.phrase);
  return hit && !k.excl.some(e => { const hh = e.ex ? h.exact : h.fold; if (!hh) return false; return e.w ? kWordHit(e.t, hh) : hh.includes(e.t); }); };
// ---- inputs ----
const text = o => !o ? '' : typeof o === 'string' ? o : o.simpleText || (Array.isArray(o.runs) ? o.runs.map(r => r.text || '').join('') : '') || o.content || '';
const cards = new Map();
const walk = o => { if (Array.isArray(o)) { o.forEach(walk); return; } if (!o || typeof o !== 'object') return; const id = typeof o.videoId === 'string' ? o.videoId : (o.contentType === 'LOCKUP_CONTENT_TYPE_VIDEO' ? o.contentId : null);
  if (id) { let t = text(o.title) || text(o.headline); try { t = t || o.metadata.lockupMetadataViewModel.title.content; } catch {} if (t && t.trim() && t.length < 300) cards.set(id + '|' + t.trim(), t.trim()); } for (const k in o) walk(o[k]); };
const dir = path.join(root, 'tests/fixtures/json-corpus');
for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.json.gz'))) { try { walk(JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(dir, f))).toString('utf8'))); } catch {} }
try { walk(JSON.parse(fs.readFileSync(path.join(root, 'tests/fixtures/real-card-parity.json'), 'utf8'))); } catch {}
const ti = process.argv.indexOf('--tsv'); if (ti > 0) for (const line of fs.readFileSync(process.argv[ti + 1], 'utf8').split('\n')) { if (!line || line[0] === '#') continue; const f = line.split('\t'); if (f.length >= 6) cards.set(f[3] + '|' + f[4], f[4]); }
const titles = [...cards.values()];
const HARD = ['ı', 'I', 'İ', 'i̇', '™', '℠', 'ß', 'ẞ', 'STRASSE', 'đ', 'Đ', 'ð', 'Ð', 'a\u00A0b', 'ａｉ', 'ＡＩ', '👨‍👩‍👧', '❤️', '🇻🇳', 'e\u0301', 'é', 'e\u0323\u0302', 'ế', 'ε\u0301', 'ς', 'Σ', 'ΟΔΟΣ', 'ᄀ\u1161', '가', '\u0E01\u0E34', 'क\u093F', '\u200Bzw', 'a\u200Db', '\uFEFF', 'Ａ！', '！x', '＝go', "’", '“q”', 'ǆ', 'ǅ', 'ﬁ', 'ﬃ', '㌀', '①', '𝐇𝐞𝐥𝐥𝐨', 'x\u0300\u0301\u0302\u0303\u0304\u0305\u0306\u0307\u0308\u0309\u030A\u030B\u030C\u030D\u030E\u030F\u0310\u0311', '\uD83D', '\uDE00', '😀', 'a😀b', 'ǰ', 'ŉ', 'ſ', 'K', 'Å', 'Ω', '\u001Cx\u001F', '\u0085', '\u180E', '\u2007x', '\u2028', 'a  b'];
let seed = 12345; const rnd = n => (seed = (seed * 1103515245 + 12345) & 0x7fffffff) % n; const pick = l => l[rnd(l.length)];
const words = [...new Set(titles.flatMap(t => t.split(/[\s|\-–—:()\[\]]+/)).filter(w => w.length > 1))];
const mut = s => { const m = rnd(8); if (m === 0) return s.toUpperCase(); if (m === 1) return s.normalize('NFD'); if (m === 2) return s.normalize('NFC'); if (m === 3) return s + pick(HARD); if (m === 4) return pick(HARD) + s; if (m === 5) return s.slice(0, 1 + rnd(Math.max(1, s.length))); return s; };
const pairs = [];
for (const h of HARD) for (const k of HARD) pairs.push([k, 'x ' + h + ' y']), pairs.push(['=' + k, h]);
while (pairs.length < 5200) { const t = mut(pick(titles)), w = mut(pick(words)); const pre = pick(['', '', '=', '^', '=', '']); const ex = rnd(6) === 0 ? ' !' + pick(['=', '']) + pick(words).slice(0, 4) : ''; pairs.push([pre + w + ex, rnd(3) === 0 ? t + pick(HARD) : t]); }
let nd = 0, normDiff = 0, shown = 0; const diffs = [];
const hex = s => Array.from(s).map(c => c.codePointAt(0).toString(16)).join(' ');
for (const [k, h] of pairs) {
  const jn = J.norm(h), kn = kNorm(h); if (jn !== kn) { normDiff++; if (diffs.length < 8) diffs.push(`NORM ${JSON.stringify(h)} [${hex(h)}] js=${JSON.stringify(jn)} kt=${JSON.stringify(kn)}`); }
  const jk = J.parseKw(k), kk = kKw(k);
  const jm = !!jk && J.kwMatches(jk, J.norm(h), J.normExact(h));
  const km = !!kk && kMatches(kk, { fold: kNorm(h), exact: kNormExact(h) });
  if (!!jk !== !!kk || jm !== km) { nd++; if (diffs.length < 16) diffs.push(`MATCH kw=${JSON.stringify(k)} [${hex(k)}] title=${JSON.stringify(h)} js=${jm} kt=${km} parsed js=${jk ? 1 : 0} kt=${kk ? 1 : 0}`); }
}
// every BMP+astral code point alone and in context
let cpDiff = []; for (let cp = 0; cp < 0x110000; cp++) { if (cp >= 0xD800 && cp <= 0xDFFF) continue; const s = 'a' + String.fromCodePoint(cp) + 'b'; if (J.norm(s) !== kNorm(s)) { cpDiff.push(cp); } }

const ei = process.argv.indexOf('--emit');
if (ei > 0) { // fixtures for NormParityFixtureTest.kt: strings as UTF-16 code units in hex (4 digits), space separated, "-" = empty
  const H = x => x.length ? Array.from({ length: x.length }, (_, i) => x.charCodeAt(i).toString(16).padStart(4, '0')).join(' ') : '-';
  const out = process.argv[ei + 1]; const rows = ['#keyword\ttitle\tjsMatch(0/1)\tjsMode(-1 dropped,0 contains,1 word,2 starts)\tjsNormTitle'];
  /* the page hands every text in both forms (folded + accents kept); the fixture records the same contract */
  for (const [k, h] of pairs) { const jk = J.parseKw(k); rows.push([H(k), H(h), jk && J.kwMatches(jk, J.norm(h), J.normExact(h)) ? 1 : 0, jk ? ({ contains: 0, word: 1, starts: 2 })[jk.mode] : -1, H(J.norm(h))].join('\t')); }
  fs.writeFileSync(path.join(out, 'norm-pairs.tsv'), rows.join('\n') + '\n');
  const cp = ['#codepoint(hex)\tjsNorm of "a"+cp+"b" (code units)'], same = []; for (let c = 0; c < 0x110000; c++) { if (c >= 0xD800 && c <= 0xDFFF) continue; const t = 'a' + String.fromCodePoint(c) + 'b', n = J.norm(t); if (n !== t.toLowerCase()) cp.push(c.toString(16) + '\t' + H(n)); else if (c % 5003 === 0) same.push(c.toString(16) + '\t' + H(n)); }
  fs.writeFileSync(path.join(out, 'norm-codepoints.tsv'), cp.concat(same).join('\n') + '\n');
  console.log(`emitted ${pairs.length} pairs, ${cp.length - 1} changed code points + ${same.length} unchanged controls to ${out}`);
}
console.log(`corpus ${titles.length} titles; ${pairs.length} (keyword,title) pairs + all ${0x110000 - 0x800} code points as "a<cp>b".`);
console.log(`norm differs on pair titles: ${normDiff}; match/parse differs: ${nd}; code points whose norm differs: ${cpDiff.length}${cpDiff.length ? ' e.g. ' + cpDiff.slice(0, 12).map(c => 'U+' + c.toString(16).toUpperCase()).join(' ') : ''}`);
diffs.forEach(d => console.log('  ' + d));
if (process.argv.includes('--red') && (nd + normDiff + cpDiff.length)) process.exit(1);
