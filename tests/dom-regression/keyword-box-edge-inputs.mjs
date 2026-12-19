// Keyword box, pasted / typed edge inputs. Box text -> KeywordText.lines + dedupe + KeywordLint (Kotlin, SIMULATED in JS from the Kotlin source; no JVM) -> real injection.js parseKw/kwMatches.
// Per case: the stored lines, the lint issues, whether the intended title is hidden. "intent" = what the user plainly meant.
// Usage: node tests/dom-regression/keyword-box-edge-inputs.mjs [--red]   (--red: exit 1 if a certain-wrong row fails)
import fs from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const ix = s => { const i = src.indexOf(s); if (i < 0) { console.error('FAIL slice', s); process.exit(2); } return i; };
const a = ix('  function norm(s) {'), b = ix('  var kws = packRules(CFG.keywords'), c0 = ix('  function kwMatches('), c1 = ix('  var ytfStats = ');
const J = new Function('CFG', 'arr', src.slice(a, b) + src.slice(c0, c1) + 'return { norm: norm, normExact: normExact, parseKw: parseKw, kwMatches: kwMatches };')({}, x => x);
// ---- KeywordText.kt (simulated) ----
const SPLIT = /\r\n|[\n\r\u000B\u000C\u0085\u2028\u2029]/;
const pad = c => /[\s\u00A0\u2007\u202F\u200B\uFEFF\u2060\p{Cc}\p{Cf}]/u.test(c);
const trimPad = s => { let i = 0, j = s.length; while (i < j && pad(s[i])) i++; while (j > i && pad(s[j - 1])) j--; return s.slice(i, j); };
const joins = cp => /[\p{Mn}\p{Me}\p{Mc}]/u.test(String.fromCodePoint(cp)) || cp === 0x200D || (cp >= 0xFE00 && cp <= 0xFE0F) || (cp >= 0x1F3FB && cp <= 0x1F3FF) || (cp >= 0xE0020 && cp <= 0xE007F);
const cut = (l, max = 200) => { const cps = Array.from(l); if (cps.length <= max) return l; let e = max; while (e > 0 && e < cps.length && (joins(cps[e].codePointAt(0)) || cps[e - 1].codePointAt(0) === 0x200D)) e--; return cps.slice(0, e === 0 ? max : e).join(''); };
const lines = s => s.split(SPLIT).map(trimPad).filter(Boolean).slice(0, 2000).map(x => trimPad(cut(x))).filter(Boolean);
const dkey = l => l.normalize('NFKC').toLowerCase().replace(/\u00DF/g, 'ss').replace(/\u03C2/g, '\u03C3').replace(/\u0131/g, 'i').replace(/[\u2018\u2019\u201B\u2032]/g, "'").replace(/\s+/g, ' ');
const dedupe = l => { const seen = new Set(); return l.filter(x => { const k = dkey(x); if (seen.has(k)) return false; seen.add(k); return true; }); };
// ---- KeywordLint.kt (simulated) ----
const WS = '\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF';
const lint = line => { const s = line.normalize('NFKC').replace(/\p{Cf}/gu, '').trim(); if (!s) return []; const parts = s.split(new RegExp(`(?:^|[${WS}])!`)); const head = parts[0].trim(); const out = [];
  if (new RegExp(`[^${WS}]![^${WS}]`).test(s)) out.push('GLUED_BANG'); if (!head && parts.slice(1).some(p => p.trim().replace(/^=/, '').trim())) out.push('EXCLUSION_ONLY'); if (/^[=^][=^]/.test(head)) out.push('DOUBLE_MARKER'); return out; };
const run = (box, titles) => { const st = dedupe(lines(box)); const ks = st.map(J.parseKw).filter(Boolean); return { st, lint: st.flatMap(lint), over: false, hits: titles.map(t => ks.some(k => J.kwMatches(k, J.norm(t), J.normExact(t)))) }; };
// [name, box text, [titles that the user means to be hidden], [titles that must stay], kind, note]   kind: BUG = certain wrong, LIST = a pasted list artifact (proposal), OK
const N = (s, f) => s.normalize(f);
const T = [
 ['comma separated paste', 'python, java, rust', ['Python tutorial', 'Java basics', 'Rust intro'], ['Cooking pasta'], 'LIST', 'one line "python, java, rust": nothing matches, no warning'],
 ['semicolon separated paste', 'python; java; rust', ['Python tutorial', 'Java basics'], [], 'LIST', 'same'],
 ['tab separated paste (spreadsheet row)', 'python\tjava\trust', ['Python tutorial', 'Java basics'], [], 'LIST', 'tabs fold to spaces: one phrase "python java rust"'],
 ['full-width comma / ideographic comma', 'python，java、rust', ['Python tutorial'], [], 'LIST', 'same'],
 ['bullet list paste', '- python\n- java\n* rust\n• go', ['Python tutorial', 'Java basics'], [], 'LIST', 'the bullet is part of the keyword, so "- python" matches nothing unless the title has "- python"'],
 ['numbered list paste', '1. python\n2. java', ['Python tutorial'], [], 'LIST', 'same, "1. python"'],
 ['quoted phrase', '"lo fi"', ['lo fi beats'], [], 'LIST', 'quotes are part of the keyword'],
 ['curly quoted phrase', '“lo fi”', ['lo fi beats'], [], 'LIST', 'same, folded to straight quotes'],
 ['hashtag', '#shorts', ['Funny cat #shorts'], [], 'OK', ''],
 ['CRLF list', 'python\r\njava\r\n', ['Python tutorial', 'Java basics'], [], 'OK', ''],
 ['blank lines and padding', '\n\n  python  \n\t\n   \n java\u00A0\n', ['Python tutorial', 'Java basics'], [], 'OK', ''],
 ['U+2028 / VT / FF as separators', 'python\u2028java\u000Brust\u000Cgo', ['Python tutorial', 'Java basics', 'Rust intro'], [], 'OK', ''],
 ['same keyword in 3 cases + NFD', 'Tiếng Anh\nTIẾNG ANH\n' + N('tiếng anh', 'NFD'), ['Học tiếng Anh'], [], 'OK', 'dedupe keeps one'],
 ['telex half typed "tiê"', 'tiê', ['Tiên nữ'], ['Học tiếng Anh'], 'OK', 'the 2026-12-17 accent rule: ê is not ế, so "tiê" matches "Tiên" and not "tiếng"; only the unaccented "tie" folds both'],
 ['viqr "tie^"', 'tie^', ['Học tiếng Anh'], [], 'LIST', 'the ^ is literal when not first: matches nothing, no warning'],
 ['viqr "^tie" (start marker)', '^tie', ['Tiếng Anh cho người mới'], ['Học tiếng Anh'], 'OK', '^ at the start means "starts with"'],
 ['only markers', '=\n!\n^\n==\n!=\n=!', [], ['Anything at all', 'Học tiếng Anh'], 'OK', 'no line hides anything'],
 ['marker + space', '= python', ['Python tutorial'], [], 'OK', ''],
 ['single character', 'a', ['Cooking pasta', 'Học tiếng Anh', 'Java'], [], 'OK', 'documented: 1 letter hides almost everything, no warning (lint proposal on the list)'],
 ['single "=a"', '=a', [], ['Cooking pasta', 'Học tiếng Anh'], 'OK', 'whole word "a" only'],
 ['200+ chars keyword', 'x'.repeat(250), [], ['Anything'], 'OK', 'cut to 200 chars, the UI says over the limit'],
 ['200+ chars with exclusion at the end', 'python ' + 'y'.repeat(190) + ' !snake', [], ['Python snake'], 'OK', 'the exclusion is cut away: not a hide of Python snake because the long phrase never matches'],
 ['emoji ZWJ at the 200 cut', '👨‍👩‍👧'.repeat(70), [], [], 'OK', 'cut leaves whole families'],
 ['curly apostrophe keyword', 'don’t stop', ["Don't stop believing"], [], 'OK', ''],
 ['exclusion typed with ! glued', 'python!snake', ['Python!snake'], ['Python tutorial'], 'OK', 'lint GLUED_BANG'],
 ['exclusion only', '!snake', [], ['Python snake'], 'OK', 'lint EXCLUSION_ONLY'],
 ['dedupe keeps "=x" and "x" apart', '=go\ngo', ['Go tutorial'], [], 'OK', ''],
 ['NFD Vietnamese keyword pasted from a PDF', N('phản ứng cư dân mạng', 'NFD'), ['Phản ứng cư dân mạng'], [], 'OK', ''],
 ['keyword with a trailing combining mark only', 'python\u0301', [], ['Python tutorial'], 'OK', 'the accent rule keeps the mark: "pythoń" is not "python", so a stray combining mark makes the keyword match nothing'],
 ['keyword that is only a combining mark', '\u0302', [], ['Anything'], 'OK', 'drops to empty in the matcher'],
 ['emoji keyword with VS16', '❤️', ['I ❤ you', 'I ❤️ you'], [], 'OK', 'VS16 is a mark and folds: the plain heart matches too'],
];
let bad = 0, list = 0; const out = [];
for (const [name, box, want, keep, kind, note] of T) {
  const r = run(box, [...want, ...keep]); const wantHit = want.every((_, i) => r.hits[i]), keepOk = keep.every((_, i) => !r.hits[want.length + i]); const ok = wantHit && keepOk;
  const lines_ = r.st.length > 3 ? r.st.length + ' lines' : JSON.stringify(r.st).slice(0, 70);
  if (!ok) { if (kind === 'BUG' || kind === 'OK') { bad++; out.push(`FAIL ${name}: stored ${lines_} lint [${r.lint}] hits ${r.hits.map(Number).join('')} -- ${note}`); } else { list++; out.push(`LIST ${name}: stored ${lines_} lint [${r.lint}] intended hidden: ${want.map((_, i) => r.hits[i] ? 'yes' : 'NO').join('/')} -- ${note}`); } }
}
console.log(`${T.length} box inputs. Rows where the matcher does something other than a user plainly meant: ${list} pasted-list artifacts (stay silent, no lint), ${bad} bugs/failed controls.`);
out.forEach(l => console.log('  ' + l));
if (process.argv.includes('--red') && bad) process.exit(1);
