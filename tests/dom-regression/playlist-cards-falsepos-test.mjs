// NEGATIVE cases: a VIDEO must never be hidden by hidePlaylist / hideMixes. Lockup rule: only the FIRST link of the lockup, and only when its path is exactly /playlist?list= .
// A video opened inside a playlist or Mix (watch?v=..&list=PL.. / &list=RD..) is a video. Run: node playlist-cards-falsepos-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const h3 = t => `<h3 class="media-item-headline">${t}</h3>`;
const LOCK = inner => `<ytm-lockup-view-model>${inner}</ytm-lockup-view-model>`;
const CASES = [
  ['video lockup, watch?v&list=PL', LOCK(`<a href="/watch?v=v1&list=PLa">${h3('Lesson 3')}</a>`)],
  ['video lockup, watch?v&list=RD (video inside a Mix)', LOCK(`<a href="/watch?v=v1&list=RDv1">${h3('Song')}</a>`)],
  ['video lockup, absolute watch url with list=RD', LOCK(`<a href="https://m.youtube.com/watch?v=v1&list=RDv1&start_radio=1">${h3('Song')}</a>`)],
  ['lockup whose first link is the channel, playlist link later', LOCK(`<a href="/@chef">Chef</a><a href="/playlist?list=PLz">${h3('From the channel')}</a>`)],
  ['video lockup with many links, playlist link last', LOCK(`<a href="/watch?v=v1">${h3('Video')}</a><a href="/@chef">Chef</a><a href="/playlist?list=PLz">Playlist</a><a href="/watch?v=v2&list=RDx">next</a>`)],
  ['lockup with a /watch link whose query merely contains playlist', LOCK(`<a href="/watch?v=v1&pp=playlist?list=PLq">${h3('Video')}</a>`)],
];
let pass = 0, fail = 0;
{ const ok = js.length > 10000; ok ? pass++ : fail++; console.log(ok ? ' PASS' : ' FAIL', 'injection.js is non-trivial (' + js.length + ' bytes; an empty script would pass every negative case below vacuously)'); }
for (const [name, lock] of CASES) for (const cfg of [{ hidePlaylist: true }, { hideMixes: true }, { hidePlaylist: true, hideMixes: true }]) {
  const html = '<!doctype html><html><head></head><body><ytm-app><ytm-rich-item-renderer id="c">' + lock + '</ytm-rich-item-renderer></ytm-app></body></html>';
  const dom = new JSDOM(html, { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: false, hidePlaylist: false, hideMixes: false }, cfg))));
  await sleep(300);
  const hidden = [...d.querySelectorAll('#c, #c *')].some(e => e.classList.contains('ytf-keyword-hidden') || w.getComputedStyle(e).display === 'none');
  const ok = !hidden; ok ? pass++ : fail++;
  console.log(ok ? ' PASS' : ' FAIL', name, JSON.stringify(cfg), ok ? '' : 'VIDEO HIDDEN');
}
console.log(`ran ${pass + fail} cases: ${pass} pass, ${fail} fail`);
process.exit(fail || !pass ? 1 : 0);
