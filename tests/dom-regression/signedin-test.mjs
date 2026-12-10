// Signed-in Home / Subscriptions lane. Real fixtures are signed-OUT captures
// (LOGGED_IN:false). Signed-in markup is SYNTHETIC here (marked), built from
// known m.youtube.com element names. Run: node signedin-test.mjs
import { readFileSync, existsSync } from 'node:fs';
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

function realHome(url) {
  let html = gunzipSync(readFileSync(HERE + 'fixtures/home.html.gz')).toString('utf8');
  html = html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
  return new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true });
}
// SYNTHETIC signed-in page
function synth(url, body) {
  return new JSDOM('<!doctype html><html><head></head><body><ytm-app>' + body + '</ytm-app></body></html>',
    { url, runScripts: 'outside-only', pretendToBeVisual: true });
}
const pivot = (cls, t) => '<ytm-pivot-bar-item-renderer><div role="tab" class="pivot-bar-item-tab ' + cls + '"><span class="pivot-bar-item-title">' + t + '</span></div></ytm-pivot-bar-item-renderer>';
const PIVOT = '<ytm-pivot-bar-renderer>' + pivot('pivot-w2w', 'Home') + pivot('pivot-shorts', 'Shorts') + pivot('pivot-subs', 'Subscriptions') + pivot('pivot-library', 'You') + '</ytm-pivot-bar-renderer>';
const card = (t, ch) => '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=x"><h3 class="media-item-headline">' + t + '</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">' + ch + '</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>';
const CHIPS = '<ytm-feed-filter-chip-bar-renderer><div class="chip-bar-contents">chips</div></ytm-feed-filter-chip-bar-renderer>';
const HOME = '<ytm-browse class="YtmBrowseHost">' + CHIPS + '<ytm-rich-grid-renderer>' + card('Minecraft survival', 'Alpha') + card('Piano lesson', 'Beta') + '</ytm-rich-grid-renderer></ytm-browse>' + PIVOT;
const SUBS = '<ytm-browse class="YtmBrowseHost"><ytm-section-list-renderer><ytm-item-section-renderer>' + card('Minecraft sub', 'Alpha') + '<ytm-video-with-context-renderer><h3 class="media-item-headline">Old school</h3></ytm-video-with-context-renderer></ytm-item-section-renderer></ytm-section-list-renderer></ytm-browse>' + PIVOT;

function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const $ = (w, s) => w.document.querySelector(s);

// A. real home markup, hideHome really hides (computed display)
{
  const w = run(realHome('https://m.youtube.com/'), { hideHome: true }); await sleep(400);
  check('A1 real home: rich-grid hidden', !shown(w, $(w, 'ytm-rich-grid-renderer')));
  check('A2 real home: top bar still visible', shown(w, $(w, 'ytm-mobile-topbar-renderer')));
}
// B. synthetic signed-in home
{
  const w = run(synth('https://m.youtube.com/', HOME), { hideHome: true }); await sleep(400);
  check('B1 signed-in home: grid hidden', !shown(w, $(w, 'ytm-rich-grid-renderer')));
  check('B2 signed-in home: filter chips hidden too (no orphan chips over empty feed)', !shown(w, $(w, 'ytm-feed-filter-chip-bar-renderer')));
  check('B3 signed-in home: bottom pivot bar still visible', shown(w, $(w, 'ytm-pivot-bar-renderer')));
}
// C. subscriptions toggle: page + pivot tab under several class names
{
  const w = run(synth('https://m.youtube.com/feed/subscriptions', SUBS), { hideSubscriptions: true }); await sleep(400);
  check('C1 subs page hidden', !shown(w, $(w, 'ytm-browse')));
  const tab = [...w.document.querySelectorAll('ytm-pivot-bar-item-renderer')].find(e => /Subscriptions/.test(e.textContent));
  check('C2 Subscriptions pivot tab hidden (class pivot-subs)', !shown(w, tab));
  const home = [...w.document.querySelectorAll('ytm-pivot-bar-item-renderer')].find(e => /Home/.test(e.textContent));
  check('C3 other tabs untouched', shown(w, home));
}
// D. hideHome must not hide the subscriptions feed
{
  const w = run(synth('https://m.youtube.com/feed/subscriptions', SUBS), { hideHome: true }); await sleep(400);
  check('D1 hideHome leaves subscriptions feed visible', shown(w, $(w, 'ytm-browse')) && shown(w, $(w, 'ytm-rich-item-renderer')));
}
// E. SPA navigation home -> subscriptions -> home flips the page type
{
  const w = run(synth('https://m.youtube.com/', HOME), { hideHome: true }); await sleep(300);
  const r = w.document.documentElement;
  w.history.pushState({}, '', '/feed/subscriptions'); await sleep(200);
  check('E1 pushState to subs: page=subscriptions', r.getAttribute('data-ytf-page') === 'subscriptions', r.getAttribute('data-ytf-page'));
  w.history.pushState({}, '', '/?foo=1'); await sleep(200);
  check('E2 back to / with query: page=home', r.getAttribute('data-ytf-page') === 'home', r.getAttribute('data-ytf-page'));
  w.history.pushState({}, '', '/feed/subscriptions/'); await sleep(200);
  check('E3 trailing slash still subscriptions', r.getAttribute('data-ytf-page') === 'subscriptions', r.getAttribute('data-ytf-page'));
}
// F. keyword filter on signed-in feeds
{
  const w = run(synth('https://m.youtube.com/', HOME), { keywords: ['minecraft'] }); await sleep(600);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('F1 home: kw hides Minecraft card', !shown(w, cs[0]) && shown(w, cs[1]), cs.map(c => shown(w, c)).join());
  const w2 = run(synth('https://m.youtube.com/feed/subscriptions', SUBS), { keywords: ['minecraft'] }); await sleep(600);
  check('F2 subs: kw hides Minecraft card, keeps others', !shown(w2, $(w2, 'ytm-rich-item-renderer')) && shown(w2, $(w2, 'ytm-video-with-context-renderer')));
  const w3 = run(synth('https://m.youtube.com/', HOME), { hideChannels: ['Beta'] }); await sleep(600);
  const c3 = [...w3.document.querySelectorAll('ytm-rich-item-renderer')];
  check('F3 home: channel kw hides Beta card', shown(w3, c3[0]) && !shown(w3, c3[1]), c3.map(c => shown(w3, c)).join());
  // lazy-loaded card appended after injection
  const w4 = run(synth('https://m.youtube.com/', HOME), { keywords: ['minecraft'] }); await sleep(300);
  const g = $(w4, 'ytm-rich-grid-renderer'); g.insertAdjacentHTML('beforeend', card('More minecraft', 'Gamma')); await sleep(600);
  const c4 = [...w4.document.querySelectorAll('ytm-rich-item-renderer')];
  check('F4 home: lazily appended card is filtered', !shown(w4, c4[c4.length - 1]));
}
// G. show-only topic mode on home
{
  const w = run(synth('https://m.youtube.com/', HOME), { showKeywords: ['piano'] }); await sleep(600);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('G1 show-only "piano": only Piano card visible', !shown(w, cs[0]) && shown(w, cs[1]), cs.map(c => shown(w, c)).join());
}

// ---- items from the 9a9d789 source review ----
const WATCH = '<ytm-single-column-watch-next-results-renderer><ytm-item-section-renderer section-identifier="related-items"><ytm-video-with-context-renderer><h3 class="media-item-headline">Rel</h3></ytm-video-with-context-renderer></ytm-item-section-renderer><ytm-item-section-renderer section-identifier="comments-entry-point"><ytm-comments-entry-point-header-renderer>Comments 12</ytm-comments-entry-point-header-renderer></ytm-item-section-renderer></ytm-single-column-watch-next-results-renderer>';
// 5: hideRecommended must not hide the comments entry point
{
  const w = run(synth('https://m.youtube.com/watch?v=abc', WATCH), { hideRecommended: true }); await sleep(300);
  check('I5a recommended hidden', !shown(w, $(w, '[section-identifier="related-items"]')));
  check('I5b comments entry point still visible', shown(w, $(w, 'ytm-comments-entry-point-header-renderer')) && shown(w, $(w, '[section-identifier="comments-entry-point"]')));
}
// 6: shelf with one Short link and normal videos is not hidden as a whole
{
  const SH = '<ytm-browse><grid-shelf-view-model id="mixed"><a href="/watch?v=a">a</a><a href="/shorts/zz">s</a><a href="/watch?v=b">b</a></grid-shelf-view-model><grid-shelf-view-model id="onlyshorts"><a href="/shorts/q">q</a></grid-shelf-view-model></ytm-browse>';
  const w = run(synth('https://m.youtube.com/feed/library', SH), { hideShorts: true }); await sleep(300);
  check('I6a mixed shelf stays', shown(w, $(w, '#mixed')));
  check('I6b shorts-only shelf hidden', !shown(w, $(w, '#onlyshorts')));
}
// 4 (DOM): show-only exempt on library/history/playlist pages
for (const path of ['/feed/library', '/feed/history', '/playlist?list=WL']) {
  const w = run(synth('https://m.youtube.com' + path, '<ytm-browse>' + card('Cooking', 'X') + card('Piano', 'Y') + '</ytm-browse>'), { showKeywords: ['piano'] }); await sleep(500);
  const cs = [...w.document.querySelectorAll('ytm-rich-item-renderer')];
  check('I4 show-only exempt on ' + path, cs.length === 2 && cs.every(c => shown(w, c)), cs.map(c => shown(w, c)).join());
}
// 3: stale document.title after SPA navigation must not blank the watch page
{
  const WP = '<ytm-slim-video-metadata-section-renderer><a href="/@Beta">Beta</a></ytm-slim-video-metadata-section-renderer>';
  const dom = synth('https://m.youtube.com/@CatLovers', '<ytm-browse>x</ytm-browse>' + WP);
  dom.window.document.title = 'Cat Lovers - YouTube';
  const w = run(dom, { keywords: ['cat'] }); await sleep(300);
  w.history.pushState({}, '', '/watch?v=abc'); w.document.body.appendChild(w.document.createElement('div')); await sleep(500);   // YouTube mutates the DOM while the title is still the old page's
  check('I3a stale title: app element survives', !!$(w, 'ytm-slim-video-metadata-section-renderer'));
  check('I3b stale title: no blocked overlay', !$(w, '#ytf-unavailable') && w.document.title !== 'Video unavailable');
  w.document.title = 'Piano lesson - YouTube'; w.dispatchEvent(new w.Event('yt-navigate-finish')); await sleep(400);
  check('I3c real allowed title: still not blocked', !$(w, '#ytf-unavailable'));
}
// 3b: a really blocked video overlays but does not delete the app; leaving restores it
{
  const WP = '<ytm-slim-video-metadata-section-renderer><a href="/@Beta">Beta</a></ytm-slim-video-metadata-section-renderer>';
  const dom = synth('https://m.youtube.com/watch?v=abc', WP); dom.window.document.title = 'Minecraft stuff - YouTube';
  const w = run(dom, { keywords: ['minecraft'] }); await sleep(500);
  check('I3d blocked: overlay shown', !!$(w, '#ytf-unavailable'));
  check('I3e blocked: ytm-app not deleted', !!$(w, 'ytm-app'));
  w.document.title = 'YouTube'; w.history.pushState({}, '', '/'); await sleep(400);
  check('I3f leaving blocked page removes overlay', !$(w, '#ytf-unavailable'));
}
// 9: comment keyword filter matches the comment text, not replies/author
{
  const TH = '<ytm-comment-thread-renderer id="t1"><ytm-comment-renderer><span class="author">minecraftfan</span><div id="content-text">nice piano</div></ytm-comment-renderer><ytm-comment-renderer><div id="content-text">reply about minecraft</div></ytm-comment-renderer></ytm-comment-thread-renderer>';
  const w = run(synth('https://m.youtube.com/watch?v=abc', TH), { keywords: ['minecraft'], filterComments: true }); await sleep(500);
  check('I9 top comment kept when only author/reply match', shown(w, $(w, '#t1')));
}

console.log(`\nsigned-in tests: ${pass} pass, ${fail} fail`);
process.exit(fail ? 1 : 0);
