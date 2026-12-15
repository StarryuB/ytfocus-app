/* The three corpus pages that looked like selector drift and are not. Each is a real page captured by the corpus lane, kept here so
   the reason is a test and not a sentence in a document:
   - watch-unhydrated.html.gz: 4 related-video lockup cards, every one with empty text (the shelf was serialized before it hydrated).
     The containers match, so the page is healthy; title and channel match nothing and must NOT be reported as drift.
   - search-playlists-only-a/b.html.gz: search result pages whose cards are all ytm-compact-playlist-renderer, no video card at all.
     searchCards matching nothing is correct there, not drift.
   Run: NODE_PATH=<jsdom> node tools/selector-health-corpus-test.js */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const SEL = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors;
const CFG = JSON.stringify({ hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: ['lofi'], showKeywords: [], showOnChannels: true });
const sleep = ms => new Promise(r => setTimeout(r, ms));
const fixture = n => zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-regression/fixtures/corpus', n))).toString('utf8')
  .replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
let pass = 0, fail = 0;
const check = (n, c, d) => { if (c) { pass++; console.log(' PASS ' + n); } else { fail++; console.log(' FAIL ' + n + ' ' + (d === undefined ? '' : d)); } };
const param = (u, k) => { const m = new RegExp('[?&]' + k + '=([a-z0-9_-]*)').exec(u); return m ? m[1] : null; };

async function run(html, url) {
  const dom = new JSDOM('<body></body>', { url, runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.document.body.innerHTML = html;
  const beacons = [];
  dom.window.navigator.sendBeacon = (u) => { if (u.startsWith('/__ytf_health')) beacons.push(u); return true; };
  dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(SEL)).replace('__YTF_CONFIG__', CFG));
  for (let i = 0; i < 4; i++) { dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await sleep(2100); }
  return { beacons, doc: dom.window.document };
}

(async () => {
  /* 1. the unhydrated watch page */
  {
    const html = fixture('watch-unhydrated.html.gz');
    const d = new JSDOM(html, { url: 'https://m.youtube.com/watch?v=x' }).window.document;
    const cards = d.querySelectorAll(SEL.containers.join(','));
    const empty = [...cards].filter(c => !(c.textContent || '').replace(/\s+/g, '').length).length;
    check('corpus watch page: it really is a shelf with no text', cards.length > 0 && empty === cards.length, 'cards=' + cards.length + ' empty=' + empty);
    check('corpus watch page: no title or channel element at all', d.querySelectorAll(SEL.title.join(',')).length === 0 && d.querySelectorAll(SEL.channel.join(',')).length === 0);
    const r = await run(html, 'https://m.youtube.com/watch?v=x');
    const groups = r.beacons.map(u => param(u, 'g'));
    check('corpus watch page: containers are healthy, so the page is not reported', groups.indexOf('containers') < 0, JSON.stringify(r.beacons));
    check('corpus watch page: an unhydrated shelf is NOT reported as a dead title', groups.indexOf('title') < 0, JSON.stringify(r.beacons));
    check('corpus watch page: nothing hidden', r.doc.querySelectorAll('.ytf-keyword-hidden').length === 0);
  }
  /* 2. the two search pages that only have playlist cards */
  for (const name of ['search-playlists-only-a.html.gz', 'search-playlists-only-b.html.gz']) {
    const html = fixture(name);
    const d = new JSDOM(html, { url: 'https://m.youtube.com/results?search_query=x' }).window.document;
    const videos = [...d.querySelectorAll(SEL.containers.join(','))].filter(c => c.querySelector('a[href*="/watch?v="]')).length;
    check('corpus ' + name + ': it really has no video card', videos === 0, 'videoCards=' + videos);
    const r = await run(html, 'https://m.youtube.com/results?search_query=x');
    const groups = r.beacons.map(u => param(u, 'g'));
    check('corpus ' + name + ': searchCards matching nothing is not drift', groups.indexOf('searchCards') < 0, JSON.stringify(r.beacons));
    check('corpus ' + name + ': the title group is healthy here', groups.indexOf('title') < 0, JSON.stringify(r.beacons));
    check('corpus ' + name + ': nothing hidden', r.doc.querySelectorAll('.ytf-keyword-hidden').length === 0);
  }
  console.log((fail === 0 ? 'OK ' : 'FAIL ') + pass + ' passed, ' + fail + ' failed');
  process.exit(fail === 0 ? 0 : 1);
})();
