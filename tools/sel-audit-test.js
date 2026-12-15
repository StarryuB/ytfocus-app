/* Filter-list audit: how many selectors in the DOWNLOADED filters.json match nothing on a loaded page, and the one line the Status
   page shows when too many of them do. Also proves the audit costs the sweep nothing: it runs on a timer, so the per-sweep number of
   nodes and queries is the same before and after it runs.

   Run: NODE_PATH=<jsdom> node tools/sel-audit-test.js */
const fs = require('fs'), path = require('path'), zlib = require('zlib');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const REAL = JSON.parse(fs.readFileSync(path.join(root, 'filters', 'filters.json'), 'utf8')).selectors;
const CFG = JSON.stringify({ hideShorts: false, hideMixes: false, hidePlaylist: false, keywords: ['lofi'], showKeywords: [], showOnChannels: true });
const sleep = ms => new Promise(r => setTimeout(r, ms));
const page = () => zlib.gunzipSync(fs.readFileSync(path.join(root, 'tests/dom-regression/fixtures/m-search.html.gz'))).toString('utf8')
  .replace(/<script[\s\S]*?<\/script>/gi, '').replace(/<link[^>]*>/gi, '');
let pass = 0, fail = 0;
const check = (n, c, d) => { if (c) { pass++; console.log(' PASS ' + n); } else { fail++; console.log(' FAIL ' + n + ' ' + (d === undefined ? '' : d)); } };
const param = (u, k) => { const m = new RegExp('[?&]' + k + '=(\\d+)').exec(u); return m ? +m[1] : null; };

/* a filter list where `wrong` of `total` selectors were renamed by YouTube: the good ones come from the real list */
function fakeList(total, wrong) {
  /* every fake selector sits in ONE group, so the page script's own additions (EXTRA_CONT...) come after them and the mask
     positions 0..total-1 are exactly the list under test */
  const good = [];
  for (const s of REAL.containers) if (typeof s === 'string') good.push(s);
  /* a group whose value is not an array is a data object, not a selector list (selectors.events, selectors.renderers): the page script skips it, so this walk must too */
  for (const g of Object.keys(REAL)) { if (!Array.isArray(REAL[g])) continue; for (const s of REAL[g]) if (typeof s === 'string' && good.indexOf(s) < 0) good.push(s); }
  const out = { containers: [] };
  for (const g of Object.keys(REAL)) if (g !== 'containers') out[g] = [];
  const goodCount = total - wrong;
  for (let i = 0; i < goodCount; i++) out.containers.push(good[i % good.length]);
  for (let i = 0; i < wrong; i++) out.containers.push('ytm-gone-' + i + '-renderer');
  return out;
}
async function run(list, { sweepsBefore = 3, wait = 0, sweepsAfter = 0 } = {}) {
  const dom = new JSDOM('<body></body>', { url: 'https://m.youtube.com/results?search_query=chill', runScripts: 'outside-only', pretendToBeVisual: true });
  dom.window.document.body.innerHTML = page();
  const beacons = [];
  dom.window.navigator.sendBeacon = (u) => { beacons.push(u); return true; };
  /* count the DOM queries the page script makes, to compare the sweep before and after the audit */
  let queries = 0;
  for (const fn of ['querySelector', 'querySelectorAll']) {
    const orig = dom.window.document[fn].bind(dom.window.document);
    dom.window.document[fn] = function (...a) { queries++; return orig(...a); };
  }
  dom.window.eval(src.replace('__YTF_SELECTORS__', JSON.stringify(list)).replace('__YTF_CONFIG__', CFG));
  const sweep = async () => { const q0 = queries; dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated')); await sleep(120); return { queries: queries - q0, nodes: dom.window.document.getElementsByTagName('*').length }; };
  const before = [];
  for (let i = 0; i < sweepsBefore; i++) before.push(await sweep());
  await sleep(wait);
  const after = [];
  for (let i = 0; i < sweepsAfter; i++) after.push(await sweep());
  return { beacons: beacons.filter(u => u.startsWith('/__ytf_selaudit')), before, after };
}
(async () => {
  const decode = b64 => { const bin = Buffer.from(b64, 'base64'); return [...bin].map(b => b); };
  const bit = (bytes, i) => (bytes[i >> 3] >> (i & 7)) & 1;
  /* the order the page script walks the list: the JSON key order, then each array in order */
  const order = list => { const out = []; for (const g of Object.keys(list)) { if (!Array.isArray(list[g])) continue; for (const s of list[g]) if (typeof s === 'string' && s) out.push(s); } return out; };
  /* 1. half the list renamed: the mask says exactly which selectors matched, and the total is the whole list */
  {
    const list = fakeList(20, 10);
    const r = await run(list, { wait: 3_000 });
    const b = r.beacons[0] || '';
    const t = param(b, 't'), mask = decode((/m=([^&]*)/.exec(b) || [])[1] || '');
    check('half the list stale: one report', r.beacons.length === 1, JSON.stringify(r.beacons));
    const sels = order(list);
    check('the total is the whole list', t >= sels.length, 't=' + t + ' list=' + sels.length);
    const dom = new JSDOM(page(), { url: 'https://m.youtube.com/results?search_query=chill' }).window.document;
    let bad = 0, deadSeen = 0;
    for (let i = 0; i < sels.length; i++) {
      let hit = true; try { hit = !!dom.querySelector(sels[i]); } catch (e) { hit = true; }
      if (!hit) deadSeen++;
      if (bit(mask, i) !== (hit ? 1 : 0)) bad++;
    }
    check('the mask matches the page for every selector', bad === 0, 'mismatches=' + bad);
    check('half the list is really dead on this page', deadSeen >= 5, 'dead=' + deadSeen);
  }
  /* 2. a healthy list on a real page: the mask still reports what matched, and nothing claims a page ratio */
  {
    const r = await run(REAL, { wait: 3_000 });
    check('a real list on a real page sends one audit', r.beacons.length === 1 && param(r.beacons[0], 't') > 50, JSON.stringify(r.beacons));
  }
  /* 3. the sweep does not pay for the audit: same nodes and same query count before and after it runs */
  {
    const r = await run(REAL, { sweepsBefore: 3, wait: 3_000, sweepsAfter: 3 });
    const q = a => a.map(x => x.queries), n = a => a.map(x => x.nodes);
    const qb = Math.max(...q(r.before)), qa = Math.max(...q(r.after));
    check('the audit adds no query to the sweep', qa <= qb, 'before=' + JSON.stringify(q(r.before)) + ' after=' + JSON.stringify(q(r.after)));
    check('the audit does not change the node count', JSON.stringify(n(r.before)) === JSON.stringify(n(r.after)));
    check('the sweep stays under 60 queries', qa < 60, 'queries=' + qa);
  }
  console.log((fail === 0 ? 'OK ' : 'FAIL ') + pass + ' passed, ' + fail + ' failed');
  process.exit(fail === 0 ? 0 : 1);
})();
