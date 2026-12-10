// lane/firstitem-union: which cards does firstItemIsShort hide? first item = first of (shortsLink | /watch link) in document order.
// Run: node first-item-short-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n); };
const W = (id, t) => `<a href="/watch?v=${id}"><h3 class="media-item-headline">${t}</h3></a>`;
const OV = '<ytm-thumbnail-overlay-time-status-renderer data-style="SHORTS">60</ytm-thumbnail-overlay-time-status-renderer>';
const cases = [
  ['C1 first item = div wrapping a /shorts/ link, then a watch link', `<div class="item"><a href="/shorts/s1"><span>s</span></a></div>${W('w1', 'later')}`, true],
  ['C2 first item = ytm-* wrapper around /shorts/ link', `<ytm-media-item><div><a href="/shorts/s2">s</a></div></ytm-media-item>${W('w2', 'later')}`, true],
  ['C3 SHORTS overlay inside the first watch link', `<a href="/watch?v=w3"><h3 class="media-item-headline">t</h3>${OV}</a>`, true],
  ['C4 SHORTS overlay in a wrapper div BEFORE the watch link', `<div>${OV}</div>${W('w4', 'x')}`, true],
  ['C5 watch link first, /shorts/ link only in a later item (multi-item card stays)', `${W('w5', 'main')}<div><a href="/shorts/s5">s</a></div>`, false],
  ['C6 watch link first, SHORTS overlay only in a later item: stays', `${W('w6', 'main')}<div>${OV}</div>`, false],
  ['C7 plain video card stays', W('w7', 'plain'), false],
];
for (const [name, body, want] of cases) {
  const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-browse><ytm-rich-grid-renderer><ytm-video-with-context-renderer id="t">${body}</ytm-video-with-context-renderer></ytm-rich-grid-renderer></ytm-browse></ytm-app></body></html>`, { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: true })));
  await sleep(400);
  check(name + ' -> ' + (want ? 'hidden' : 'stays'), dom.window.document.getElementById('t').classList.contains('ytf-keyword-hidden') === want);
}
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`);
process.exit(fail ? 1 : 0);
