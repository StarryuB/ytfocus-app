// Search results page filter audit (lane/search-page-filter). Base: REAL captures
// tests/dom-regression/fixtures/m-search.html.gz and search.html.gz (lofi beats; fixture-meta.json).
// m-search holds real video cards (ytm-video-with-context-renderer), a channel card
// (ytm-compact-channel-renderer), a Mix card (ytm-compact-radio-renderer), Shorts lockups in a
// grid-shelf, the filter row (ytm-search-filter-group-renderer) and a real
// ytm-continuation-item-renderer. search.html.gz holds real refinement cards
// (ytm-search-refinement-card-renderer, title in h4.simple-card-title).
// Questions (main, 2026-12-08): video/channel/playlist cards judged, filter chip row not judged,
// suggested/refinement cards, search continuation. Run: node search-page-filter-test.mjs
import { readFileSync } from 'node:fs';
import { gunzipSync } from 'node:zlib';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../../app/src/main/assets';
const js = readFileSync(ASSETS + '/injection.js', 'utf8');
const css = readFileSync(ASSETS + '/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const shown = (w, el) => !!el && w.getComputedStyle(el).display !== 'none';

const SEARCH_URL = 'https://m.youtube.com/results?search_query=lofi+beats';
function real(file) {
  let html = gunzipSync(readFileSync(HERE + 'fixtures/' + file)).toString('utf8');
  html = html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
  return new JSDOM(html, { url: SEARCH_URL, runScripts: 'outside-only', pretendToBeVisual: true });
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign(
    { keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const $ = (w, s) => w.document.querySelector(s);
const longWord = t => t.trim().split(/\s+/).map(x => x.toLowerCase()).filter(x => x.length > 3 && /^[\p{L}\p{N}]+$/u.test(x)).sort((a, b) => b.length - a.length)[0]; /* only punctuation-free tokens survive keyword norm */

// R1: video cards judged by title (keyword from a REAL card title)
{
  const dom = real('m-search.html.gz');
  const cards = [...dom.window.document.querySelectorAll('ytm-video-with-context-renderer')];
  const t0 = (cards[0].querySelector('h3, .media-item-headline') || cards[0]).textContent;
  const kw = longWord(t0);
  const w = run(dom, { keywords: [kw] }); await sleep(600);
  check('R1 video card: keyword from card[0] title hides it (kw=' + kw + ')', !shown(w, cards[0]) && cards.some(c => shown(w, c)));
}
// R2: channel card judged by channel name
{
  const dom = real('m-search.html.gz');
  const ch = dom.window.document.querySelector('ytm-compact-channel-renderer');
  const name = ch.querySelector('h2, h3, h4').textContent.trim(); /* hideChannels matches the full channel name */
  const w = run(dom, { hideChannels: [name] }); await sleep(600);
  check('R2a channel card: hideChannels hit hides it (name=' + name + ')', !shown(w, ch));
  const w2 = run(real('m-search.html.gz'), { keywords: ['zzz-no-such-word'] }); await sleep(600);
  check('R2b channel card: no keyword hit keeps it', shown(w2, w2.document.querySelector('ytm-compact-channel-renderer')));
}
// R3: Mix card (ytm-compact-radio-renderer, real) under hideMixes
{
  const dom = real('m-search.html.gz');
  const mix = dom.window.document.querySelector('ytm-compact-radio-renderer');
  const w = run(dom, { hideMixes: true }); await sleep(600);
  check('R3 Mix card hidden under hideMixes', !shown(w, mix));
}
// R4: filter row never keyword-judged
{
  const dom = real('m-search.html.gz');
  const fr = dom.window.document.querySelector('ytm-search-filter-group-renderer');
  const kw = longWord(fr.textContent) || 'filter';
  const w = run(dom, { keywords: [kw] }); await sleep(600);
  check('R4 filter row containing the keyword stays visible (kw=' + kw + ')', shown(w, fr));
}
// R5: refinement/suggested cards judged by title (real search.html.gz)
{
  const dom = real('search.html.gz');
  const rc = [...dom.window.document.querySelectorAll('ytm-search-refinement-card-renderer')];
  const t = (rc[0].querySelector('h4, .simple-card-title') || rc[0]).textContent;
  const kw = longWord(t);
  const w = run(dom, { keywords: [kw] }); await sleep(600);
  check('R5 refinement card: keyword from its title hides it (kw=' + kw + ')', !shown(w, rc[0]));
}
// R6: search continuation: appended result judged, the continuation element itself never hidden
{
  const dom = real('m-search.html.gz');
  const w = run(dom, { keywords: ['minecraft'] }); await sleep(300);
  const host = dom.window.document.querySelector('ytm-continuation-item-renderer').parentElement;
  host.insertAdjacentHTML('beforeend',
    '<ytm-video-with-context-renderer><a href="/watch?v=z"><h3 class="media-item-headline">Minecraft results</h3></a>' +
    '<ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">Alpha</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>');
  await sleep(600);
  const added = [...w.document.querySelectorAll('ytm-video-with-context-renderer')].find(c => c.textContent.includes('Minecraft results'));
  const cont = $(w, 'ytm-continuation-item-renderer');
  check('R6a continuation-appended result is judged', !!added && !shown(w, added));
  check('R6b continuation element itself never hidden', !!cont && !cont.classList.contains('ytf-keyword-hidden'));
}
console.log((fail ? fail + ' FAIL, ' : '') + pass + ' PASS');
process.exit(fail ? 1 : 0);
