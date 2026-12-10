// Watch page filter audit (lane/watch-page-filter). Base: the REAL watch capture
// tests/dom-regression/fixtures/watch.html.gz (Big Buck Bunny, Blender; fixture-meta.json).
// The capture has NO autoplay up-next card, NO chapter list and NO "people also watched" row
// (checked 2026-12-08: 'autonav'/'chapter' hits are experiment flags only): W2 and W6 are
// SYNTHETIC on shapes named by injection.js (ytm-compact-autoplay-renderer is in its defensive
// container list, line ~330) or marked invented (W6 placeholder tag).
// Questions (main, 2026-12-08): playing title judged? up-next/related filtered? description and
// comments judged? chapter list? Design note: a Hide-keyword hit on the playing title or channel
// blocks the WHOLE page with YouTube's own "Video unavailable" look (checkWatchPage ->
// showUnavailable; pinned by signedin-test I3d; the block is deliberate - a direct link is
// blocked the same way the feed is emptied). Run: node watch-page-filter-test.mjs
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

const WATCH_URL = 'https://m.youtube.com/watch?v=aqz-KE-bpKQ';
function realWatch() {
  let html = gunzipSync(readFileSync(HERE + 'fixtures/watch.html.gz')).toString('utf8');
  html = html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
  return new JSDOM(html, { url: WATCH_URL, runScripts: 'outside-only', pretendToBeVisual: true });
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign(
    { keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const $ = (w, s) => w.document.querySelector(s);
const firstWord = t => (t.trim().split(/\s+/)[0] || '').replace(/[^\p{L}\p{N}]/gu, '').toLowerCase();
const longWord = t => t.trim().split(/\s+/).map(x => x.replace(/[^\p{L}\p{N}]/gu, '').toLowerCase()).filter(x => x.length > 3).sort((a, b) => b.length - a.length)[0] || firstWord(t);

// W1: playing video title/channel IS keyword-judged: a hit blocks the whole page (current design)
{
  const w = run(realWatch(), { keywords: ['bunny'] }); await sleep(600);
  check('W1a keyword in the playing title blocks the page (Video unavailable overlay)', !!$(w, '#ytf-unavailable'));
  check('W1b ...and ytm-app is kept (overlay, never delete)', !!$(w, 'ytm-app'));
}
{
  const w = run(realWatch(), { keywords: ['zzz-no-such-word'] }); await sleep(600);
  check('W1c no keyword hit: no overlay, playing metadata visible', !$(w, '#ytf-unavailable') && shown(w, $(w, 'ytm-slim-video-metadata-section-renderer')));
}
// W2: up-next autoplay card (SYNTHETIC shape from the defensive container list) is judged
{
  const dom = realWatch();
  const ap = dom.window.document.createElement('ytm-compact-autoplay-renderer');
  ap.innerHTML = '<a href="/watch?v=up1"><h3 class="media-item-headline">Bunny adventures next</h3></a>' +
    '<ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">Blender</span></ytm-badge-and-byline-renderer>';
  dom.window.document.querySelector('ytm-single-column-watch-next-results-renderer').appendChild(ap);
  const w = run(dom, { keywords: ['adventures'] }); await sleep(600);
  check('W2 up-next autoplay card with a keyword title is hidden', !shown(w, ap));
}
// W3: related cards on the real capture: keyword picked from a real related title hides that card only
{
  const dom = realWatch();
  const cards = [...dom.window.document.querySelectorAll('[section-identifier="related-items"] ytm-video-with-context-renderer')];
  const t0 = (cards[0].querySelector('h3, .media-item-headline') || cards[0]).textContent;
  const kw = longWord(t0); /* a distinctive word of card[0]'s real title */
  const w = run(dom, { keywords: [kw] }); await sleep(600);
  const hid = c => !shown(w, c);
  const nHid = cards.filter(hid).length;
  check('W3 related: keyword from card[0] title hides it (kw=' + kw + '), related section stays', hid(cards[0]) && nHid >= 1 && shown(w, $(w, '[section-identifier="related-items"]')),
    'hidden=' + nHid + '/' + cards.length);
}
// W4: description text is never keyword-judged
{
  const dom = realWatch();
  const base = dom.window.getComputedStyle(dom.window.document.querySelector('ytm-crawler-description')).display;
  /* 'uhd' appears ONLY in the description text of the real capture, not in the title or channel */
  const w = run(dom, { keywords: ['uhd'] }); await sleep(600);
  check('W4a description-only keyword does not block the page', !$(w, '#ytf-unavailable'));
  check('W4b ...and does not hide the metadata section (title area) either', shown(w, $(w, 'ytm-slim-video-metadata-section-renderer')));
  check('W4c crawler-description keeps its baseline display (YouTube hides it for non-crawlers, not us)',
    w.getComputedStyle($(w, 'ytm-crawler-description')).display === base, 'base=' + base);
}
// W5: comments entry/teaser text is never keyword-judged
{
  const dom = realWatch();
  const cm = dom.window.document.querySelector('comments-entry-point-teaser-view-model');
  const kw = firstWord(cm && cm.textContent.trim() ? cm.textContent : 'comments') || 'comments';
  const w = run(dom, { keywords: [kw] }); await sleep(600);
  check('W5 comments teaser containing the keyword stays visible (kw=' + kw + ')', !cm || shown(w, cm));
}
// W6: chapter list (NO capture evidence; invented placeholder tag): chapter titles are not judged
{
  const dom = realWatch();
  const ch = dom.window.document.createElement('ytm-chapter-list'); /* invented placeholder, no capture */
  ch.innerHTML = '<span>Bunny intro 0:00</span><span>Bunny outro 9:56</span>';
  dom.window.document.querySelector('ytm-watch').appendChild(ch);
  const w = run(dom, { keywords: ['intro'] }); await sleep(600);
  check('W6 chapter list is never keyword-judged (by design, KEYWORD-SURFACE-AUDIT)', shown(w, ch));
}
console.log((fail ? fail + ' FAIL, ' : '') + pass + ' PASS');
process.exit(fail ? 1 : 0);
