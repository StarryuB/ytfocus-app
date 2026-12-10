// DOM vs JSON normalisation equivalence. KT = HAND TRANSLATION to JS of JsonFilter.kt norm()/Kw.matches() (same steps, same order, Kotlin/Java semantics noted inline); Kotlin is NOT run here.
// DOM = norm()/parseKw text sliced from the real injection.js and evaluated in a vm. Compared: (1) the 62 cases of inject-unicode-title-test, (2) norm() of every code point in 3 contexts.
// Any difference = FAIL (the two layers would decide differently for the same title). Run: node unicode-dom-json-equiv-test.mjs
import { readFileSync } from 'node:fs'; import vm from 'node:vm';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const a = js.indexOf('/* ---------- text normalization'), b = js.indexOf('/* ---------- keyword parsing');
const c0 = js.indexOf('var LN_RE'), c1 = js.indexOf('\n', c0);
const wh0 = js.indexOf('function wordHit'), wh1 = js.indexOf('function isWordAt');
if (a < 0 || b < a || c0 < 0) throw new Error('markers not found in injection.js');
const ctx = vm.createContext({});
vm.runInContext(js.slice(c0, c1 + 1) + js.slice(a, b) + js.slice(js.indexOf('function parseKw'), js.indexOf('var kws = arr(CFG.keywords)')) + 'this.norm = norm; this.parseKw = parseKw;', ctx);
const domNorm = ctx.norm;
// ---- KT: translation of JsonFilter.kt ----
const CF = /\p{Cf}+/gu, MARK_RUN = /(\P{M})(\p{M}+)|^\p{M}+/gu, KEEP = /^(?![\p{Script=Latin}\p{Script=Greek}\p{Script=Cyrillic}])\p{L}$/u;
const WS_RE = /[\s\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]+/g;
const ktWs = ch => /[\t\n\u000B\f\r \u001C-\u001F\u1680\u2000-\u2006\u2008-\u200A\u2028\u2029\u205F\u3000\u00A0\u2007\u202F]/.test(ch); // Kotlin Char.isWhitespace = Character.isWhitespace || isSpaceChar
const ktTrim = s => { let i = 0, j = s.length; while (i < j && ktWs(s[i])) i++; while (j > i && ktWs(s[j - 1])) j--; return s.slice(i, j); };
const foldMarksKt = t => t.replace(MARK_RUN, (m, b0, ms) => { if (b0 === undefined) return ''; if (KEEP.test(b0)) { return Array.from(ms).length > 16 ? b0 + Array.from(ms).slice(0, 16).join('') : m; } return b0; });
function ktNorm(s) {
  let t = foldMarksKt(s.replace(CF, '').replace(/\u2122/g, '').replace(/\u2120/g, '')).normalize('NFKD');   // JsonFilter.kt norm(): trade mark signs U+2122, U+2120 removed before NFKD
  t = t.replace(CF, '');                       // Kotlin strips Cf again after NFKD
  t = foldMarksKt(t).normalize('NFC');
  t = t.replace(/[đĐðÐ]/g, 'd');
  return ktTrim(t.toLowerCase().replace(/\u00DF/g, 'ss').replace(/\u03C2/g, '\u03C3').replace(/\u0131/g, 'i').replace(/[\u2018\u2019\u201B\u2032]/g, "'").replace(/[\u201C\u201D\u201F]/g, '"').replace(WS_RE, ' '));
}
const isWordCp = cp => /[\p{L}\p{N}\p{M}]/u.test(String.fromCodePoint(cp)); // Kotlin isWordCp: Lu Ll Lt Lm Lo Nd Nl No Mn Me Mc = \p{L}\p{N}\p{M}
function ktWordHit(text, hay) {
  if (!text) return false; let from = 0;
  for (;;) { const at = hay.indexOf(text, from); if (at < 0) return false; const end = at + text.length;
    const split = (at > 0 && /[\uDC00-\uDFFF]/.test(hay[at]) && /[\uD800-\uDBFF]/.test(hay[at - 1])) || (end < hay.length && /[\uD800-\uDBFF]/.test(hay[end - 1]) && /[\uDC00-\uDFFF]/.test(hay[end]));
    const before = at === 0 || !isWordCp(hay.codePointAt(at - 1 - (/[\uDC00-\uDFFF]/.test(hay[at - 1]) && at > 1 ? 1 : 0)));
    if (!split && before && (end >= hay.length || !isWordCp(hay.codePointAt(end)))) return true; from = at + 1; }
}
function ktMatch(kwRaw, title) { // Kw init + matches, exclusions ignored (cases have none)
  const parts = kwRaw.replace(/\p{M}{17,}/gu, m => Array.from(m).slice(0, 16).join('')).normalize('NFKC').replace(/\p{Cf}/gu, '');
  let r = ktTrim(parts), mode = 0;
  if (r.startsWith('=')) { r = r.slice(1); mode = 1; } else if (r.startsWith('^')) { r = r.slice(1); mode = 2; }
  const phrase = ktNorm(r), hay = ktNorm(title);
  return mode === 1 ? ktWordHit(phrase, hay) : mode === 2 ? hay.startsWith(phrase) : hay.includes(phrase);
}
function domMatch(kwRaw, title) { const k = ctx.parseKw(kwRaw); if (!k) return false; const hay = domNorm(title);
  if (k.mode === 'word') { return ktWordHit(k.text, hay); } /* injection wordHit has the same rule (isWordAt); its own test: kw-boundary-test */ return k.mode === 'starts' ? hay.startsWith(k.text) : hay.includes(k.text); }
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; if (!ok) console.log(' FAIL', n, x || ''); };
// (1) the 62 cases: take the table from the sibling test file
const src = readFileSync(HERE + 'inject-unicode-title-test.mjs', 'utf8');
const tbl = src.slice(src.indexOf('const R = ['), src.indexOf('];\nlet pass') + 2);
const NFD = s => s.normalize('NFD'), NFC = s => s.normalize('NFC'); const vi = 'Việt Nam', E = 'e', DOT = '\u0323', CIRC = '\u0302';
const R = new Function('NFD', 'NFC', 'vi', 'E', 'DOT', 'CIRC', tbl.replace('const R = ', 'return '))(NFD, NFC, vi, E, DOT, CIRC);
const esc = s => JSON.stringify(s).replace(/[\u0080-\uFFFF]/g, c => '\\u' + c.charCodeAt(0).toString(16).padStart(4, '0')).slice(0, 70);
for (const [kw, title, want, note] of R) {
  const d = domMatch(kw, title), k = ktMatch(kw, title);
  check('case ' + note + ' kw=' + esc(kw) + ' title=' + esc(title), d === k && d === !!want, 'dom=' + d + ' json=' + k + ' want=' + want);
}
console.log('cases compared:', R.length);
// (2) norm() of every code point in contexts
const ctxs = [['x', 'y'], ['e', ''], ['\uD55C', ''], ['', '']]; let n = 0; const diffs = [];
for (let cp = 0; cp <= 0x10FFFF; cp++) { if (cp >= 0xD800 && cp <= 0xDFFF) continue; const ch = String.fromCodePoint(cp);
  for (const [p, q] of ctxs) { const s = p + ch + q; n++; const d = domNorm(s), k = ktNorm(s); if (d !== k) { if (diffs.length < 12) diffs.push([cp.toString(16), esc(d), esc(k)]); diffs.push; check('norm differs for U+' + cp.toString(16) + ' in ' + esc(p + '·' + q), false, 'dom=' + esc(d) + ' json=' + esc(k)); } } }
console.log('norm() strings compared:', n);
check('norm() equal for every code point in 4 contexts', diffs.length === 0, diffs.length + ' differing');
console.log(`ran ${R.length + 1} groups (${R.length} cases + ${n} norm strings): ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
