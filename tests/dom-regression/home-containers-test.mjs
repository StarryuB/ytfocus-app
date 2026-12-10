// home-containers lane: RED tests for mobile Home/Subs containers/shorts markers
// evidenced in public sources (2026-11) but missing from filters.json:
//  1. ytm-shorts-lockup-view-model-v2 inside ytm-rich-item-renderer
//     (github.com/raktimrabha/remove-youtube-shorts README Nov 2026:
//      m.youtube.com##ytm-rich-item-renderer:has(a[href^="/shorts/"], ytm-shorts-lockup-view-model, ytm-shorts-lockup-view-model-v2);
//      also raw.githubusercontent.com/0xMH/ublock-youtube-shorts/main/youtube-shorts.txt,
//      raw.githubusercontent.com/gijsdev/ublock-hide-yt-shorts/master/list.txt)
//  2. ytm-video-with-context-renderer with ytm-thumbnail-overlay-time-status-renderer[data-style="SHORTS"]
//     and NO /shorts/ link (gijsdev: m.youtube.com##ytm-thumbnail-overlay-time-status-renderer[data-style="SHORTS"]:upward(ytm-video-with-context-renderer);
//      0xMH: youtube.com##ytm-video-with-context-renderer:has([data-style="SHORTS"]))
// Run: node home-containers-test.mjs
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

function page(body) {
  return new JSDOM('<!doctype html><html><head></head><body><ytm-app><ytm-browse class="YtmBrowseHost"><ytm-single-column-browse-results-renderer><ytm-rich-grid-renderer>' + body +
    '</ytm-rich-grid-renderer></ytm-single-column-browse-results-renderer></ytm-browse></ytm-app></body></html>',
    { url: 'https://m.youtube.com/', runScripts: 'outside-only', pretendToBeVisual: true });
}
function run(dom, cfg) {
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  return w;
}
const hidden = (w, el) => !!el && el.classList.contains('ytf-keyword-hidden');

// Markup quoted from the sources' selectors: element names/attrs exactly as the sources match them.
const V2_LOCKUP_CARD = '<ytm-rich-item-renderer><ytm-shorts-lockup-view-model-v2><a href="/watch?v=abc123"><span class="shortsLockupViewModelHostTitle">Cool short</span></a></ytm-shorts-lockup-view-model-v2></ytm-rich-item-renderer>';
const DATA_STYLE_CARD = '<ytm-video-with-context-renderer><a href="/watch?v=def456"><h3 class="media-item-headline">Some clip</h3><ytm-thumbnail-overlay-time-status-renderer data-style="SHORTS">60</ytm-thumbnail-overlay-time-status-renderer></a></ytm-video-with-context-renderer>';
const NORMAL_CARD = '<ytm-rich-item-renderer><ytm-media-item><a href="/watch?v=xyz789"><h3 class="media-item-headline">Piano lesson</h3></a><ytm-badge-and-byline-renderer><span class="yt-core-attributed-string">Beta</span></ytm-badge-and-byline-renderer></ytm-media-item></ytm-rich-item-renderer>';

{
  const dom = page(V2_LOCKUP_CARD + DATA_STYLE_CARD + NORMAL_CARD);
  const w = run(dom, { hideShorts: true });
  await sleep(500);
  const d = w.document;
  check('H1 shorts v2 lockup card hidden (source: raktimrabha/0xMH/gijsdev)',
    hidden(w, d.querySelector('ytm-rich-item-renderer')));
  check('H2 data-style=SHORTS card hidden without /shorts/ link (source: gijsdev/0xMH)',
    hidden(w, d.querySelector('ytm-video-with-context-renderer')));
  const normal = d.querySelectorAll('ytm-rich-item-renderer')[1];
  check('H3 normal video card stays', normal && !hidden(w, normal));
}
{
  const dom = page(V2_LOCKUP_CARD + DATA_STYLE_CARD);
  const w = run(dom, { hideShorts: false, topics: { showOnly: [], hide: [] } });
  await sleep(500);
  check('H4 hideShorts off: v2 lockup card untouched', !hidden(w, w.document.querySelector('ytm-rich-item-renderer')));
}
console.log('home-containers tests:', pass, 'pass,', fail, 'fail');
process.exit(fail ? 1 : 0);
