// Synthetic Subscriptions shelf variants through the DOM layer (real injection.js + filters.json selectors, jsdom). Table: synthetic-subs-shelves.mjs. Run: node synthetic-subs-shelves-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
import { CASES, subsShelvesJson, subsShelvesHtml } from '../fixtures/synthetic-home/synthetic-subs-shelves.mjs';
const HERE = new URL('./', import.meta.url).pathname;
const FIX = HERE + '../fixtures/synthetic-home/';
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0;
const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
check('subscriptions-shelves-synthetic.json equals builder', readFileSync(FIX + 'subscriptions-shelves-synthetic.json', 'utf8') === JSON.stringify(subsShelvesJson()));
check('subs-shelves-cases.json equals CASES', readFileSync(FIX + 'subs-shelves-cases.json', 'utf8') === JSON.stringify(CASES));
for (const c of CASES) {
  const dom = new JSDOM(subsShelvesHtml(), { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, c.cfg))));
  await sleep(450);
  const gone = el => { for (let e = el; e && e !== d.documentElement; e = e.parentElement) if (e.classList.contains('ytf-keyword-hidden') || w.getComputedStyle(e).display === 'none') return true; return false; };
  const ids = [...d.querySelectorAll('a[href*="/watch?v="], a[href^="/shorts/"], a[href*="/playlist?list="], a[href^="/post/"]')].filter(a => !gone(a)).map(a => a.getAttribute('href').replace(/^.*[?=]v=|^\/shorts\/|^.*list=|^\/post\//, ''));
  if (c.cfg.hidePlaylist) check(c.name + ': the rich-item wrapper of the playlist card is hidden too (no gap)', gone(d.querySelector('ytm-rich-item-renderer:has(> ytm-compact-playlist-renderer)')));
  else check(c.name + ': playlist wrapper stays', !gone(d.querySelector('ytm-rich-item-renderer:has(> ytm-compact-playlist-renderer)')));
  check(c.name, JSON.stringify(ids) === JSON.stringify(c.keptDom || c.kept), JSON.stringify(ids) + ' want ' + JSON.stringify(c.keptDom || c.kept));
}
{ // Library keeps the user's own playlists; a normal video card is never hidden by hidePlaylist; the watch-page panel still hides (css)
  const mk = (url, html) => { const dom = new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true }); const w = dom.window, d = w.document;
    const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
    w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: false, hidePlaylist: true }))); return { w, d }; };
  const lib = mk('https://m.youtube.com/feed/playlists', subsShelvesHtml()); await sleep(450);
  check('Library page: playlist card stays', !lib.d.querySelector('ytm-compact-playlist-renderer').classList.contains('ytf-keyword-hidden'));
  const sub = mk('https://m.youtube.com/feed/subscriptions', subsShelvesHtml()); await sleep(450);
  check('Subscriptions: 4 video cards untouched', [...sub.d.querySelectorAll('ytm-rich-item-renderer:not(:has(ytm-compact-playlist-renderer))')].every(e => !e.classList.contains('ytf-keyword-hidden')));
  const panel = mk('https://m.youtube.com/watch?v=x&list=PLx', '<!doctype html><html><body><ytm-app><ytm-playlist-panel-renderer id="pp"><a href="/watch?v=a">a</a></ytm-playlist-panel-renderer></ytm-app></body></html>'); await sleep(450);
  check('watch playlist panel still hidden by css', panel.w.getComputedStyle(panel.d.getElementById('pp')).display === 'none');
}
{ // wrapper rules: a multi-item wrapper whose FIRST item is a video stays; desktop tags work the same
  const mk2 = (html) => { const dom = new JSDOM('<!doctype html><html><head></head><body><ytm-app>' + html + '</ytm-app></body></html>', { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true }); const w = dom.window, d = w.document;
    w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: false, hidePlaylist: true }))); return d; };
  const d1 = mk2('<ytm-rich-item-renderer id="m"><ytm-media-item><a href="/watch?v=a"><h3 class="media-item-headline">main video</h3></a></ytm-media-item><ytm-compact-playlist-renderer><a href="/playlist?list=PLz">later playlist</a></ytm-compact-playlist-renderer></ytm-rich-item-renderer>');
  await sleep(450);
  check('wrapper with a video first and a playlist later stays', !d1.getElementById('m').classList.contains('ytf-keyword-hidden'));
  const d2 = mk2('<ytd-rich-item-renderer id="dw"><ytd-compact-playlist-renderer><a href="/playlist?list=PLy">pl</a></ytd-compact-playlist-renderer></ytd-rich-item-renderer>');
  await sleep(450);
  check('desktop ytd-rich-item-renderer wrapper of a playlist card hidden', d2.getElementById('dw').classList.contains('ytf-keyword-hidden'));
}
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`);
process.exit(fail || !pass ? 1 : 0);
