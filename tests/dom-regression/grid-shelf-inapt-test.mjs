// lane/js-dom-shelf-parity: DOM layer hides the real <grid-shelf-view-model> "Latest from ..." shelf on /results (m-search fixture).
// Run: node grid-shelf-inapt-test.mjs
import { readFileSync } from 'node:fs';
import { gunzipSync } from 'node:zlib';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const html = gunzipSync(readFileSync(HERE + 'fixtures/m-search.html.gz')).toString('utf8');
async function load(url, cfg) {
  const dom = new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(500);
  return dom.window.document;
}
const SEARCH = 'https://m.youtube.com/results?search_query=lofi';
{
  const d = await load(SEARCH, { hideInaptShelves: true });
  const all = [...d.querySelectorAll('grid-shelf-view-model')];
  const hidden = all.filter(e => e.classList.contains('ytf-inapt-hidden'));
  check('G0 fixture has 3 grid-shelf-view-model', all.length === 3, all.length);
  check('G1 on: exactly the "Latest from" shelf hidden', hidden.length === 1 && /Latest from/.test(hidden[0].textContent), hidden.length);
  check('G2 on: 2 headerless shelves stay', all.length - hidden.length === 2);
}
{
  const d = await load(SEARCH, { hideInaptShelves: false });
  check('G3 off: nothing hidden', d.querySelectorAll('grid-shelf-view-model.ytf-inapt-hidden').length === 0);
}
{
  const d = await load('https://m.youtube.com/watch?v=x', { hideInaptShelves: true });
  check('G4 not /results: nothing hidden', d.querySelectorAll('.ytf-inapt-hidden').length === 0);
}
console.log(`${pass} pass, ${fail} fail`);
process.exit(fail ? 1 : 0);
