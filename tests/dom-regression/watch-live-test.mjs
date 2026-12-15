// lane/watch-live: jsdom test of keyword / show-only filtering on a mobile /watch page.
// Structure follows the real m.youtube.com watch DOM captured on the rig (2026-12-07,
// /work/ytf-capture/watchlive/watch-dom.html): ytm-single-column-watch-next-results-renderer >
// ytm-item-section-renderer[section-identifier="related-items"] > lazy-list > ytm-video-with-context-renderer.
// Run: node watch-live-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const card = (id, title, ch) => `<ytm-video-with-context-renderer class="item"><ytm-media-item><a class="media-item-thumbnail-container" href="/watch?v=${id}"></a><div class="media-item-details"><h3 class="media-item-headline">${title}</h3><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">${ch}</span></ytm-badge-and-byline-renderer></div></ytm-media-item></ytm-video-with-context-renderer>`;
const radio = '<ytm-radio-renderer class="item"><ytm-media-item><a href="/watch?v=rd1&list=RDrd1"><h3 class="media-item-headline">Mix - Some song</h3></a></ytm-media-item></ytm-radio-renderer>';
function watch(related) {
  return new JSDOM('<!doctype html><html><head></head><body><ytm-app><ytm-watch><ytm-single-column-watch-next-results-renderer>' +
    '<ytm-slim-video-metadata-section-renderer class="single-column-watch-next-modern-panels"><h2 class="slim-video-information-title">Current video</h2></ytm-slim-video-metadata-section-renderer>' +
    '<ytm-comments-entry-point-header-renderer class="single-column-watch-next-modern-panels"><span>Comments</span></ytm-comments-entry-point-header-renderer>' +
    '<ytm-item-section-renderer class="scwnr-content single-column-watch-next-modern-panels" section-identifier="related-items"><lazy-list>' + related + '</lazy-list></ytm-item-section-renderer>' +
    '</ytm-single-column-watch-next-results-renderer></ytm-watch></ytm-app></body></html>',
    { url: 'https://m.youtube.com/watch?v=cur123', runScripts: 'outside-only', pretendToBeVisual: true });
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const hid = el => !!el && el.classList.contains('ytf-keyword-hidden');
const cards = d => [...d.querySelectorAll('[section-identifier="related-items"] ytm-video-with-context-renderer')];
const REL = card('a1', 'Easy FRENCH Onion Soup', 'Chef A') + card('a2', 'Relaxing ASMR Rain', 'Sleep') + card('a3', 'Piano lesson', 'Beta') + card('a4', 'Epic Prank Compilation', 'Fun') + card('a5', 'Cooking pasta fast', 'Chef B');
{
  const w = run(watch(REL), { keywords: ['french', 'asmr', 'prank', 'cooking'] }); await sleep(500);
  const c = cards(w.document);
  check('W1 related cards with keywords hidden (4 of 5)', c.filter(hid).length === 4, 'hidden=' + c.filter(hid).length);
  check('W2 non-matching related card stays', !hid(c[2]));
  check('W3 current video metadata untouched', !w.document.querySelector('ytm-slim-video-metadata-section-renderer').classList.contains('ytf-keyword-hidden'));
}
{
  // lazy-list renders AFTER injection (spinner first, cards appended later): must still be filtered, no leak
  const w = run(watch(''), { keywords: ['french', 'asmr'] }); await sleep(300);
  const ll = w.document.querySelector('lazy-list');
  ll.insertAdjacentHTML('beforeend', card('b1', 'FRENCH toast', 'X') + card('b2', 'Guitar solo', 'Y')); await sleep(600);
  const c = cards(w.document);
  check('W4 late-loaded related card with keyword hidden', hid(c[0]));
  check('W5 late-loaded non-matching card stays', !hid(c[1]));
  ll.insertAdjacentHTML('beforeend', card('b3', 'asmr again', 'Z')); await sleep(600);
  check('W6 continuation card (appended later) hidden', hid(cards(w.document)[2]));
}
{
  const w = run(watch(REL), { showKeywords: ['piano'] }); await sleep(500);
  const c = cards(w.document);
  check('W7 show-only topic: only matching related stays (design)', c.filter(x => !hid(x)).length === 1 && !hid(c[2]), 'visible=' + c.filter(x => !hid(x)).length);
}
{
  const w = run(watch(REL + radio), { keywords: ['french'], hideMixes: true }); await sleep(500);
  const d = w.document;
  check('W8 mix (ytm-radio-renderer) card hidden by hideMixes via CSS class', (() => { try { return w.getComputedStyle(d.querySelector('ytm-radio-renderer')).display === 'none'; } catch { return false; } })() || hid(d.querySelector('ytm-radio-renderer')) || d.documentElement.classList.contains('ytf-hide-mixes'));
}
{
  const w = run(watch(REL), { hideRecommended: true, hideComments: false }); await sleep(500);
  const d = w.document;
  check('W9 hideRecommended class set', d.documentElement.classList.contains('ytf-hide-recommended'));
  check('W10 hideRecommended does not hide comments entry point', w.getComputedStyle(d.querySelector('ytm-comments-entry-point-header-renderer')).display !== 'none');
}
console.log('watch-live tests:', pass, 'pass,', fail, 'fail');
process.exit(fail ? 1 : 0);
