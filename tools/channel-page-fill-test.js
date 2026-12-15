/* Channel-page continuation: a channel page whose every card the filter hid must stay scrollable and end with a line of the
   app's own, not a silent blank page (measured 2026-12-14 on /@MrBeast/videos: 808/808 cards hidden, visibleCards 0,
   messageRenderer 0, sentinel 0, scrollRange 0, no further request). jsdom stand-in: layout is faked, so the assertions are
   "the spacer is in the DOM", not pixel heights.
   C1 channel page, all cards hidden, no sentinel -> the spacer goes in (the page stays scrollable and the nudge can run).
   C2 channel page with one visible card -> no spacer. C3 home feed, all cards hidden, no sentinel -> the sentinel guard still
   applies there: no spacer (the fix must not turn other pages into an endless pull). C4 a /shorts channel page counts too.
   Usage: NODE_PATH=<jsdom> node tools/channel-page-fill-test.js [repo dir=..] */
const fs = require('fs'), path = require('path');
const { JSDOM } = require('jsdom');
const root = path.resolve(process.argv[2] || path.join(__dirname, '..'));
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const sel = JSON.stringify(JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const card = (i, t) => '<ytm-video-with-context-renderer><a href="/watch?v=v' + i + '"><h3>' + t + ' ' + i + '</h3></a><ytm-badge-and-byline-renderer><span>Channel ' + (i % 40) + '</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';

async function mk(html, cfg, url) {
  const w = new JSDOM('<!doctype html><html lang="' + 'en' + '"><body><div id="c">' + html + '</div></body></html>',
    { url, runScripts: 'outside-only', pretendToBeVisual: true }).window;
  w.eval(src.replace('__YTF_SELECTORS__', () => sel).replace('__YTF_CONFIG__', () => JSON.stringify(Object.assign(
    { keywords: ['skibidi'], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: false, hideMixes: false }, cfg))));
  await sleep(4200);   /* three pull tries at 100 / 350 / 350 ms, then the end line */
  return w;
}
const state = w => ({
  spacer: !!w.document.getElementById('ytf-fill'),
  hidden: w.document.querySelectorAll('.ytf-keyword-hidden').length,
});
let fail = 0;
const ck = (n, ok, extra) => { console.log((ok ? 'PASS' : 'FAIL') + ' ' + n + (extra ? ' ' + extra : '')); if (!ok) fail++; };

(async () => {
  const allHidden = Array.from({ length: 40 }, (_, i) => card(i, 'skibidi toilet')).join('');
  const mixed = Array.from({ length: 40 }, (_, i) => card(i, i === 7 ? 'calm piano' : 'skibidi toilet')).join('');

  const c1 = await mk(allHidden, {}, 'https://m.youtube.com/@MrBeast/videos');
  const s1 = state(c1);
  ck('C1 channel page, all cards hidden, no sentinel: the spacer goes in so the page can ask for more', s1.hidden === 40 && s1.spacer, JSON.stringify(s1));
  c1.close();

  const c2 = await mk(mixed, {}, 'https://m.youtube.com/channel/UCX6OQ3DkcsbYNE6H8uQQuVA/videos');
  const s2 = state(c2);
  ck('C2 a visible card on a channel page needs no spacer', !s2.spacer, JSON.stringify(s2));
  c2.close();

  const c3 = await mk(allHidden, {}, 'https://m.youtube.com/');
  const s3 = state(c3);
  ck('C3 home feed, all cards hidden, no sentinel: the guard still holds (no spacer)', !s3.spacer, JSON.stringify(s3));
  c3.close();

  const c4 = await mk(allHidden, {}, 'https://m.youtube.com/@MrBeast/shorts');
  const s4 = state(c4);
  ck('C4 a /shorts channel page is a channel page too', s4.spacer, JSON.stringify(s4));
  c4.close();

  console.log(fail ? fail + ' FAILED' : 'PASS channel-page-fill');
  process.exit(fail ? 1 : 0);
})();