// Unicode titles vs keywords through injection.js (real) in jsdom. Expected values = what a Vietnamese user would expect AND what norm() claims
// ("lowercase + strip diacritics incl. đ; NFKD folds full-width; format chars (Cf) removed; marks kept in scripts where they are part of the letter").
// Each row: [keyword, title, expectHidden, note]. Run: node inject-unicode-title-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const NFD = s => s.normalize('NFD'), NFC = s => s.normalize('NFC');
const vi = 'Việt Nam';
const E = 'e', DOT = '\u0323', CIRC = '\u0302';
const R = [
  // Vietnamese, composed vs decomposed
  ['việt', NFC(vi), 1, 'NFC title'], ['việt', NFD(vi), 1, 'NFD title'], [NFD('việt'), NFC(vi), 1, 'NFD keyword, NFC title'], [NFD('việt'), NFD(vi), 1, 'NFD both'],
  ['việt', 'V' + 'i' + E + CIRC + DOT + 't Nam', 1, 'marks in the other order (e + circumflex + dot below)'], ['việt', 'V' + 'i' + E + DOT + CIRC + 't Nam', 1, 'marks e + dot below + circumflex'],
  ['viet', NFD(vi), 1, 'ASCII keyword, NFD title'], ['việt', 'viet nam', 1, 'accented keyword, plain title'], ['VIỆT', 'việt nam', 1, 'case'],
  ['=việt', NFC(vi), 1, 'exact word NFC'], ['=việt', NFD(vi), 1, 'exact word NFD'], ['=việt', 'Vietnam', 0, 'exact word must not match inside Vietnam'], ['=việt', NFD('Việtnam'), 0, 'exact word NFD, no boundary'],
  ['^việt', NFD(vi), 1, 'starts-with NFD'], ['^nam', NFD(vi), 0, 'starts-with not at start'],
  ['đà nẵng', NFD('Đà Nẵng 2026'), 1, 'đ and NFD marks'], ['da nang', NFC('ĐÀ NẴNG'), 1, 'ASCII keyword vs capital Đ'], ['đ', 'dong', 1, 'đ folds to d (contains)'],
  ['hà nội', NFD('HÀ NỘI hôm nay'), 1, 'NFD'], ['phở', NFD('Cách nấu phở bò'), 1, 'NFD'],
  ['viet nam', 'Việt  Nam', 1, 'double space collapses'], ['việt nam', 'Việt\u00A0Nam', 1, 'no-break space'],
  // design consequence, listed not failed: diacritic-insensitive
  ['=ma', 'mả mồ mả', 1, 'DESIGN: tones fold, =ma matches mả'], ['=ma', 'mà', 1, 'DESIGN: tones fold'],
  // full width, compatibility forms
  ['viet', 'ＶＩＥＴ ＮＡＭ', 1, 'full-width title'], ['ＶＩＥＴ', 'viet nam', 1, 'full-width keyword'], ['=viet', 'ＶＩＥＴ ＮＡＭ', 1, 'full-width exact word'], ['ﬁlm', 'film night', 1, 'ligature keyword'], ['film', 'ﬁlm night', 1, 'ligature title'],
  ['𝐯𝐢𝐞𝐭', 'viet nam', 1, 'math bold keyword'], ['viet', '𝐕𝐢𝐞𝐭 𝐍𝐚𝐦', 1, 'math bold title'], ['①', '1 thing', 1, 'circled digit'],
  // zero width / format characters
  ['viet', 'vi\u200Bet nam', 1, 'ZWSP inside the word'], ['viet', 'vi\u200Det nam', 1, 'ZWJ inside'], ['viet', 'vi\u200Cet nam', 1, 'ZWNJ inside'], ['viet', 'vi\uFEFFet nam', 1, 'BOM inside'], ['viet', 'v\u2060i\u2060e\u2060t', 1, 'word joiner'],
  ['v\u200Biet', 'viet nam', 1, 'ZWSP in the keyword'], ['=viet', 'vi\u200Bet nam', 1, 'exact word with ZWSP inside'],
  ['=viet', 'viet\u200Bnam', 0, 'ZWSP BETWEEN two words: code removes it, "vietnam" is one word. A user sees two words (known, see report)'],
  ['viet nam', 'viet\u200B nam', 1, 'ZWSP before a space'],
  // RTL
  ['مرحبا', 'مرحبا بالعالم', 1, 'Arabic'], ['مرحبا', 'مر\u200Fحبا بالعالم', 1, 'RLM inside'], ['مرحبا', '\u202Bمرحبا\u202C بالعالم', 1, 'RTL embedding marks around'], ['=مرحبا', 'قال مرحبا للجميع', 1, 'Arabic exact word'],
  ['שלום', 'שלום עולם', 1, 'Hebrew'], ['שלום', '\u200Fשלום\u200F עולם', 1, 'Hebrew with RLM'],
  ['مرحبا', 'مَرْحَبًا بالعالم', 0, 'KNOWN LIMIT: Arabic harakat are kept (not folded), so a plain keyword does not match a vocalised title'],
  ['שלום', 'שָׁלוֹם עולם', 0, 'KNOWN LIMIT: Hebrew niqqud kept'],
  // emoji, split sequences, variation selectors
  ['🎮', '🎮 highlights', 1, 'emoji'], ['🎮', '🎮\uFE0F highlights', 1, 'emoji + variation selector'], ['game', '🎮game🎮', 1, 'emoji around'], ['=game', '🎮game🎮', 1, 'emoji around, exact word (emoji is not a letter)'],
  ['👨‍👩‍👧', 'Family 👨‍👩‍👧 vlog', 1, 'ZWJ sequence both sides'], ['👨‍👩‍👧', 'Family 👨👩👧 vlog', 1, 'keyword with ZWJ, title without'], ['👨👩👧', 'Family 👨‍👩‍👧 vlog', 1, 'keyword without ZWJ, title with'],
  ['👍', '👍🏽 nice', 1, 'skin tone modifier after base'], ['🇻🇳', 'Cờ 🇻🇳 Việt', 1, 'flag'],
  ['🇻', 'Cờ 🇻🇳 Việt', 1, 'half a flag (contains) matches the regional indicator'],
  // non matches that must stay visible
  ['việt', 'Viec lam', 0, 'different word'], ['việt', 'Nam Viet'.replace('Viet', 'Vit'), 0, 'different word 2'], ['=viet', 'Vietnamese food', 0, 'exact word vs longer word'],
];
let pass = 0, fail = 0;
for (const [kw, title, want, note] of R) {
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-compact-video-renderer id="c"><a href="/watch?v=x"><h3 class="media-item-headline"></h3></a></ytm-compact-video-renderer></ytm-app></body></html>`, { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.document.querySelector('h3').textContent = title;
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: [kw], hideChannels: [], showKeywords: [], showChannels: [] })));
  await sleep(120);
  const got = dom.window.document.getElementById('c').classList.contains('ytf-keyword-hidden') ? 1 : 0;
  const ok = got === want; ok ? pass++ : fail++;
  const esc = s => JSON.stringify(s).replace(/[\u0080-\uFFFF]/g, c => '\\u' + c.charCodeAt(0).toString(16).padStart(4, '0')).slice(0, 60);
  console.log(ok ? ' PASS' : ' FAIL', note, '| kw', esc(kw), '| title', esc(title), '| hidden', got, 'want', want);
}
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
