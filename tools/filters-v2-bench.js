/* v2 measurement bench (jsdom, dev box; NOT phone numbers).
   Measures the injected filter's cost on three scenarios and prints a table + JSON:
     nav    - one SPA navigation (YouTube fires yt-navigate-finish + several yt-page-data-updated, no reload):
              full-document card queries per navigation, every querySelectorAll call, nodes handed back by them, wall ms p50/p95.
     pass   - one settled pass over a 400-card feed: nodes returned by queries, ms.
     flick  - a continuation batch of matching cards inserted with their titles already in place:
              frames on which a matching card was visible before it was hidden, and hide latency ms p50/p95.
   Usage: NODE_PATH=<jsdom> node tools/filters-v2-bench.js [--json out.json] [--tag before|after]
   It reads app/src/main/assets/injection.js as it is in the tree, so the same command before and after a change is the comparison. */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM, VirtualConsole } = require('jsdom');
const root = path.join(__dirname, '..');
const css = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.css'), 'utf8');
const SRC_PATH = (() => { const i = process.argv.indexOf('--src'); return i >= 0 ? process.argv[i + 1] : path.join(root, 'app/src/main/assets/injection.js'); })();
const src = fs.readFileSync(SRC_PATH, 'utf8');
const filters = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8'));
const sel = JSON.stringify(filters.selectors);
const CONTAINERS = filters.selectors.containers;
const args = process.argv.slice(2);
const opt = (n, d) => { const i = args.indexOf(n); return i >= 0 ? args[i + 1] : d; };
const TAG = opt('--tag', 'run'), OUT = opt('--json', '');
const CFG = { keywords: ['minecraft', 'fortnite', 'skibidi'], showKeywords: [], showOnChannels: false };

const fixture = n => zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-regression/fixtures/' + n))).toString('utf8');
const bodyOf = html => { const i = html.indexOf('<body'); const j = html.indexOf('>', i); const k = html.lastIndexOf('</body>'); return html.slice(j + 1, k); };

/* one card, the shape m.youtube.com renders on a search/home feed */
const card = i => `<ytm-video-with-context-renderer><a href="/watch?v=v${i}"><ytm-media-item>`
  + `<h3 class="media-item-headline"><a href="/watch?v=v${i}">calm piano lofi video number ${i} for study</a></h3>`
  + `<ytm-badge-and-byline-renderer><span>Channel ${i % 40}</span><span>${i * 37} views</span></ytm-badge-and-byline-renderer>`
  + `</ytm-media-item></a></ytm-video-with-context-renderer>`;
const matchingCard = i => `<ytm-video-with-context-renderer><a href="/watch?v=m${i}"><ytm-media-item>`
  + `<h3 class="media-item-headline"><a href="/watch?v=m${i}">minecraft survival episode ${i}</a></h3>`
  + `<ytm-badge-and-byline-renderer><span>Channel ${i % 40}</span><span>${i * 37} views</span></ytm-badge-and-byline-renderer>`
  + `</ytm-media-item></a></ytm-video-with-context-renderer>`;

function instrument(w, c) {
  const D = w.Document.prototype, E = w.Element.prototype;
  const isContainer = s => typeof s === 'string' && CONTAINERS.some(t => s.indexOf(t) !== -1);
  const qsa = D.querySelectorAll, eqsa = E.querySelectorAll;
  D.querySelectorAll = function (s) {
    const r = qsa.call(this, s); c.qsa++; c.nodes += r.length;
    if (isContainer(s)) { c.docCardQ++; c.docCardNodes += r.length; }
    return r;
  };
  E.querySelectorAll = function (s) { const r = eqsa.call(this, s); c.qsa++; c.nodes += r.length; return r; };
  const qs = E.querySelector, m = E.matches, cl = E.closest;
  E.querySelector = function (s) { c.qs++; return qs.call(this, s); };
  E.matches = function (s) { c.matches++; return m.call(this, s); };
  E.closest = function (s) { c.closest++; return cl.call(this, s); };
  return c;
}
const zero = () => ({ qsa: 0, nodes: 0, docCardQ: 0, docCardNodes: 0, qs: 0, matches: 0, closest: 0 });
const diff = (a, b) => { const o = {}; for (const k in a) o[k] = a[k] - b[k]; return o; };
const sum = a => { const o = zero(); for (const x of a) for (const k in o) o[k] += x[k] || 0; return o; };
const pct = (arr, p) => { const s = [...arr].sort((x, y) => x - y); return s[Math.min(s.length - 1, Math.floor((s.length - 1) * p))]; };
const f1 = n => Math.round(n * 10) / 10;

function mkDom(html, url) {
  const d = new JSDOM(html.replace('</head>', '<style>' + css + '</style></head>'), { url, runScripts: 'outside-only', pretendToBeVisual: true, virtualConsole: new VirtualConsole() });
  const w = d.window;
  const c = instrument(w, zero());
  w.eval(src.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify(CFG)));
  return { d, w, c };
}
const frame = w => new Promise(r => w.requestAnimationFrame(() => r()));
const sleep = ms => new Promise(r => setTimeout(r, ms));

(async () => {
  const out = { tag: TAG, nav: null, pass: null, flick: null };

  /* ---- nav: home -> search -> watch -> home, the way YouTube's SPA does it (no reload) ---- */
  {
    const pages = [
      { url: 'https://m.youtube.com/', body: bodyOf(fixture('home.html.gz')) },
      { url: 'https://m.youtube.com/results?search_query=lofi', body: bodyOf(fixture('m-search.html.gz')) },
      { url: 'https://m.youtube.com/watch?v=aqz-KE-bpKQ', body: bodyOf(fixture('watch.html.gz')) },
      { url: 'https://m.youtube.com/', body: bodyOf(fixture('home.html.gz')) },
    ];
    const { w, c } = mkDom('<!doctype html><html lang="en"><head></head><body><div id="page">' + pages[0].body + '</div></body></html>', pages[0].url);
    await frame(w); await frame(w); await sleep(30);
    const per = [];
    for (let i = 1; i < pages.length; i++) {
      const p = pages[i];
      const before = { ...c };
      const t0 = w.performance.now();
      w.history.pushState({}, '', p.url);                       /* the injection patches pushState -> ytf-locchange */
      w.document.getElementById('page').innerHTML = p.body;       /* YouTube swaps the page contents, no reload */
      w.dispatchEvent(new w.Event('yt-navigate-start'));
      w.dispatchEvent(new w.Event('yt-navigate-finish'));
      for (let k = 0; k < 4; k++) w.dispatchEvent(new w.Event('yt-page-data-updated'));  /* real pages fire this 3-6 times */
      await frame(w); await frame(w); await sleep(60);
      per.push({ ...diff({ ...c }, before), ms: w.performance.now() - t0 });
    }
    const s = sum(per);
    out.nav = {
      navigations: per.length,
      docCardQueriesPerNav: f1(per.reduce((a, x) => a + x.docCardQ, 0) / per.length),
      qsaCallsPerNav: f1(per.reduce((a, x) => a + x.qsa, 0) / per.length),
      nodesPerNav: Math.round(per.reduce((a, x) => a + x.nodes, 0) / per.length),
      docCardNodesPerNav: Math.round(per.reduce((a, x) => a + x.docCardNodes, 0) / per.length),
      msP50: f1(pct(per.map(x => x.ms), 0.5)), msP95: f1(pct(per.map(x => x.ms), 0.95)),
      perNav: per.map(x => ({ docCardQ: x.docCardQ, qsa: x.qsa, nodes: x.nodes, ms: f1(x.ms) })),
      totals: s,
    };
    w.close();
  }

  /* ---- pass: one settled pass over a 400-card feed ---- */
  {
    const cards = Array.from({ length: 400 }, (_, i) => card(i)).join('');
    const { w, c } = mkDom('<!doctype html><html lang="en"><head></head><body><ytm-app><ytm-browse><div id="contents">' + cards + '</div></ytm-browse></ytm-app></body></html>', 'https://m.youtube.com/');
    await frame(w); await frame(w); await sleep(50);
    w.document.getElementById('contents').insertAdjacentHTML('beforeend', card(999));   /* new content, as a continuation does */
    const before = { ...c }, t0 = w.performance.now();
    w.dispatchEvent(new w.Event('yt-navigate-finish'));
    const sync = w.performance.now() - t0;
    await frame(w); await sleep(50);
    const d = diff({ ...c }, before);
    out.pass = { cards: 400, docCardQueries: d.docCardQ, docCardNodes: d.docCardNodes, qsaCalls: d.qsa, nodes: d.nodes, syncMs: f1(sync) };
    w.close();
  }

  /* ---- flick: a continuation batch of matching cards inserted with their titles ---- */
  {
    const base = Array.from({ length: 60 }, (_, i) => card(i)).join('');
    const { w, c } = mkDom('<!doctype html><html lang="en"><head></head><body><ytm-app><ytm-browse><div id="contents">' + base + '</div></ytm-browse></ytm-app></body></html>', 'https://m.youtube.com/');
    await frame(w); await frame(w); await sleep(50);
    const cont = w.document.getElementById('contents');
    const hiddenNow = el => { for (let e = el; e; e = e.parentElement) { if (e.classList && e.classList.contains('ytf-keyword-hidden')) return true; } return false; };
    const framesVisible = [], lat = [], syncHiddenCounts = [], vectors = [];
    for (let rep = 0; rep < 6; rep++) {
      const batch = Array.from({ length: 12 }, (_, i) => matchingCard(rep * 100 + i)).join('');
      const t0 = w.performance.now();
      cont.insertAdjacentHTML('beforeend', batch);
      const added = [...cont.children].slice(-12);
      /* the honest boundary: a setTimeout(0) runs after the mutation microtask checkpoint and before the next frame, so a card still
         visible there is a card that will be painted. Then the frames themselves are sampled too. */
      await sleep(0);
      syncHiddenCounts.push(added.filter(e => hiddenNow(e)).length);
      const vec = [];
      for (let f = 0; f < 4; f++) { await frame(w); vec.push(added.filter(e => !hiddenNow(e)).length); }
      while (added.some(e => !hiddenNow(e)) && w.performance.now() - t0 < 500) await frame(w);
      framesVisible.push(vec[0]);
      vectors.push(vec.join('/'));
      await sleep(30);
    }
    out.flick = {
      cardsPerBatch: 12, reps: framesVisible.length,
      batchesWithVisibleFrame: framesVisible.filter(x => x > 0).length,
      batchesHiddenBeforeNextFrame: syncHiddenCounts.filter(x => x === 12).length,
      visibleAtFirstFrame: framesVisible.join(','), perFrameVectors: vectors.join(' | '),
      maxVisibleInAFrame: Math.max(...framesVisible),
    };
    w.close();
  }

  const line = (k, v) => console.log('  ' + k.padEnd(24) + v);
  console.log('filters-v2-bench [' + TAG + ']');
  console.log('nav (one SPA navigation, 4 fixtures):');
  for (const k of ['docCardQueriesPerNav', 'qsaCallsPerNav', 'nodesPerNav', 'docCardNodesPerNav', 'msP50', 'msP95']) line(k, out.nav[k]);
  console.log('pass (400 cards, one settled pass):');
  for (const k of ['docCardQueries', 'docCardNodes', 'qsaCalls', 'nodes', 'syncMs']) line(k, out.pass[k]);
  console.log('flick (12 matching cards per batch, 6 reps):');
  for (const k of ['batchesHiddenBeforeNextFrame', 'visibleAtFirstFrame', 'maxVisibleInAFrame', 'perFrameVectors']) line(k, out.flick[k]);
  if (OUT) { fs.writeFileSync(OUT, JSON.stringify(out, null, 1)); console.log('json: ' + OUT); }
})();
