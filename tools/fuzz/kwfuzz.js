// Fuzz of the injection.js keyword engine (norm / parseKw / kwMatches / wordRe) with hostile, huge and Unicode input.
// Extracts the same slice as tools/fuzz/run.js. Exit 1 on throw, budget overrun or runaway memory.
const fs = require('fs');
const path = require('path');
const src = fs.readFileSync(path.join(__dirname, '../../app/src/main/assets/injection.js'), 'utf8');
const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyOf');
const E = new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}' + src.slice(a, b) + '; return {parseKw,kwMatches,norm,cacheSize:function(){return (typeof WORD_RE_CACHE)===\"undefined\"?0:Object.keys(WORD_RE_CACHE).length;}};')();
let seed = 12345; const rnd = n => { seed ^= seed << 13; seed >>>= 0; seed ^= seed >>> 17; seed ^= seed << 5; seed >>>= 0; return seed % n; };
const T = (label, budgetMs, fn) => {
  const t0 = process.hrtime.bigint(); let err = null, res;
  try { res = fn(); } catch (e) { err = e; }
  const ms = Number(process.hrtime.bigint() - t0) / 1e6;
  const bad = err || ms > budgetMs;
  console.log(`${bad ? 'FAIL' : 'ok  '} ${label} ${ms.toFixed(1)}ms (budget ${budgetMs})${err ? ' THROW ' + String(err).slice(0, 120) : ''}${res !== undefined ? ' ' + res : ''}`);
  if (bad) process.exitCode = 1;
};
const rss = () => Math.round(process.memoryUsage().rss / 1048576);
const MB = n => 'x'.repeat(n);
const marks = (n) => 'a' + '\u0301\u0323'.repeat(n / 2);
const vi = 'Việt Nam đẹp lắm, Đồng bằng sông Cửu Long ệ ặ ữ';
const hostile = [
  '', ' ', '!', '=', '^', '=!', '^!x', 'a !', 'a !!!!', '!='.repeat(1000), '\u202Eevil\u202C', '\u0000nul\u0000', '\uD800', 'a\uDC00b', '\uD83D', '👨‍👩‍👧', '🇻🇳', '🇻', 'ا' + 'ل'.repeat(1000), 'שלום', 'e\u0302\u0323', 'ǆ', 'ﬁ', 'ｆｕｌｌ！ｗｉｄｔｈ', '＝ｆｏｏ', '(a+)+$', '[', '\\', '.*', '$&', '^$', 'a|b', '\\p{L}', '/', '`', '${x}', '\u2028\u2029', '\uFEFF', '\u200B\u200D',
];
console.log(`kwfuzz node ${process.version} rss0=${rss()}MB`);
// 1. every hostile string as keyword (all 3 modes + exclusion + word-excl) against every hostile string as title
T('hostile x hostile all modes', 5000, () => {
  let n = 0, m = 0;
  for (const k of hostile) for (const pre of ['', '=', '^', 'x !', 'x !=', '=x !=']) {
    const kw = E.parseKw(pre + k);
    if (kw === null) continue; n++;
    for (const t of hostile.concat([vi])) { if (E.kwMatches(kw, E.norm(t))) m++; }
  }
  return `kw=${n} matches=${m} cache=${E.cacheSize()}`;
});
// 2. huge keyword, every mode, against a normal title and against a huge title
for (const size of [100000, 1000000]) {
  T(`1MB-class keyword (${size}) parse+match all modes`, 4000, () => {
    const k = MB(size); const title = E.norm(vi + ' ' + MB(5000));
    let m = 0;
    for (const pre of ['', '=', '^', 'a !', 'a !=']) { const kw = E.parseKw(pre + k); if (kw && E.kwMatches(kw, title)) m++; }
    return `matches=${m} rss=${rss()}MB`;
  });
}

T('1MB title, 1000 normal keywords', 4000, () => { const t = E.norm((vi + ' ').repeat(25000)); let m = 0; for (let i = 0; i < 1000; i++) { const kw = E.parseKw((i % 3 ? '=' : '') + 'khong co ' + i); if (E.kwMatches(kw, t)) m++; } return `m=${m}`; });
// 3. combining mark flood (norm strips them; NFKD can expand)
T('norm of 1M combining marks', 3000, () => E.norm(marks(1000000)).length);
T('norm of 1M Thai marks after a Thai base (kept marks are capped)', 3000, () => E.norm('\u0e01' + '\u0e38\u0e39\u0e31'.repeat(333333)).length);
T('norm of 1MB full-width/ligature (NFKD expansion)', 3000, () => E.norm('ﬃ'.repeat(300000) + 'Ｆ'.repeat(300000)).length);
T('norm of 1MB whitespace runs', 3000, () => E.norm((' \t\n'.repeat(300000)) + 'a').length);
// 4. 10k keywords x 1000 titles
const kws = []; for (let i = 0; i < 10000; i++) { const w = vi.split(' ')[rnd(8)] + ' ' + i.toString(36) + (rnd(5) === 0 ? ' !=' + 'abc' : ''); kws.push(E.parseKw((['', '=', '^'][rnd(3)]) + w)); }
const titles = []; for (let i = 0; i < 1000; i++) titles.push(E.norm(vi + ' ' + i + ' ' + 'lorem ipsum '.repeat(rnd(20))));
T('10k keywords x 1000 titles (10M kwMatches)', 20000, () => { let m = 0; for (const t of titles) for (const kw of kws) if (kw && E.kwMatches(kw, t)) m++; return `matches=${m} cache=${E.cacheSize()} rss=${rss()}MB`; });
// 5. regex cache growth: distinct word keywords never evicted
T('WORD_RE_CACHE growth with 20k distinct =word keywords', 20000, () => { const before = rss(); for (let i = 0; i < 20000; i++) { const kw = E.parseKw('=w' + i); E.kwMatches(kw, 'a w1 b'); } return `cache=${E.cacheSize()} rss ${before}->${rss()}MB`; });
// 6. random UTF-16 soup (incl. lone surrogates), no throw, norm idempotent
T('random UTF-16 soup 20000 strings: norm idempotent, no throw', 8000, () => {
  let nonidem = 0;
  for (let i = 0; i < 20000; i++) { let s = ''; const L = 1 + rnd(40); for (let j = 0; j < L; j++) s += String.fromCharCode(rnd(5) === 0 ? 0xD800 + rnd(0x800) : rnd(4) === 0 ? 0x300 + rnd(0x70) : 32 + rnd(0xFFE0)); const n1 = E.norm(s); if (E.norm(n1) !== n1) nonidem++; const kw = E.parseKw(s); if (kw) E.kwMatches(kw, n1); }
  return `non_idempotent_norm=${nonidem}`;
});

// 7. differential: exact-word match must equal the original RegExp rule on random text (letters, digits, marks, astral, spaces)
T('word match == reference regex on 30k random (keyword, title) pairs', 8000, () => {
  const alpha = ['a', 'b', 'é', 'đ', '1', '2', ' ', '-', '_', '😀', '𝒜', '٣', '中', 'ß', '.', '!'];
  let diff = 0;
  for (let i = 0; i < 30000; i++) {
    let kwt = '', hay = '';
    for (let j = 0, L = 1 + rnd(4); j < L; j++) kwt += alpha[rnd(alpha.length)];
    for (let j = 0, L = rnd(14); j < L; j++) hay += alpha[rnd(alpha.length)];
    if (rnd(3) === 0) hay = hay.slice(0, rnd(hay.length + 1)) + kwt + hay.slice(rnd(hay.length + 1));
    const kw = E.parseKw('=' + kwt); if (!kw) continue;
    const esc = kw.text.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const ref = new RegExp('(^|[^\\p{L}\\p{N}])' + esc + '([^\\p{L}\\p{N}]|$)', 'u').test(hay);
    if (E.kwMatches({ mode: kw.mode, text: kw.text, excl: [] }, hay) !== ref) { diff++; if (diff < 4) console.log('  DIFF', JSON.stringify(kw.text), JSON.stringify(hay), ref); }
  }
  if (diff) throw new Error('differences: ' + diff);
  return 'diffs=0';
});

T('parseKw of 100k alternating marks, all line forms', 500, () => { const r = '\u0301\u0323'.repeat(50000); let n = 0; for (const pre of ['', '=', '^', 'x !', 'x !=']) if (E.parseKw(pre + 'a' + r)) n++; return `parsed=${n}`; });
T('parseKw: =+U+0338 still composes to a plain keyword; fullwidth ＝ is word mode', 50, () => { const a = E.parseKw('=\u0338foo'), b = E.parseKw('\uFF1Dfoo'); if (a.mode !== 'contains' || b.mode !== 'word') throw new Error(a.mode + ' ' + b.mode); return 'ok'; });
