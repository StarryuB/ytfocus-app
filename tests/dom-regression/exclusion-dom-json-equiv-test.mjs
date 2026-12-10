// DOM vs JSON EXCLUSION ("!") equivalence, keyword modes contains/=/^. KT = HAND TRANSLATION to JS of JsonFilter.kt norm()/Kw.matches() (same steps, same order, Kotlin/Java semantics noted inline); Kotlin is NOT run here.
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
vm.runInContext(js.slice(c0, c1 + 1) + js.slice(a, b) + js.slice(js.indexOf('function parseKw'), js.indexOf('var kws = arr(CFG.keywords)')) + js.slice(wh0, js.indexOf('\n  }\n', wh0) + 5) + 'this.norm = norm; this.parseKw = parseKw; this.wordHit = wordHit;', ctx);
const domNorm = ctx.norm;
// ---- KT: translation of JsonFilter.kt ----
const CF = /\p{Cf}+/gu, MARK_RUN = /(\P{M})(\p{M}+)|^\p{M}+/gu, KEEP = /^(?![\p{Script=Latin}\p{Script=Greek}\p{Script=Cyrillic}])\p{L}$/u;
const WS_RE = /[\s\u00a0\u1680\u2000-\u200a\u2028\u2029\u202f\u205f\u3000]+/g;
const ktWs = ch => /[\t\n\u000B\f\r \u001C-\u001F\u1680\u2000-\u2006\u2008-\u200A\u2028\u2029\u205F\u3000\u00A0\u2007\u202F]/.test(ch); // Kotlin Char.isWhitespace = Character.isWhitespace || isSpaceChar
const ktTrim = s => { let i = 0, j = s.length; while (i < j && ktWs(s[i])) i++; while (j > i && ktWs(s[j - 1])) j--; return s.slice(i, j); };
const foldMarksKt = t => t.replace(MARK_RUN, (m, b0, ms) => { if (b0 === undefined) return ''; if (KEEP.test(b0)) { return Array.from(ms).length > 16 ? b0 + Array.from(ms).slice(0, 16).join('') : m; } return b0; });
function ktNorm(s) {
  let t = foldMarksKt(s.replace(CF, '')).normalize('NFKD');
  t = t.replace(CF, '');                       // Kotlin strips Cf again after NFKD
  t = foldMarksKt(t).normalize('NFC');
  t = t.replace(/[đĐðÐ]/g, 'd');
  return ktTrim(t.toLowerCase().replace(/\u00DF/g, 'ss').replace(/\u03C2/g, '\u03C3').replace(/[\u2018\u2019\u201B\u2032]/g, "'").replace(/[\u201C\u201D\u201F]/g, '"').replace(WS_RE, ' '));
}
const isWordCp = cp => /[\p{L}\p{N}\p{M}]/u.test(String.fromCodePoint(cp)); // Kotlin isWordCp: Lu Ll Lt Lm Lo Nd Nl No Mn Me Mc = \p{L}\p{N}\p{M}
function ktWordHit(text, hay) {
  if (!text) return false; let from = 0;
  for (;;) { const at = hay.indexOf(text, from); if (at < 0) return false; const end = at + text.length;
    const split = (at > 0 && /[\uDC00-\uDFFF]/.test(hay[at]) && /[\uD800-\uDBFF]/.test(hay[at - 1])) || (end < hay.length && /[\uD800-\uDBFF]/.test(hay[end - 1]) && /[\uDC00-\uDFFF]/.test(hay[end]));
    const before = at === 0 || !isWordCp(hay.codePointAt(at - 1 - (/[\uDC00-\uDFFF]/.test(hay[at - 1]) && at > 1 ? 1 : 0)));
    if (!split && before && (end >= hay.length || !isWordCp(hay.codePointAt(end)))) return true; from = at + 1; }
}

const EXCL_SPLIT = /(?:^|[\t\n\u000B\f\r \u00A0\u1680\u2000-\u200A\u2028\u2029\u202F\u205F\u3000\uFEFF])!/u; // as JsonFilter.EXCL_SPLIT
const ktParse = raw0 => { // Kw init + kws() filter (empty phrase dropped)
  const parts = ktTrim(raw0.replace(/\p{M}{17,}/gu, m => Array.from(m).slice(0, 16).join('')).normalize('NFKC').replace(/\p{Cf}/gu, '')).split(EXCL_SPLIT);
  const excl = parts.slice(1).map(p => { let x = ktTrim(p); const w = x.startsWith('='); if (w) x = x.slice(1); const t = ktNorm(x); return t ? { t, w } : null; }).filter(Boolean);
  let r = ktTrim(parts[0]), mode = 0; if (r.startsWith('=')) { r = r.slice(1); mode = 1; } else if (r.startsWith('^')) { r = r.slice(1); mode = 2; }
  const phrase = ktNorm(r); return phrase ? { mode, phrase, excl } : null;
};
const ktMatch = (kw, title) => { const k = ktParse(kw); if (!k) return false; const h = ktNorm(title);
  const hit = k.mode === 1 ? ktWordHit(k.phrase, h) : k.mode === 2 ? h.startsWith(k.phrase) : h.includes(k.phrase);
  return hit && !k.excl.some(e => e.w ? ktWordHit(e.t, h) : h.includes(e.t)); };
const domMatch = (kw, title) => { const k = ctx.parseKw(kw); if (!k) return false; const h = domNorm(title);
  const hit = k.mode === 'word' ? ctx.wordHit(k.text, h) : k.mode === 'starts' ? h.startsWith(k.text) : h.includes(k.text);
  return hit && !k.excl.some(e => e.word ? ctx.wordHit(e.text, h) : h.indexOf(e.text) !== -1); };
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; if (!ok) console.log(' FAIL', n, x || ''); };
const esc = s => JSON.stringify(s).replace(/[\u0080-\uFFFF]/g, c => '\\u' + c.charCodeAt(0).toString(16).padStart(4, '0')).slice(0, 70);
const titles = ['Game NBA finals', 'game', 'Gaming nba', 'the nba game', 'Nba', 'Game over', 'a game b', 'Minecraft Let\u2019s Play', 'Gam\u00e9 N\u00ceBA', 'GAME  NBA', 'x', '', 'game!nba', '!nba game', 'game nba!', 'Tr\u00f2 ch\u01a1i \u0111\u1ec9nh', 'ba\u00dfgame', '\ud83d\ude00 game', 'game\u3000nba'];
const SP = ['', ' ', '  ', '\t', '\u00a0', '\u3000', '\ufeff', '\u200b', '\u001f'];
const pre = ['game', '=game', '^game', 'a', '=nba', '^nba', '', ' ', '=', '^', 'tr\u00f2', '=gam\u00e9', '^g'];
const ex = ['!nba', '!=nba', '!nba !game', '!nba !nba', '!', '! ', '!=', '! nba', '!!nba', '!  nba', '!=  nba', '!x', '!\u0111', '!NBA', '!game', '!=game', '!\u00df', '!\uff4e\uff42\uff41', '!\u2019s'];
const kws = new Set();
for (const p of pre) for (const e of ex) for (const sp of SP) { kws.add(p + sp + e); kws.add(sp + p + sp + e + sp); }
for (const e of ex) { kws.add(e); kws.add(' ' + e); kws.add('x' + e); kws.add('game!nba'); kws.add('game\uff01nba'); kws.add('game \uff01nba'); kws.add('game !nba\n!x'); kws.add('game \u200b!nba'); kws.add('game!'); kws.add('game !'); kws.add('=game ! nba'); }
for (const p of pre) { kws.add(p); kws.add(p + ' '); kws.add(' ' + p); }
let n = 0, hid = 0; const seen = new Set();
for (const kw of kws) for (const t of titles) { n++; const d = domMatch(kw, t), k = ktMatch(kw, t); if (d) hid++; if (d !== k) check('kw=' + esc(kw) + ' title=' + esc(t), false, 'dom=' + d + ' json=' + k); else pass++; }
// parse level: both drop the same keywords
let np = 0; for (const kw of kws) { np++; const d = ctx.parseKw(kw), k = ktParse(kw); check('drop ' + esc(kw), (d === null) === (k === null), 'dom=' + !!d + ' json=' + !!k);
  if (d && k) { const ds = JSON.stringify([d.mode === 'word' ? 1 : d.mode === 'starts' ? 2 : 0, d.text, d.excl.map(e => [e.text, e.word])]), ks = JSON.stringify([k.mode, k.phrase, k.excl.map(e => [e.t, e.w])]); check('parse ' + esc(kw), ds === ks, ds + ' vs ' + ks); } }
// channel path: both build '=' + trimmed, strip leading = ^
const chans = ['Game', ' game ', '==game', '^game', '=^game', 'game !nba', '!nba', '', ' ', 'a!b']; let nc = 0;
for (const c of chans) { const raw = '=' + c.trim().replace(/^[=^]+/, ''); for (const t of titles) { nc++; if (domMatch(raw, t) !== ktMatch(raw, t)) check('chan ' + esc(c) + ' ' + esc(t), false); else pass++; } }
console.log('keywords', kws.size, 'x titles', titles.length, '=', n, 'decisions (', hid, 'DOM hits ); parsed', np, '; channel decisions', nc);
if (hid < 200 || n < 20000) { console.log('FAIL too few hits / cases'); fail++; }
console.log(`ran ${n + np + nc} comparisons: ${fail} fail`); process.exit(fail ? 1 : 0);
