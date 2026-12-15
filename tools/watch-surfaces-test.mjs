// Watch-page surfaces on REAL captures (lane/watch-surfaces, 2026-12-14).
// Surfaces: related sidebar, up-next autoplay (end-screen overlay + card container), comment filter.
// Fixtures: tests/dom-regression/fixtures/watch.html.gz (m.youtube.com, 12 related cards) and
// tools/fixtures/watch-player-desktop.html.gz (www.youtube.com, 20 related cards, 20 loaded comment threads).
// The end-screen and up-next class names below come from the live page (www.youtube.com/watch?v=aqz-KE-bpKQ,
// autoplay on, video seeked to the end, 2026-12-14): with hideEndscreen on, .ytp-endscreen-content and
// .ytp-videowall-still were hidden but .ytp-autonav-endscreen-countdown-container (display:flex) and
// .ytp-autonav-endscreen-upnext-container (display:block) were not - neither matched any selector of the rule.
// Run: node tools/watch-surfaces-test.mjs
import { readFileSync } from 'node:fs';
import { gunzipSync } from 'node:zlib';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const ASSETS = HERE + '../app/src/main/assets/';
const js = readFileSync(ASSETS + 'injection.js', 'utf8');
const css = readFileSync(ASSETS + 'injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const norm = s => String(s || '').normalize('NFKD').replace(/[\u0300-\u036f]/g, '').replace(/[đĐ]/g, 'd').toLowerCase().replace(/\s+/g, ' ').trim();

function load(f, url) {
  let html = gunzipSync(readFileSync(HERE + '../' + f)).toString('utf8');
  html = html.replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
  return new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true });
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign(
    { keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const hidden = (w, el) => { for (let e = el; e; e = e.parentElement) { if (w.getComputedStyle(e).display === 'none') return true; if (e.classList && e.classList.contains('ytf-keyword-hidden')) return true; } return false; };
const TITLE = 'h3, h4, .media-item-headline, #video-title, .yt-lockup-metadata-view-model__title';
const CHAN = '.ytmBadgeAndBylineRendererItemByline, ytm-badge-and-byline-renderer, .media-item-byline, #channel-name, .ytd-channel-name, .ytLockupMetadataViewModelMetadata .ytContentMetadataViewModelMetadataRow:first-child .ytContentMetadataViewModelMetadataText';
const MOBILE = ['tests/dom-regression/fixtures/watch.html.gz', 'https://m.youtube.com/watch?v=aqz-KE-bpKQ'];
const DESK = ['tools/fixtures/watch-player-desktop.html.gz', 'https://www.youtube.com/watch?v=aqz-KE-bpKQ'];
async function related(dom, cfg) {
  const w = run(dom, cfg); await sleep(700); const d = w.document;
  const box = d.querySelector('ytm-single-column-watch-next-results-renderer [section-identifier="related-items"]')
    || d.querySelector('ytd-watch-next-secondary-results-renderer #items');
  const items = box ? [...box.querySelectorAll('ytm-video-with-context-renderer, yt-lockup-view-model, ytd-compact-video-renderer')] : [];
  return { w, items: items.map(el => ({ el, t: (el.querySelector(TITLE) || { textContent: '' }).textContent.trim(), ch: (el.querySelector(CHAN) || { textContent: '' }).textContent.trim() })) };
}
const kws = cfg => (cfg.keywords || []).map(norm).filter(Boolean);

// ---- related sidebar, real mobile capture ----
{
  const r = await related(load(...MOBILE), {});
  check('mobile: real capture has 12 related cards', r.items.length === 12, 'got ' + r.items.length);
}
{
  const r = await related(load(...MOBILE), { hideRecommended: true });
  check('mobile: hideRecommended hides all 12 related cards', r.items.every(x => hidden(r.w, x.el)));
}
{
  const r = await related(load(...MOBILE), { hideSidebar: true });
  check('mobile: hideSidebar hides the whole watch-next column (12/12)', r.items.every(x => hidden(r.w, x.el)));
}
{
  const cfg = { keywords: ['yakutia', 'kabarett', 'cats'] };
  const r = await related(load(...MOBILE), cfg);
  const hid = r.items.filter(x => hidden(r.w, x.el)).length;
  const leaks = r.items.filter(x => !hidden(r.w, x.el) && kws(cfg).some(k => norm(x.t).includes(k)));
  check('mobile: 3 keywords hide exactly 3 related cards, no leak', hid === 3 && leaks.length === 0, 'hidden=' + hid + ' leaks=' + leaks.length);
}
{
  const r = await related(load(...MOBILE), { hideChannels: ['BBC'] });
  check('mobile: hideChannels hides the BBC related card', r.items.filter(x => hidden(r.w, x.el)).length === 1);
}

// ---- related sidebar, real desktop capture ----
{
  const r = await related(load(...DESK), {});
  check('desktop: real capture has 20 related cards', r.items.length === 20, 'got ' + r.items.length);
}
{
  const r = await related(load(...DESK), { hideSidebar: true });
  check('desktop: hideSidebar hides all 20 related cards', r.items.every(x => hidden(r.w, x.el)));
}
{
  const r = await related(load(...DESK), { hideRecommended: true });
  check('desktop: hideRecommended hides all 20 related cards', r.items.every(x => hidden(r.w, x.el)));
}
{
  const cfg = { keywords: ['grizzy', 'jerry', 'pingu'] };
  const r = await related(load(...DESK), cfg);
  const hid = r.items.filter(x => hidden(r.w, x.el)).length;
  const leaks = r.items.filter(x => !hidden(r.w, x.el) && kws(cfg).some(k => norm(x.t).includes(k) || norm(x.ch).includes(k)));
  check('desktop: 3 keywords hide exactly 5 related cards, no leak', hid === 5 && leaks.length === 0, 'hidden=' + hid + ' leaks=' + leaks.length);
}
{
  const r = await related(load(...DESK), { hideChannels: ["Oscar's Oasis Official"] });
  check('desktop: hideChannels hides the matching related card', r.items.filter(x => hidden(r.w, x.el)).length === 1);
}

// ---- comments, real desktop capture (20 loaded threads) ----
const threads = (w) => [...w.document.querySelectorAll('ytd-comments ytd-comment-thread-renderer, ytm-comment-thread-renderer')];
{
  const w = run(load(...DESK), {}); await sleep(500);
  check('desktop: real capture has 20 comment threads, all visible', threads(w).length === 20 && threads(w).every(t => !hidden(w, t)), 'n=' + threads(w).length);
}
{
  const w = run(load(...DESK), { hideComments: true }); await sleep(500);
  check('desktop: hideComments hides all 20 threads', threads(w).length === 20 && threads(w).every(t => hidden(w, t)));
}
{
  const cfg = { keywords: ['chungus'], filterComments: true };
  const w = run(load(...DESK), cfg); await sleep(600);
  const ts = threads(w);
  const should = ts.filter(t => norm((t.querySelector('#content-text, .comment-text') || { textContent: '' }).textContent).includes('chungus'));
  const leaks = should.filter(t => !hidden(w, t));
  check('desktop: comment keyword filter hides every matching thread, no leak',
    should.length >= 2 && leaks.length === 0, 'matching=' + should.length + ' leaks=' + leaks.length);
}
{
  const w = run(load(...DESK), { keywords: ['chungus'], filterComments: false }); await sleep(600);
  const ts = threads(w);
  const still = ts.filter(t => norm((t.querySelector('#content-text') || { textContent: '' }).textContent).includes('chungus') && !hidden(w, t));
  check('desktop: with the comment toggle off, matching comments stay (filter is opt-in)', still.length >= 2);
}

// ---- comments, real mobile capture (m.youtube.com, comments panel open, 20 threads) ----
const MOB_C = ['tests/dom-regression/fixtures/watch-mobile-comments.html.gz', 'https://m.youtube.com/watch?v=aqz-KE-bpKQ'];
const mthreads = w => [...w.document.querySelectorAll('ytm-comment-thread-renderer')];
const mtext = el => (el.querySelector('.YtmCommentRendererText') || { textContent: '' }).textContent;
{
  const w = run(load(...MOB_C), {}); await sleep(600);
  check('mobile comments: real capture has 20 loaded threads (panel open)', mthreads(w).length === 20, 'n=' + mthreads(w).length);
}
{
  const cfg = { keywords: ['chungus'], filterComments: true };
  const w = run(load(...MOB_C), cfg); await sleep(700);
  const ts = mthreads(w);
  const should = ts.filter(t => norm(mtext(t)).includes('chungus'));
  check('mobile comments: keyword filter hides every matching thread, no leak',
    should.length >= 5 && should.every(t => hidden(w, t)) && ts.filter(t => hidden(w, t)).length === should.length,
    'matching=' + should.length + ' hidden=' + ts.filter(t => hidden(w, t)).length);
}
{
  const w = run(load(...MOB_C), { keywords: ['bergsart'], filterComments: true }); await sleep(700);
  const ts = mthreads(w);
  const byAuthor = ts.filter(t => norm((t.querySelector('.YtmCommentRendererTitle') || { textContent: '' }).textContent).includes('bergsart'));
  check('mobile comments: a keyword matching an author handle hides nothing (text-only, same as desktop)',
    byAuthor.length >= 1 && byAuthor.every(t => !hidden(w, t)), 'authorThreads=' + byAuthor.length);
}
{
  const w = run(load(...MOB_C), { hideComments: true }); await sleep(600);
  const teaser = w.document.querySelector('comments-entry-point-teaser-view-model');
  check('mobile comments: hideComments hides all 20 threads and the teaser',
    mthreads(w).length === 20 && mthreads(w).every(t => hidden(w, t)) && (!teaser || hidden(w, teaser)));
}

// ---- end screen / up-next overlay: real class names ----
{
  const w = run(load(...DESK), { hideEndscreen: true }); await sleep(300);
  const d = w.document;
  const mk = cls => { const e = d.createElement('div'); e.className = cls.replace(/^\./, ''); d.body.appendChild(e); return e; };
  const ups = ['.ytp-autonav-endscreen-upnext-container', '.ytp-autonav-endscreen-countdown-container', '.ytp-autonav-endscreen-countdown-overlay', '.ytp-videowall-still'].map(mk);
  check('endscreen: hideEndscreen hides the up-next countdown and video wall (real class names)',
    ups.every(e => w.getComputedStyle(e).display === 'none'), ups.map(e => e.className + '=' + w.getComputedStyle(e).display).join(','));
}
{
  const w = run(load(...DESK), {}); await sleep(300);
  const e = w.document.createElement('div'); e.className = 'ytp-autonav-endscreen-upnext-container'; w.document.body.appendChild(e);
  check('endscreen: with the toggle off the up-next overlay is not hidden by us', w.getComputedStyle(e).display !== 'none');
}

// ---- up-next autoplay card: desktop tag is a judged container ----
{
  const dom = load(...DESK);
  const d = dom.window.document;
  const card = d.createElement('ytd-compact-autoplay-renderer');
  card.innerHTML = '<a href="/watch?v=next1"><h3 class="title">Bunny adventures next</h3></a>';
  d.querySelector('ytd-watch-next-secondary-results-renderer #items').appendChild(card);
  const w = run(dom, { keywords: ['adventures'] }); await sleep(600);
  check('autoplay: desktop up-next card (ytd-compact-autoplay-renderer) is keyword-judged', hidden(w, card));
}

// ---- disableAutoplay keeps trying until the toggle really flips ----
{
  const dom = load(...DESK);
  const d = dom.window.document;
  /* the real capture carries the player's own toggle (aria-checked="true"); make it behave like the live one:
     a click before the player is ready does nothing, only the 7th click turns autoplay off */
  const btn = d.querySelector('.ytp-autonav-toggle-button[aria-checked="true"]');
  check('autoplay: real desktop capture carries the autonav toggle, checked', !!btn);
  let clicks = 0;
  btn.addEventListener('click', () => { clicks++; if (clicks >= 7) btn.setAttribute('aria-checked', 'false'); });
  run(dom, { disableAutoplay: true }); await sleep(300);
  for (let i = 0; i < 8; i++) { d.body.appendChild(d.createElement('div')); await sleep(900); }
  check('autoplay: disableAutoplay retries until aria-checked is false (past the old 5-try cap)',
    btn.getAttribute('aria-checked') === 'false' && clicks >= 7, 'clicks=' + clicks + ' aria=' + btn.getAttribute('aria-checked'));
}
console.log((fail ? fail + ' FAIL, ' : '') + pass + ' PASS');
process.exit(fail ? 1 : 0);
