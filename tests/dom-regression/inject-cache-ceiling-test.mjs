// Memo cache ceiling: injection.js anyOf memoises decisions by text (<= 4096 entries, <= 1 MiB of key characters, texts over 4096 chars are not kept).
// 20000 UNIQUE ~300-char titles (6 MB of key characters, far above both bounds, so entries are evicted again and again) go through jsdom in batches of 500 cards.
// Checked: nothing throws, EVERY card's hidden state equals the independent oracle (contains "prank" every 7th, exact word "=boom" every 11th, decoy "booms" every 13th must stay visible, 5000-char titles with the hit
// at the very end must hide), a second pass over the first 500 titles after the cache was cycled decides the same, and the heap does not keep growing with the number of titles (cards are removed after each batch).
// Run: node inject-cache-ceiling-test.mjs
import { readFileSync } from 'node:fs'; import v8 from 'node:v8'; import vm from 'node:vm'; import { JSDOM } from 'jsdom';
v8.setFlagsFromString('--expose-gc'); const gc = vm.runInNewContext('gc');
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const pad = i => ('lorem ipsum dolor sit amet consectetur adipiscing elit sed do eiusmod tempor ' + i + ' ').repeat(4);
const title = i => {
  let t = 'item ' + i + ' ' + pad(i);
  if (i % 7 === 0) t += ' prank ';
  if (i % 11 === 0) t += ' boom ';
  if (i % 13 === 0 && i % 11 !== 0) t += ' booms ';
  if (i % 997 === 0) t = ('x'.repeat(5000)) + ' ' + i + (i % 7 === 0 ? ' prank' : ' calm');
  return t;
};
const want = i => i % 997 === 0 ? i % 7 === 0 : (i % 7 === 0) || (i % 11 === 0); /* the 5000-char titles carry only the prank hit */
const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-app><div id="box"></div></ytm-app></body></html>', { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
const w = dom.window, d = w.document, box = d.getElementById('box');
let err = null; w.addEventListener('error', e => { err = e.message; });
w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: ['prank', '=boom'], hideChannels: [], showKeywords: [], showChannels: [] })));
await sleep(200);
const N = 20000, B = 500;
let wrong = 0, firstWrong = '', checked = 0;
const batch = async (from, to) => {
  let h = '';
  for (let i = from; i < to; i++) h += `<ytm-compact-video-renderer id="c${i}"><a href="/watch?v=v${i}"><h3 class="media-item-headline">${title(i).replace(/&/g, '&amp;')}</h3></a></ytm-compact-video-renderer>`;
  box.innerHTML = h; await sleep(140);
  for (let i = from; i < to; i++) { const e = d.getElementById('c' + i); const got = e.classList.contains('ytf-keyword-hidden'); checked++; if (got !== want(i)) { wrong++; if (!firstWrong) firstWrong = 'item ' + i + ' hidden=' + got + ' want=' + want(i); } }
  box.innerHTML = '';
};
gc(); const heap0 = process.memoryUsage().heapUsed; const marks = [];
for (let f = 0; f < N; f += B) { await batch(f, f + B); if ((f / B) % 10 === 9) { gc(); marks.push(process.memoryUsage().heapUsed); } }
await batch(0, B); // second pass: same titles, cache was cycled ~12 times meanwhile
gc(); const heap1 = process.memoryUsage().heapUsed;
let pass = 0, fail = 0; const check = (n, c, x) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (x || '')); };
const MB = x => (x / 1048576).toFixed(1) + ' MB';
console.log('heap after gc: start', MB(heap0), 'every 10 batches', marks.map(MB).join(' '), 'end', MB(heap1));
check('no error raised in the page', err === null, err);
check('card judgements checked: ' + checked + ' (20000 unique + 500 repeated)', checked === N + B);
check('every card hidden state equals the oracle (wrong=' + wrong + ')', wrong === 0, firstWrong);
check('heap after gc does not grow with the number of titles (last mark - first mark < 25 MB)', marks[marks.length - 1] - marks[0] < 25 * 1048576, MB(marks[marks.length - 1] - marks[0]));
check('final heap within 60 MB of the start', heap1 - heap0 < 60 * 1048576, MB(heap1 - heap0));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
