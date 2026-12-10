// Subscriptions page filter audit (lane/subs-page-filter). No real signed-in Subscriptions capture
// exists (docs/REAL-CAPTURE-GAP.md): shapes are SYNTHETIC per docs/SYNTHETIC-SIGNEDIN.md
// (ytm-browse > ytm-section-list-renderer > ytm-item-section-renderer with the real card markup,
// ytm-continuation-item-renderer real in m-search.html.gz). The top channel avatar bar has NO tag
// evidence in any capture: case U3 uses the placeholder name ytm-subscription-avatar-row (marked
// invented) because the pinned rule - a channel-name row that is not a video card is never
// keyword-judged - holds for any non-card tag. Mobile subs has no date-group shelves in any
// evidence the repo holds (desktop-only concept): no case invents that shape.
// Questions (main, 2026-12-08): Latest grid judged by title AND channel, avatar row untouched,
// emptied subs shelf collapses, subs continuation judged and never hidden itself.
// Run: node subs-page-filter-test.mjs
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
const shown = (w, el) => !!el && w.getComputedStyle(el).display !== 'none';

function synth(url, body) {
  return new JSDOM('<!doctype html><html><head></head><body><ytm-app>' + body + '</ytm-app></body></html>',
    { url, runScripts: 'outside-only', pretendToBeVisual: true });
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign(
    { keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const $ = (w, s) => w.document.querySelector(s);
const SUBS = 'https://m.youtube.com/feed/subscriptions';

/* real card shapes: rich-item (layer-parity) and video-with-context (signedin-test) */
const card = (t, ch) =>
  '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=x"><h3 class="media-item-headline">' + t +
  '</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">' + ch +
  '</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>';
const vwc = (t, ch) =>
  '<ytm-video-with-context-renderer><a href="/watch?v=y"><h3 class="media-item-headline">' + t +
  '</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">' + ch +
  '</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const feed = inner => '<ytm-browse class="YtmBrowseHost"><ytm-section-list-renderer><ytm-item-section-renderer>' + inner +
  '</ytm-item-section-renderer></ytm-section-list-renderer></ytm-browse>';

// U1: Latest grid judged by title on both card shapes
{
  const w = run(synth(SUBS, feed(card('Minecraft sub', 'Alpha') + vwc('Piano lesson', 'Music Chan'))), { keywords: ['minecraft'] }); await sleep(600);
  check('U1 subs Latest: title-kw rich-item hidden, video-with-context kept',
    !shown(w, $(w, 'ytm-rich-item-renderer')) && shown(w, $(w, 'ytm-video-with-context-renderer')));
}
// U2: channel match on a video-with-context card
{
  const w = run(synth(SUBS, feed(vwc('Piano lesson', 'Music Chan') + vwc('Cooking pasta', 'Chef'))), { hideChannels: ['Music Chan'] }); await sleep(600);
  const cs = [...w.document.querySelectorAll('ytm-video-with-context-renderer')];
  check('U2 subs: channel-kw video-with-context hidden, other kept', !shown(w, cs[0]) && shown(w, cs[1]), cs.map(c => shown(w, c)).join());
}
// U3: channel avatar row (invented tag, see header): channel names in a non-card row are never judged
{
  const row = '<ytm-subscription-avatar-row><a href="/@MusicChan"><span>Music Chan</span></a><a href="/@Chef"><span>Chef</span></a></ytm-subscription-avatar-row>';
  const w = run(synth(SUBS, row + feed(vwc('Piano lesson', 'Music Chan'))), { hideChannels: ['Music Chan'] }); await sleep(600);
  const avatars = [...w.document.querySelectorAll('ytm-subscription-avatar-row a')];
  check('U3 avatar row: not a video card, never channel-judged', avatars.length === 2 && avatars.every(a => shown(w, a)) && shown(w, $(w, 'ytm-subscription-avatar-row')));
  check('U3b ...while the video card of the same channel IS hidden', !shown(w, $(w, 'ytm-video-with-context-renderer')));
}
// U4: emptied subs shelf (rich-section, Shorts-style) collapses with its header, like Home
{
  const shelf = '<ytm-rich-section-renderer><h2>Shorts</h2>' +
    '<ytm-shorts-lockup-view-model><a href="/shorts/s1"><span>a short s1</span></a></ytm-shorts-lockup-view-model>' +
    '<ytm-shorts-lockup-view-model><a href="/shorts/s2"><span>a short s2</span></a></ytm-shorts-lockup-view-model></ytm-rich-section-renderer>';
  const w = run(synth(SUBS, feed(shelf + card('Piano lesson', 'Beta'))), { hideShorts: true }); await sleep(600);
  check('U4 emptied subs shelf collapses with its header', !shown(w, $(w, 'ytm-rich-section-renderer')) && shown(w, $(w, 'ytm-rich-item-renderer')));
}
// U5: subs continuation: appended cards judged; the item-section carrying a continuation is never
// collapsed even when every card is hidden (JSON: a legacy section with a continuation token is kept)
{
  const body = feed(card('Minecraft a', 'Alpha') + card('Minecraft b', 'Beta') + '<ytm-continuation-item-renderer></ytm-continuation-item-renderer>');
  const w = run(synth(SUBS, body), { keywords: ['minecraft'] }); await sleep(300);
  $(w, 'ytm-item-section-renderer').insertAdjacentHTML('beforeend', card('More minecraft', 'Gamma')); /* continuation page appended */
  await sleep(600);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('U5a continuation-appended subs card is judged', cs.length === 3 && cs.every(c => !shown(w, c)), cs.map(c => shown(w, c)).join());
  check('U5b item-section with a continuation is never collapsed', shown(w, $(w, 'ytm-item-section-renderer')));
  check('U5c continuation element itself never hidden', !!$(w, 'ytm-continuation-item-renderer') && !$(w, 'ytm-continuation-item-renderer').classList.contains('ytf-keyword-hidden'));
}
console.log((fail ? fail + ' FAIL, ' : '') + pass + ' PASS');
process.exit(fail ? 1 : 0);
