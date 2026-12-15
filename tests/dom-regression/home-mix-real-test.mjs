// REAL negative: the Mix WATCH page (rig capture, fixtures tools/fixtures/watch-mix-desktop.html.gz, url carries list=RD...) has 4 real yt-lockup-view-model VIDEO cards.
// With hidePlaylist + hideMixes on they must NOT be hidden (a video inside a Mix is a video). injection.js REAL in jsdom.
// NOT covered, no capture exists: a Mix lockup or a podcast card in a feed/search (searched rig-a /data, /downloads: only these watch-Mix pages; the Mix lockup case stays constructed).
import { readFileSync } from 'node:fs'; import zlib from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const html = zlib.gunzipSync(readFileSync(HERE + '../../tools/fixtures/watch-mix-desktop.html.gz')).toString();
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
check('injection.js is non-trivial (' + js.length + ' bytes; an empty script would pass the not-hidden checks below vacuously)', js.length > 10000);
const n = (html.match(/<yt-lockup-view-model/g) || []).length;
check('fixture has 4 real lockups (' + n + ')', n === 4);
for (const cfg of [{ hidePlaylist: true, hideMixes: true }, { hideMixes: true }, { hidePlaylist: true }]) {
  const dom = new JSDOM(html, { url: 'https://www.youtube.com/watch?v=aqz-KE-bpKQ&list=RDaqz-KE-bpKQ', runScripts: 'outside-only' });
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(600);
  const all = [...dom.window.document.querySelectorAll('yt-lockup-view-model')];
  const hid = all.filter(e => { for (let x = e; x; x = x.parentElement) if (x.classList && x.classList.contains('ytf-keyword-hidden')) return true; return false; }).length;
  check('REAL Mix watch page ' + JSON.stringify(cfg) + ': video lockups hidden ' + hid + ' of ' + all.length, hid === 0);
}
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail || !pass ? 1 : 0);
