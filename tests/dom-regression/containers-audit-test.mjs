// lane/containers-audit: real search-results DOM (tests/dom-regression/fixtures/search.html.gz): the horizontal card list of
// ytm-search-refinement-card-renderer > ytm-simple-card (album/playlist cards, title in h4.simple-card-title) was not a card container.
// Run: node containers-audit-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
/* an older/remote filter list: no generic h3/h4/#title title selectors */
const OLD = JSON.parse(SELJ); OLD.title = OLD.title.filter(s => !['h3', 'h4', '#title'].includes(s));
const OLDJ = JSON.stringify(OLD);
const FX = readFileSync(HERE + 'fixtures/search-refinement-cards.html', 'utf8');
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
function run(cfg, selj) {
  const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-app><ytm-search><lazy-list><ytm-item-section-renderer>' + FX + '</ytm-item-section-renderer></lazy-list></ytm-search></ytm-app></body></html>', { url: 'https://m.youtube.com/results?search_query=lofi', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', selj || SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const cards = w => [...w.document.querySelectorAll('ytm-search-refinement-card-renderer')];
const gone = (w, el) => el.classList.contains('ytf-keyword-hidden') && w.getComputedStyle(el).display === 'none';
{
  const w = run({ keywords: ['lofi'] }); await sleep(600);
  const c = cards(w);
  check('A0 fixture: 2 real cards', c.length === 2);
  check('A1 card "Roses - Lofi Beat" hidden by keyword lofi', gone(w, c[1]), c[1] && c[1].className);
  check('A2 card "Nuevo Comienzo" stays', !c[0].classList.contains('ytf-keyword-hidden'));
}
{
  const w = run({ keywords: ['nuevo'] }); await sleep(600);
  const c = cards(w);
  check('A3 card "Nuevo Comienzo" hidden by keyword nuevo, the other stays', gone(w, c[0]) && !c[1].classList.contains('ytf-keyword-hidden'));
}
{
  const w = run({ keywords: ['asmr'] }); await sleep(600);
  check('A4 no match: both stay', cards(w).every(c => !c.classList.contains('ytf-keyword-hidden')));
}
{
  const w = run({ keywords: ['lofi'] }, OLDJ); await sleep(600);
  check('B1 old filter list (no h3/h4 title selector): search card still hidden by keyword', gone(w, cards(w)[1]));
}
console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
