// A burst of title rewrites larger than 300 (YouTube re-rendering a long feed): every card must be judged. Real injection.js in jsdom.
// N idle cards, then ONE synchronous block rewrites every title to a blocked word (N characterData records in one observer callback). Baseline before the fix: N=301 left 1 card visible, N=2000 left 1700, and 5 s later still the same (observer marked only the first 300 records, flushDirty dropped entries over 300).
// RED = any card of N not hidden after the burst. Run: node mutation-burst-all-judged-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(process.env.INJ || HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; console.log(ok ? ' PASS' : ' FAIL', n, ok ? '' : (x || '')); };
for (const N of [299, 300, 301, 600, 2000]) {
  let cards = ''; for (let i = 0; i < N; i++) cards += `<ytm-compact-video-renderer id="c${i}"><a href="/watch?v=v${String(i).padStart(9, '0')}0"><h3 class="media-item-headline">fine ${i}</h3></a></ytm-compact-video-renderer>`;
  const dom = new JSDOM(`<!doctype html><body><ytm-app><div id="feed">${cards}</div></ytm-app></body>`, { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  w.eval(js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify({ keywords: ['blocked'], hideChannels: [], showKeywords: [], showChannels: [] })));
  await sleep(300);
  const hidden = () => d.querySelectorAll('.ytf-keyword-hidden').length;
  check(`N=${N}: nothing hidden before the burst`, hidden() === 0, String(hidden()));
  for (const h of d.querySelectorAll('h3')) h.firstChild.data = 'blocked ' + h.firstChild.data;
  /* poll until every card is hidden or 15 s: a fixed sleep(800 + N/4) failed N=2000 only at rig-a load 8-9 (judging slower, 200-800 cards still unhidden); the pass/fail criterion below is unchanged */
  for (let t0 = Date.now(); hidden() < N && Date.now() - t0 < 15000;) await sleep(50);
  check(`N=${N}: all ${N} cards hidden after the burst (${hidden()} hidden)`, hidden() === N, `${N - hidden()} not hidden`);
  w.close();
}
console.log(`\nran ${pass + fail} cases: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
