// Synthetic Home/Subscriptions through the DOM layer (real injection.js + real filters.json selectors, jsdom). SYNTHETIC input, see synthetic-home.mjs.
// Also: committed *-synthetic.json files equal the builder output (drift guard) so the Kotlin JSON-layer test reads the same pages.
// Run: node synthetic-home-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
import { CASES, homeJson, subsJson, homeHtml, subsHtml } from '../fixtures/synthetic-home/synthetic-home.mjs';
const HERE = new URL('./', import.meta.url).pathname;
const FIX = HERE + '../fixtures/synthetic-home/';
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
check('home-synthetic.json equals builder', readFileSync(FIX + 'home-synthetic.json', 'utf8') === JSON.stringify(homeJson()));
check('subscriptions-synthetic.json equals builder', readFileSync(FIX + 'subscriptions-synthetic.json', 'utf8') === JSON.stringify(subsJson()));
check('expected cases file equals CASES', readFileSync(FIX + 'synthetic-cases.json', 'utf8') === JSON.stringify(CASES));
async function visibleIds(html, url, cfg) {
  const dom = new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(450);
  const gone = el => { for (let e = el; e && e !== d.documentElement; e = e.parentElement) if (e.classList.contains('ytf-keyword-hidden') || w.getComputedStyle(e).display === 'none') return true; return false; };
  const ids = [...d.querySelectorAll('a[href*="/watch?v="], a[href^="/shorts/"], a[href*="/playlist?list="]')].filter(a => !gone(a)).map(a => a.getAttribute('href')).map(h => h.includes('/playlist?list=') ? h.replace(/^.*list=/, '') : h.replace(/^.*[?=]v=|^\/shorts\//, ''));
  return { ids, d, w };
}
for (const [label, html, url] of [['home', homeHtml(), 'https://m.youtube.com/'], ['subscriptions', subsHtml(), 'https://m.youtube.com/feed/subscriptions']]) {
  for (const c of CASES) {
    const { ids } = await visibleIds(html, url, c.cfg);
    check(`${label}: ${c.name}`, JSON.stringify(ids) === JSON.stringify(c.kept), JSON.stringify(ids) + ' want ' + JSON.stringify(c.kept));
  }
}
{
  const { d, w } = await visibleIds(homeHtml(), 'https://m.youtube.com/', { hideHome: true });
  const chip = d.querySelector('ytm-feed-filter-chip-bar-renderer');
  check('home filter row: hidden by CSS when Home is hidden (JSON layer has no chip rule)', w.getComputedStyle(chip).display === 'none' || chip.closest('.ytf-keyword-hidden') !== null, d.documentElement.className);
}
{
  const { d, w } = await visibleIds(homeHtml(), 'https://m.youtube.com/', {});
  check('home filter row: shown when Home is not hidden', w.getComputedStyle(d.querySelector('ytm-feed-filter-chip-bar-renderer')).display !== 'none');
}
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`);
process.exit(fail || !pass ? 1 : 0);
