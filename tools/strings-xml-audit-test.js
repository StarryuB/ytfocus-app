'use strict';
/* strings-xml-audit: values/strings.xml vs values-vi/strings.xml. Pins what was found clean on z20, with
   mutation self-tests of each rule. Source text only. */
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const rd = p => fs.readFileSync(path.join(R, p), 'utf8');
const walk = d => fs.readdirSync(d, { withFileTypes: true }).flatMap(e => e.isDirectory() ? walk(path.join(d, e.name)) : [path.join(d, e.name)]);
let pass = 0, fail = 0;
const ok = (n, c) => { if (c) { pass++; console.log('PASS ' + n); } else { fail++; console.log('FAIL ' + n); } };
function parse(t) {
  const out = [];
  for (const m of t.matchAll(/<string\s+([^>]*?)name="([^"]+)"([^>]*)>([\s\S]*?)<\/string>/g)) out.push({ k: m[2], v: m[4], attrs: m[1] + m[3] });
  for (const m of t.matchAll(/<plurals\s+name="([^"]+)"[^>]*>([\s\S]*?)<\/plurals>/g)) for (const i of m[2].matchAll(/<item\s+quantity="(\w+)">([\s\S]*?)<\/item>/g)) out.push({ k: m[1] + '#' + i[1], v: i[2], attrs: '' });
  for (const m of t.matchAll(/<string-array\s+name="([^"]+)"[^>]*>([\s\S]*?)<\/string-array>/g)) { let n = 0; for (const i of m[2].matchAll(/<item>([\s\S]*?)<\/item>/g)) out.push({ k: m[1] + '[' + (n++) + ']', v: i[1], attrs: '' }); }
  return out;
}
const spec = v => (v.match(/%(\d+\$)?[-#+ 0,(]*\d*(\.\d+)?[sdfxXc]/g) || []).sort().join(',');
const oddChars = v => /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u00a0\u200b-\u200f\u2028\u2029\ufeff\ufffd]/.test(v) || /  +/.test(v) || /^\s|\s$/.test(v) || /(^|[^\\])'/.test(v) || /&(?!amp;|lt;|gt;|quot;|apos;|#)/.test(v);
const dups = a => { const s = new Set(), d = []; for (const x of a) { if (s.has(x.k)) d.push(x.k); s.add(x.k); } return d; };
const en = parse(rd('app/src/main/res/values/strings.xml')), vi = parse(rd('app/src/main/res/values-vi/strings.xml'));
const E = new Map(en.map(x => [x.k, x])), V = new Map(vi.map(x => [x.k, x]));
/* The language set is Languages.all in Kotlin, not a count written here: a values-<tag>/strings.xml folder and an
   entry in Languages.all must appear together, so a third language cannot be half added (a folder nobody lists, or a
   list entry with no strings). Each language must also carry every English key. */
const langSrc = rd('app/src/main/java/com/ytfocus/app/Languages.kt').replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/[^\n]*/g, '');
const registered = [...langSrc.matchAll(/Lang\("([a-z]{2,3})"/g)].map(m => m[1]);
const folders = walk(path.join(R, 'app/src/main/res')).filter(f => /\/values[^/]*\/strings\.xml$/.test(f))
  .map(f => f.split('/res/')[1].split('/')[0]).map(d => d === 'values' ? 'en' : d.replace(/^values-/, '')).sort();
const sameSet = (a, b) => a.length > 0 && a.slice().sort().join() === b.slice().sort().join();
ok('every strings folder is a registered language and every registered language has one (' + folders.join(',') + ')', sameSet(registered, folders));
ok('MUTATION: a strings folder with no Languages entry is caught', !sameSet(['en', 'vi'], ['en', 'vi', 'de']));
ok('MUTATION: a Languages entry with no strings folder is caught', !sameSet(['en', 'vi', 'de'], ['en', 'vi']));
for (const tag of registered.filter(t => t !== 'en')) {
  const lang = parse(rd('app/src/main/res/values-' + tag + '/strings.xml')), L = new Map(lang.map(x => [x.k, x]));
  const missing = [...E.keys()].filter(k => !L.has(k) && !/#one$/.test(k));
  ok('values-' + tag + ': every English key present (plural "one" forms excepted)', missing.length === 0);
}
ok('no duplicate keys in either file', dups(en).length === 0 && dups(vi).length === 0);
const enOnly = [...E.keys()].filter(k => !V.has(k)).sort();
ok('EN-only keys are exactly the four plural "one" forms (Vietnamese has only "other")', enOnly.join() === 'attn_cert_expiring#one,home_cert_expiring#one,status_ech#one,status_n_more#one');
ok('each of those plurals has a VI "other"', enOnly.every(k => V.has(k.replace('#one', '#other'))));
ok('no VI-only keys', [...V.keys()].every(k => E.has(k)));
ok('no string marked translatable=false', en.every(x => !/translatable="false"/.test(x.attrs)));
ok('placeholders match between EN and VI for every shared key (same set of %d/%s/%1$d forms)', [...V.keys()].every(k => spec(E.get(k).v) === spec(V.get(k).v)));
ok('no string mixes positional and plain placeholders', [...en, ...vi].every(x => { const s = x.v.match(/%(\d+\$)?[sd]/g) || []; return !(s.some(p => /\$/.test(p)) && s.some(p => !/\$/.test(p))); }));
ok('no string with two plain placeholders (order could change in a translation)', [...en, ...vi].every(x => (x.v.match(/%[sd]/g) || []).length <= 1));
ok('no control, no-break space, zero-width, replacement char, double or edge space, unescaped apostrophe or bare & in either file', [...en, ...vi].every(x => !oddChars(x.v)));
const nonAsciiEn = en.filter(x => /[^\x00-\x7f]/.test(x.v)).map(x => x.k).sort();
ok('EN is ASCII except the two language names that are not (language_vi, language_es) and topic_syntax_hint (a Vietnamese word shown on purpose)', nonAsciiEn.join() === 'language_es,language_vi,topic_syntax_hint');
ok('curly quotes: none in EN, twelve VI strings use them on z22 (house style of the VI file and README.vi.md; 2026-12-19: kw_warn_no_effect is written with the same curly quotes, and the count measured on this tree is 12, not the 11 the lane reported)', en.every(x => !/[“”‘’]/.test(x.v)) && vi.filter(x => /[“”]/.test(x.v)).length === 12);
const same = [...V.keys()].filter(k => V.get(k).v === E.get(k).v && /[a-z]{4}/i.test(E.get(k).v)).sort();
ok('VI equals EN only for app_name and the two language names (no untranslated string)', same.join() === 'app_name,language_en,language_es');
const src = walk(path.join(R, 'app/src')).filter(f => /\.(kt|java|xml)$/.test(f) && !/\/res\/values/.test(f)).map(f => fs.readFileSync(f, 'utf8')).join('\n');
const base = [...new Set([...E.keys()].map(k => k.split(/[#\[]/)[0]))];
const unused = base.filter(b => !new RegExp('R\\.(string|plurals|array)\\.' + b + '\\b|@(string|plurals|array)/' + b + '\\b').test(src));
ok('every string name is referenced from code or XML (' + base.length + ' names, unused: ' + unused.join(',') + ')', unused.length === 0);
/* mutation self-tests */
ok('MUTATION: a placeholder mismatch is caught', spec('Trang %1$d') !== spec('Trang %d') && spec('%1$d ngày') !== spec('ngày'));
ok('MUTATION: a no-break space is caught', oddChars('a\u00a0b'));
ok('MUTATION: an unescaped apostrophe is caught but an escaped one is not', oddChars("You won't") && !oddChars("You won\\'t"));
ok('MUTATION: a duplicate key is caught', dups([{ k: 'a' }, { k: 'a' }]).length === 1);
ok('MUTATION: a trailing space is caught', oddChars('abc '));
console.log(fail === 0 ? 'ALL PASS (' + pass + ')' : 'FAILURES: ' + fail + ' of ' + (pass + fail));
process.exit(fail === 0 ? 0 : 1);
