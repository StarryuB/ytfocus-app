// Keyword scale bench: what 20, 1 000 and 10 000 keywords cost in the page, on a 500-card feed.
// Real injection.js in jsdom; the machine is stated on the first line of the output (not a phone).
// For each list size: eval (parse + compile), index build (first scan), then N full sweeps of 500 cards, reporting
// p50/p95 of a whole sweep and of one card, plus the heap the list and its index hold.
// Usage: NODE_PATH=<jsdom> node --expose-gc tools/kw-scale-bench.js [sizes=20,1000,10000] [iters=30] [cards=500] [rev]
const fs = require('fs'), path = require('path'), cp = require('child_process');
const { JSDOM } = require('jsdom');
const root = path.join(__dirname, '..');
const rev = process.argv[5];
const get = p => rev ? cp.execFileSync('git', ['show', rev + ':' + p], { cwd: root, encoding: 'utf8', maxBuffer: 1 << 28 }) : fs.readFileSync(path.join(root, p), 'utf8');
let src = get('app/src/main/assets/injection.js');
const sel = JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const sizes = (process.argv[2] || '20,1000,10000').split(',').map(Number);
const ITERS = +(process.argv[3] || 30), CARDS = +(process.argv[4] || 500);

/* per-card and per-sweep timings: scanCard is wrapped, so a card's time includes matching only (not the DOM walk outside it) */
const a1 = 'function scanCard(el) {', a2 = 'function flushDirty() {';
if (src.split(a1).length !== 2 || src.split(a2).length !== 2) { console.log('FAIL instrumentation anchors not unique'); process.exit(1); }
src = src.replace(a1, 'function scanCard(el) { var __t0 = performance.now(); try { return scanCard0(el); } finally { window.__ct.push(performance.now() - __t0); } }\n  function scanCard0(el) {')
         .replace(a2, 'function flushDirty() { var __f = performance.now(); try { return flushDirty0(); } finally { window.__ft.push(performance.now() - __f); } }\n  function flushDirty0() {');

const C = require(path.join(root, 'tools/corpus/corpus.js')).map(x => x[0]);
let seed = 20261215;
const rnd = () => { seed ^= seed << 13; seed >>>= 0; seed ^= seed >>> 17; seed ^= seed << 5; seed >>>= 0; return seed / 4294967296; };
const pick = a => a[Math.floor(rnd() * a.length)];
const pct = (a, p) => { if (!a.length) return 0; const s = [...a].sort((x, y) => x - y); return +s[Math.min(s.length - 1, Math.floor(p * s.length))].toFixed(2); };
const mb = () => { if (global.gc) { global.gc(); global.gc(); } return process.memoryUsage().heapUsed / 1048576; };
const sleep = ms => new Promise(r => setTimeout(r, ms));

/* A realistic list: mostly plain phrases, some =word, ^start, ~substring, a few re: and #@ scoped lines, so the mix is not one mode */
function makeList(n) {
  const out = [];
  const vi = ['nhạc thiếu nhi', 'hoạt hình', 'trò chơi', 'đố vui', 'phim ngắn', 'học tiếng anh', 'bóng đá', 'nấu ăn', 'du lịch', 'tử vi'];
  for (let i = 0; i < n; i++) {
    const r = rnd();
    const base = (r < .35 ? pick(vi) + ' ' + (i % 97) : pick(C).toLowerCase().split(/\s+/).slice(0, 3).join(' ')) + ' ' + (i % 500);
    if (r > .97) out.push('re:^kw' + i + '\\b');
    else if (r > .94) out.push('#@Channel ' + (i % 40) + '\nkw' + i + 'scoped');
    else if (r > .80) out.push('=' + base);
    else if (r > .70) out.push('^' + base);
    else if (r > .62) out.push('~' + base);
    else out.push(base);
  }
  return out;
}
const card = (i, t) => '<ytm-video-with-context-renderer><a href="/watch?v=v' + i + '"><h3 class="media-item-headline">' + t + '</h3></a><ytm-badge-and-byline-renderer><span>Channel ' + (i % 40) + '</span><span>' + (i * 37) + ' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
async function settle(w) { const t0 = Date.now(); let last = -1, quiet = 0; while (Date.now() - t0 < 20000) { await sleep(20); if (w.__ft.length === last) { if (++quiet >= 5) break; } else { quiet = 0; last = w.__ft.length; } } }

/* matching alone: the same parseList/anyOf, 500 titles, no DOM. Answers "what does a card pay for the keyword test" */
function matcherOnly(lines, titles) {
  const a = src.indexOf('function norm(s)'), b = src.indexOf('function anyKw');
  const f = new Function('CFG', 'function arr(x){return Array.isArray(x)?x:[];}var location={pathname:"/",search:""};var LIB_RE=/^$/;' +
    'function ownWatch(){return false;}function onChannelPage(){return false;}function onLibraryPage(){return false;}' +
    src.slice(a, b) + '; return {norm:norm, parseList:parseList, anyOf:anyOf, kws:null};')({ keywords: lines, hideChannels: [], showKeywords: [], showChannels: [], kw: {} });
  const tParse0 = process.hrtime.bigint();
  const parsed = f.parseList(lines);
  const parseMs = Number(process.hrtime.bigint() - tParse0) / 1e6;
  const hay = titles.map(t => f.norm(t));
  /* one call is microseconds, below the timer: time a whole batch of 500 and divide, repeated 20 times, and report the spread of the batches */
  const batches = [];
  for (let r = 0; r < 20; r++) {
    const t0 = process.hrtime.bigint();
    for (const h of hay) f.anyOf(parsed.lit, h);
    batches.push(Number(process.hrtime.bigint() - t0) / 1e6 / hay.length);
  }
  return { card_ms_p50: pct(batches, .5), card_ms_p95: pct(batches, .95), parse_ms: +parseMs.toFixed(1), keywords_parsed: parsed.lit.length };
}

(async () => {
  const os = require('os');
  console.log(`machine: ${os.cpus().length} vCPU ${os.arch()} node ${process.version} jsdom ${require('jsdom/package.json').version}; ${CARDS} cards, ${ITERS} sweeps per size; NOT a phone`);
  for (const n of sizes) {
    const lines = makeList(n);
    /* the DOM first, so the heap delta below is the list and its index only */
    const dom = new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>', { url: 'https://m.youtube.com/results?search_query=x', runScripts: 'outside-only', pretendToBeVisual: true });
    const w = dom.window;
    await sleep(50);
    const heap0 = mb();
    const tEval0 = process.hrtime.bigint();
    w.__ct = []; w.__ft = [];
    w.eval(src.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify({ keywords: lines, showKeywords: [], hideChannels: [], showChannels: [], showOnChannels: true })));
    const evalMs = Number(process.hrtime.bigint() - tEval0) / 1e6;
    await sleep(50);
    const heapEval = mb();
    const c = w.document.getElementById('c');
    const titles = Array.from({ length: CARDS }, (_, i) => (lines.length && i % 10 === 0 ? lines[i % lines.length].replace(/^[=^~]|^re:|^#@.*$/gm, '').trim() || 'kw' + i : pick(C)));
    c.innerHTML = titles.map((t, i) => card(i, t)).join('');
    await settle(w);
    const buildMs = w.__ft.length ? w.__ft[0] : 0;
    const heapAfterBuild = mb();
    /* sweeps: rewrite every title so every card is re-judged */
    const sweep = [], perCard = [];
    for (let it = 0; it < ITERS; it++) {
      w.__ct.length = 0;
      const before = w.__ft.length;
      const hs = c.querySelectorAll('h3');
      for (let i = 0; i < hs.length; i++) hs[i].textContent = titles[i] + ' ' + (it % 2 ? 'x' : 'y');
      await settle(w);
      const flushes = w.__ft.slice(before);
      if (!flushes.length) continue;
      sweep.push(flushes.reduce((a, b) => a + b, 0));
      for (const v of w.__ct) perCard.push(v);
      await sleep(5);
    }
    const heap1 = mb();
    const mo = matcherOnly(lines, titles);
    console.log(JSON.stringify({
      keywords: n, eval_ms: +evalMs.toFixed(1), index_build_ms: +buildMs.toFixed(2),
      sweep_ms_p50: pct(sweep, .5), sweep_ms_p95: pct(sweep, .95),
      card_ms_p50: pct(perCard, .5), card_ms_p95: pct(perCard, .95),
      cards_scanned_per_sweep: +(perCard.length / Math.max(1, sweep.length)).toFixed(0),
      heap_list_mb: +(heapEval - heap0).toFixed(1), heap_index_mb: +(heap1 - heapEval).toFixed(1), sweeps: sweep.length,
      match_only_card_ms_p50: mo.card_ms_p50, match_only_card_ms_p95: mo.card_ms_p95, parse_list_ms: mo.parse_ms
    }));
    dom.window.close();
  }
})();
