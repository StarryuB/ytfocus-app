// Keyword syntax traps vs REAL titles. Same injection.js matcher (norm/parseKw/kwMatches slice), run on (A) a battery of keyword-line x title cases with the result a user would expect, (B) every real video title in tests/fixtures.
// Usage: node tests/dom-regression/keyword-syntax-vs-real-titles.mjs [--tsv FILE] [--red]   (--red: exit 1 if a "BUG" case fails)
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const ix = s => { const i = src.indexOf(s); if (i < 0) { console.error('FAIL slice', s); process.exit(2); } return i; };
const a = ix('  function norm(s)'), b = ix('  var kws = packRules('), c0 = ix('  function kwMatches('), c1 = ix('  var CONTAINERS = selList(');
const body = src.slice(a, b) + src.slice(c0, c1) + 'return { norm: norm, normExact: normExact, parseKw: parseKw, kwMatches: kwMatches };';
const M = new Function('CFG', 'arr', body)({}, x => x);
// kwMatches takes BOTH forms of the page text: (kw, folded, exact). Handing it only the folded string made every
// keyword that carries an accent miss, because a rule with an accent is compared against the exact form: three cases
// read as matcher bugs when the matcher was right (2026-12-20).
const hit = (line, hay) => { const k = M.parseKw(line); return !!k && M.kwMatches(k, M.norm(hay), M.normExact(hay)); };
// [keyword line, title, user expects a match?, kind, why]. kind BUG = a plainly wrong answer, TRAP = surprising but follows the documented rule, OK = control.
const N = (s, f) => s.normalize(f);
const T = [
 ['=c', 'Vitamin C benefits explained', 0, 'TRAP', 'letter C as a word in a non-language sense'],
 ['=c', 'C++ vs C# in 2024', 1, 'OK', 'C as a word before punctuation'],
 ['=c', 'Plan C: the backup', 0, 'TRAP', 'same'],
 ['=c', 'Learn C programming', 1, 'OK', ''],
 ['=c++', 'C++20 features you missed', 1, 'TRAP', 'digit glued to the keyword breaks the word boundary'],
 ['=c++', 'C++ tutorial', 1, 'OK', ''],
 ['=c#', 'C#8 new features', 1, 'TRAP', 'digit glued'],
 ['=python', 'Python3 in 10 minutes', 1, 'TRAP', 'digit glued'],
 ['=python', 'Python 3 in 10 minutes', 1, 'OK', ''],
 ['=java', 'Java8 streams', 1, 'TRAP', 'digit glued'],
 ['=ps', 'PS5 review', 1, 'TRAP', 'digit glued'],
 ['=go', 'Go! Go! Power Rangers', 0, 'TRAP', 'the verb, not the language'],
 ['=go', "Let's go to the beach", 0, 'TRAP', 'verb'],
 ['=go', 'Golang tutorial', 1, 'TRAP', 'whole word go does not match golang'],
 ['go', 'Google I/O keynote', 0, 'TRAP', 'contains mode: substring inside other words (the default)'],
 ['go', 'Category theory', 0, 'TRAP', 'same'],
 ['ai', 'He said the main thing', 0, 'TRAP', 'contains mode substring'],
 ['=ai', 'A.I. will change everything', 1, 'TRAP', 'dots split the letters: "a.i." has no word ai'],
 ['=ai', 'AI-generated music', 1, 'OK', 'hyphen is a separator'],
 ['=dr', 'Dr. Dre interview', 1, 'OK', 'period is a separator'],
 ['=don', "Don't stop", 0, 'TRAP', 'apostrophe splits the word'],
 ['=s', "the owner's channel", 0, 'TRAP', 'possessive s'],
 ["don't", 'Don’t stop', 1, 'OK', 'curly apostrophe folded'],
 ["don’t", "Don't stop", 1, 'OK', 'same, keyword curly'],
 ['=self', 'Self-driving cars', 1, 'OK', 'hyphen'],
 ['=covid', 'COVID-19 update', 1, 'OK', ''],
 ['=covid', 'COVID19 update', 1, 'TRAP', 'digit glued'],
 ['=1', 'Top 10 games', 0, 'OK', '10 is not 1'],
 ['=1', '1.5x speed', 1, 'TRAP', 'a number as a word also matches inside 1.5'],
 ['=4k', '4K gameplay', 1, 'OK', ''],
 ['=4k', '4Kids TV', 0, 'OK', ''],
 ['phan ung', 'Phản ứng hóa học', 1, 'OK', 'accent-insensitive'],
 ['=phan ung', N('Phản ứng hóa học', 'NFD'), 1, 'OK', 'title in NFD'],
 [N('phản ứng', 'NFD'), 'Phản ứng hóa học', 1, 'BUG', 'keyword in NFD must match the composed title (parseKw composes, so the rule is the same as the NFC spelling)'],
 ['=phan', 'Phấn hoa và phân bón', 1, 'TRAP', 'accents fold: phấn, phân, phần, phản collide (decided in main: kept)'],
 ['=ung', 'Ứng dụng và ưng ý', 1, 'TRAP', 'same collision'],
 ['dong', 'Đông Nam Á, đồng tiền, dòng sông', 1, 'TRAP', 'đ folds to d and tones fold: Đông/đồng/dòng all match'],
 ['đ', 'Dai hoc', 0, 'TRAP', 'owner rule 2026-12-17 (khớp đúng dấu): a keyword that carries đ is compared exactly, so it does not match a plain d (pinned by tools/vi-kw-accent-test.js and tools/eq-matrix-test.js)'],
 ['Đen', 'den vau', 0, 'TRAP', 'same rule: đ in the keyword needs đ in the title; the unaccented keyword den does match đen'],
 ['istanbul', 'İstanbul rehberi', 1, 'OK', 'dotted capital I'],
 ['istanbul', 'ISTANBUL rehberi', 1, 'OK', ''],
 ['ısparta', 'ISPARTA rehberi', 1, 'BUG', 'Turkish dotless ı: toLowerCase("I") is "i", the keyword keeps ı, so the same word in capitals does not match'],
 ['kırmızı', 'KIRMIZI elma', 1, 'BUG', 'same'],
 ['kırmızı', 'kırmızı elma', 1, 'OK', 'exact same text'],
 ['stra\u00dfe', 'STRASSE', 1, 'OK', 'ß folds to ss (decided)'],
 ['=ca', 'CAFE', 0, 'OK', ''],
 ['cafe', 'Café Racer', 1, 'OK', ''],
 ['^how to', 'How to cook rice', 1, 'OK', ''],
 ['^how to', '"How to" cook rice', 1, 'TRAP', 'a leading quote/bracket/emoji defeats ^'],
 ['^how to', '[4K] How to cook rice', 1, 'TRAP', 'leading tag defeats ^'],
 ['^how to', '🔥 How to cook rice', 1, 'TRAP', 'leading emoji defeats ^'],
 ['^minecraft', '  Minecraft survival', 1, 'OK', 'leading spaces trimmed'],
 ['python !snake', 'Python snake handling', 0, 'OK', ''],
 ['python !snake', 'Python tutorial', 1, 'OK', ''],
 ['python !=ball', 'Python ballistics', 1, 'OK', 'whole-word exclusion leaves ballistics'],
 ['python !snake', 'Python Snake', 0, 'OK', 'case'],
 ['python!snake', 'Python!snake', 1, 'OK', '! inside a token is plain text'],
 ['wow!', 'WOW! Amazing', 1, 'OK', 'trailing ! is plain text'],
 ['!spoiler', 'Spoiler alert', 0, 'TRAP', 'a line that starts with ! is dropped: it hides nothing (KeywordLint territory)'],
 ['a  b', 'a b', 1, 'OK', 'double space collapsed'],
 ['a b', 'a\u00A0b', 1, 'OK', 'NBSP'],
 ['ａｉ', 'AI news', 1, 'OK', 'full width'],
 ['=ai', 'ＡＩ news', 1, 'OK', 'full width title'],
 ['rap', 'Trap beats', 0, 'TRAP', 'contains'],
 ['=rap', 'Rap God', 1, 'OK', ''],
 ['=lol', 'LOL!!!', 1, 'OK', ''],
 ['=lol', 'lolllll', 0, 'OK', ''],
 ['=music', 'MUSIC', 1, 'OK', ''],
 ['=mv', '[MV] Song', 1, 'OK', ''],
 ['=tiếng anh', 'Học tiếng Anh', 1, 'BUG', 'whole-word mode on an accented keyword: the exact form has the accents the title has'],
 ['=anh', 'Học tiếng Anh', 1, 'TRAP', 'anh (English) = anh (older brother) = ảnh (photo): accents fold'],
 ['=c', 'Việt Nam 🇻🇳 C', 1, 'OK', 'emoji next to a word'],
 ['=ｃ', 'C++', 1, 'OK', 'full width keyword'],
 ['=r', 'R programming', 1, 'OK', ''],
 ['=r', 'Rock & R&B', 1, 'TRAP', 'R&B has an R as a word'],
 ['=x', 'Xbox 360', 0, 'OK', ''],
 ['=x', 'Samsung Galaxy S24 x iPhone', 1, 'OK', ''],
];
let bad = 0, nbug = 0; const out = [];
for (const [kw, title, want, kind, why] of T) {
  const got = hit(kw, title) ? 1 : 0, ok = got === want;
  if (!ok) { out.push(`${kind === 'BUG' ? 'BUG ' : kind === 'TRAP' ? 'TRAP' : 'FAIL'} ${JSON.stringify(kw)} vs ${JSON.stringify(title)}: user expects ${want ? 'match' : 'no match'}, got ${got ? 'match' : 'no match'} -- ${why}`); bad++; if (kind === 'BUG' || kind === 'OK') nbug++; }
}
console.log(`A. battery: ${T.length} keyword/title cases; ${bad} differ from what a user would expect (${nbug} are plain bugs/controls, the rest follow the documented rule):`);
for (const l of out) console.log('  ' + l);
// B. real titles
const text = o => !o ? '' : typeof o === 'string' ? o : o.simpleText || (Array.isArray(o.runs) ? o.runs.map(r => r.text || '').join('') : '') || o.content || '';
const cards = new Map();
const walk = o => { if (Array.isArray(o)) { o.forEach(walk); return; } if (!o || typeof o !== 'object') return;
  let id = typeof o.videoId === 'string' ? o.videoId : (o.contentType === 'LOCKUP_CONTENT_TYPE_VIDEO' ? o.contentId : null);
  if (id) { let t = text(o.title) || text(o.headline); try { t = t || o.metadata.lockupMetadataViewModel.title.content; } catch {} if (t && t.trim() && t.length < 300) cards.set(id + '|' + t.trim(), { id, t: t.trim() }); }
  for (const k in o) walk(o[k]); };
const dir = path.join(root, 'tests/fixtures/json-corpus');
for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.json.gz'))) { try { walk(JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(dir, f))).toString('utf8'))); } catch {} }
try { walk(JSON.parse(fs.readFileSync(path.join(root, 'tests/fixtures/real-card-parity.json'), 'utf8'))); } catch {}
const ti = process.argv.indexOf('--tsv');
if (ti > 0) for (const line of fs.readFileSync(process.argv[ti + 1], 'utf8').split('\n')) { if (!line || line[0] === '#') continue; const f = line.split('\t'); if (f.length >= 6) cards.set(f[3] + '|' + f[4], { id: f[3], t: f[4] }); }
const corpus = [...cards.values()];
console.log(`\nB. ${corpus.length} real cards. Short keywords: how many cards each syntax hits, and the hits the other syntax would not make.`);
const ex = (l, n = 3) => l.slice(0, n).map(c => JSON.stringify(c.t.slice(0, 60))).join(' ; ');
for (const w of ['c', 'go', 'r', 'ai', 'art', 'war', 'one', 'mix', 'live', 'new', 'pro', 'dev', 'js', 'rap', 'mv', 'vs', '1', '2', '3', '4k', '10']) {
  const cont = corpus.filter(c => hit(w, c.t)), word = corpus.filter(c => hit('=' + w, c.t));
  const subOnly = cont.filter(c => !hit('=' + w, c.t));
  console.log(`  ${w.padEnd(4)} contains ${String(cont.length).padStart(3)}  =word ${String(word.length).padStart(3)}  substring-only ${String(subOnly.length).padStart(3)}${subOnly.length ? '  e.g. ' + ex(subOnly) : ''}`);
}
console.log('\n   word hits glued to punctuation or digits (matched, but the word is part of a token):');
for (const w of ['c', 'go', 'r', 'ai', 'x', 's', 't', 'don', 'it', 'let']) {
  const g = corpus.filter(c => hit('=' + w, c.t) && new RegExp(`(^|[^\\p{L}\\p{N}])${w}['’.&+#\\-/_][\\p{L}\\p{N}]`, 'iu').test(c.t));
  if (g.length) console.log(`  =${w}: ${g.length}  e.g. ${ex(g)}`);
}
console.log('\n   digit-glued tokens a "=word" keyword cannot match (word immediately followed or preceded by digits):');
const glued = new Map(); for (const c of corpus) for (const m of c.t.matchAll(/\b([A-Za-z]{2,})(\d+[A-Za-z]*)\b/g)) { const k = m[1].toLowerCase(); (glued.get(k) || glued.set(k, []).get(k)).push(c); }
for (const [k, l] of [...glued].sort((x, y) => y[1].length - x[1].length).slice(0, 12)) console.log(`  =${k}: matches ${corpus.filter(c => hit('=' + k, c.t)).length} cards, but ${l.length} cards have it glued to digits e.g. ${ex(l, 2)}`);
console.log('\n   leading decoration: titles whose first character is not a letter/digit (a ^prefix keyword never sees the real first word):');
const lead = corpus.filter(c => /^[^\p{L}\p{N}]/u.test(c.t.trim())); console.log(`  ${lead.length} of ${corpus.length}  e.g. ${ex(lead, 5)}`);
if (process.argv.includes('--red') && nbug) process.exit(1);
