// lane/watch-live: REAL m.youtube.com watch DOM (rig capture 2026-12-07, Cromite + YTFocus 1.34, kotlin video; the 5 related cards
// are the ones that survived the JSON Show-only filter). Fixture: fixtures/watch-kotlin-live.html (ytf-* classes stripped).
// Run: node watch-fixture-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const FX = readFileSync(HERE + 'fixtures/watch-kotlin-live.html', 'utf8');
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
function load(extraCards) {
  const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-app><ytm-watch>' + FX + '</ytm-watch></ytm-app></body></html>', { url: 'https://m.youtube.com/watch?v=dzUc9vrsldM', runScripts: 'outside-only', pretendToBeVisual: true });
  if (extraCards) {
    const d = dom.window.document;
    const cards = [...d.querySelectorAll('[section-identifier="related-items"] ytm-video-with-context-renderer')];
    const ll = cards[0].parentNode;
    for (const [i, title] of ['French cooking show', 'ASMR rain sounds', 'Piano lesson'].entries()) {
      const c = cards[0].cloneNode(true);
      c.querySelector('.media-item-headline').textContent = title;
      c.querySelectorAll('a[href*="/watch"]').forEach(a => a.setAttribute('href', '/watch?v=fake' + i));
      ll.appendChild(c);
    }
  }
  return dom;
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const hid = el => el.classList.contains('ytf-keyword-hidden');
const related = d => [...d.querySelectorAll('[section-identifier="related-items"] ytm-video-with-context-renderer')];
const titleOf = el => (el.querySelector('.media-item-headline') || {}).textContent || '';
// fixture sanity: it is the real structure
{
  const d = load(false).window.document;
  check('F0 fixture has 5 real related cards in related-items', related(d).length === 5, 'n=' + related(d).length);
  check('F0b fixture has comments entry point teaser', !!d.querySelector('comments-entry-point-teaser-view-model'));
}
// OFF: show-only Programming (kotlin, rust) -> real cards stay, injected non-matching hidden, comments visible
{
  const w = run(load(true), { hideRecommended: false, hideComments: false, showKeywords: ['kotlin', 'rust'], keywords: ['french', 'asmr', 'prank', 'cooking'] }); await sleep(600);
  const d = w.document, r = related(d);
  check('F1 8 related cards in DOM (5 real + 3 injected)', r.length === 8);
  check('F2 the 5 real kotlin/rust cards stay visible', r.slice(0, 5).every(c => !hid(c)), r.map(c => titleOf(c).slice(0, 20) + ':' + hid(c)).join(' | '));
  check('F3 injected non-matching cards (french/asmr/piano) hidden', r.slice(5).every(hid));
  check('F4 comments entry point still shown', w.getComputedStyle(d.querySelector('comments-entry-point-teaser-view-model')).display !== 'none');
  check('F5 related section visible (hideRecommended off)', w.getComputedStyle(d.querySelector('[section-identifier="related-items"]')).display !== 'none');
  check('F6 current video metadata untouched', !hid(d.querySelector('ytm-slim-video-metadata-section-renderer')));
}
// ON: related section hidden, comments entry stays
{
  const w = run(load(true), { hideRecommended: true, hideComments: false, showKeywords: ['kotlin', 'rust'] }); await sleep(600);
  const d = w.document;
  check('F7 hideRecommended ON hides related-items section', w.getComputedStyle(d.querySelector('[section-identifier="related-items"]')).display === 'none');
  check('F8 hideRecommended ON keeps comments entry point', w.getComputedStyle(d.querySelector('comments-entry-point-teaser-view-model')).display !== 'none');
}
console.log('watch-fixture tests:', pass, 'pass,', fail, 'fail');
process.exit(fail ? 1 : 0);
