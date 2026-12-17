/* Host perf bench: real Chrome (headless), the real injection.js, a YouTube-shaped fixture feed.
 *
 * Measures, per rep:
 *   cold sweep   first sweep() after load over N cards (time, cards judged, nodes walked)
 *   churn        M title mutations/s for C seconds -> per-flush cycle time p50/p95/max
 *   scroll       2000 cards appended in batches (infinite-scroll shape) -> cycle time + throughput
 *   long tasks   PerformanceObserver('longtask') entries the page saw (>50 ms main-thread blocks)
 *   dom/heap     Memory.getDOMCounters, Performance.getMetrics (JSHeapUsedSize)
 *
 * The numbers are this machine's Chrome, not a phone: they rank and compare builds, and they are what CI gates on.
 * Device numbers (Home startup, PSS, dropped frames on a real Android WebView/Cromite) come from tools/perf/device-perf.py.
 *
 * Usage: node tools/perf/host-bench.mjs [--cards 500] [--churn-secs 8] [--reps 3] [--out results.json]
 * Needs: google-chrome (or $CHROME), node 22 (global WebSocket). No npm packages.
 */
import {spawn} from 'node:child_process';
import {mkdtempSync, writeFileSync, readFileSync, existsSync} from 'node:fs';
import {tmpdir} from 'node:os';
import path from 'node:path';
import net from 'node:net';

const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '..', '..');
const arg = (n, d) => { const i = process.argv.indexOf('--' + n); return i > 0 ? process.argv[i + 1] : d; };
const CARDS = +arg('cards', 500);
const CHURN_SECS = +arg('churn-secs', 8);
const REPS = +arg('reps', 3);
const OUT = arg('out', '');
const CHROME = process.env.CHROME || 'google-chrome';
const KEYWORDS = ['skibidi', 'minecraft', 'fortnite', 'roblox'];

/* ---------------- fixture ---------------- */
function fixtureHtml() {
  const cards = [];
  for (let i = 0; i < CARDS; i++) {
    const kw = i % 10 === 3 ? KEYWORDS[i % KEYWORDS.length] : '';
    const title = `calm piano lofi video number ${i} relaxing study music ${kw}`.trim();
    cards.push(`<ytm-video-with-context-renderer><a href="/watch?v=v${i}"><h3>${title}</h3></a>` +
      `<ytm-badge-and-byline-renderer><span>Channel ${i % 40}</span><span>${i * 37} views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>`);
  }
  return cards.join('');
}

const OBSERVER = `
<script>
window.__ytfObs = { hidden: [], mut: [], lt: [], tFilter: 0 };
(function () {
  var o = new MutationObserver(function (muts) {
    for (var i = 0; i < muts.length; i++) {
      var m = muts[i];
      if (m.type === 'attributes' && m.attributeName === 'class' && m.target && m.target.classList && m.target.classList.contains('ytf-keyword-hidden')) {
        window.__ytfObs.hidden.push(performance.now());
      }
    }
  });
  o.observe(document.documentElement, { subtree: true, attributes: true, attributeFilter: ['class'], attributeOldValue: true });
  try {
    new PerformanceObserver(function (l) { var e = l.getEntries(); for (var i = 0; i < e.length; i++) window.__ytfObs.lt.push([Math.round(e[i].startTime), +e[i].duration.toFixed(1)]); }).observe({ entryTypes: ['longtask'] });
  } catch (_) {}
})();
</script>`;

function injectionSource() {
  const js = readFileSync(path.join(ROOT, 'app/src/main/assets/injection.js'), 'utf8');
  const sels = JSON.parse(readFileSync(path.join(ROOT, 'filters/filters.json'), 'utf8')).selectors;
  const cfg = {
    hideHome: false, hideSidebar: false, hideRecommended: false, hideChat: false, hidePlaylist: false,
    hideFundraiser: false, hideEndscreen: false, hideEndcards: false, hideShorts: true, hideComments: false,
    hideMixes: false, hideMerch: false, hideVideoInfo: false, hideHeader: false, hideNotifications: false,
    hideInapt: false, hideExplore: false, hideMoreFromYouTube: false, hideSubscriptions: false,
    hideInaptShelves: false, hideActionBar: false, hideChannelBar: false, hideDescription: false,
    hideCommentAvatars: false, redirectHomeToSubs: false, disableAutoplay: false, disableAnnotations: false,
    filterComments: false, showOnChannels: true,
    keywords: KEYWORDS, hideChannels: [], showKeywords: [], showChannels: []
  };
  const out = js.replace('__YTF_SELECTORS__', JSON.stringify(sels)).replace('__YTF_CONFIG__', JSON.stringify(cfg));
  if (out === js) throw new Error('injection.js placeholders not found: the bench would measure an unfiltered page');
  return out;
}

/* ---------------- CDP ---------------- */
class CDP {
  constructor(ws) {
    this.ws = ws; this.id = 0; this.pend = new Map(); this.events = [];
    ws.addEventListener('message', (ev) => {
      const m = JSON.parse(ev.data);
      if (m.id && this.pend.has(m.id)) {
        const {res, rej} = this.pend.get(m.id); this.pend.delete(m.id);
        m.error ? rej(new Error(m.method + ' ' + JSON.stringify(m.error))) : res(m.result);
      } else if (m.method) this.events.push(m);
    });
  }
  send(method, params = {}, sessionId) {
    const id = ++this.id;
    const p = new Promise((res, rej) => this.pend.set(id, {res, rej}));
    const msg = {id, method, params}; if (sessionId) msg.sessionId = sessionId;
    this.ws.send(JSON.stringify(msg));
    return p;
  }
}

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

/* How long Chrome gets to publish its DevTools endpoint. Bounded on purpose: a bench that waits forever hangs the job
   instead of failing it, and a skip would hide a runner that cannot start Chrome at all. */
const CDP_START_MS = +(process.env.YTF_CDP_START_MS || 30000);

/* The port Chrome actually listens on, read from <user-data-dir>/DevToolsActivePort (line 1). Chrome writes that file
   after it binds, so it is the only race-free source: a port picked here (bind :0, close, hand it over) can be taken by
   anything in between, and Chrome then dies with "bind() failed: Address already in use" while this side waits on a
   port nobody is listening on. 0 = the file is not there yet or does not parse. */
function devToolsPort(dir) {
  try {
    const port = parseInt(readFileSync(path.join(dir, 'DevToolsActivePort'), 'utf8').split('\n')[0], 10);
    return port > 0 && port < 65536 ? port : 0;
  } catch (_) { return 0; }
}

/* Whether something accepts a TCP connection on the port. Separates "no port yet" from "a port that nothing listens on",
   which is what the timeout message has to tell apart. */
function tcpAnswers(port) {
  return new Promise((res) => {
    const s = net.connect({port, host: '127.0.0.1'});
    const done = (v) => { try { s.destroy(); } catch (_) {} res(v); };
    s.setTimeout(1000, () => done(false));
    s.once('connect', () => done(true));
    s.once('error', () => done(false));
  });
}

async function withChrome(fn) {
  const dir = mkdtempSync(path.join(tmpdir(), 'ytf-perf-'));
  const proc = spawn(CHROME, [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage', '--no-first-run',
    '--disable-extensions', '--disable-background-networking', '--mute-audio',
    /* 0: Chrome picks the port and writes it to DevToolsActivePort, which is what we read below */
    '--user-data-dir=' + dir, '--remote-debugging-port=0', 'about:blank'
  ], {stdio: ['ignore', 'ignore', 'pipe']});
  let err = '';
  proc.stderr.on('data', (d) => { err += d; if (err.length > 65536) err = err.slice(-65536); });
  /* a missing binary emits 'error' and never 'exit': without this the run dies on an unhandled event instead of saying which path was not found */
  let spawnError = null;
  proc.once('error', (e) => { spawnError = e; });
  const started = Date.now();
  const stderrTail = () => err.trim() ? err.trim().split('\n').slice(-12).join('\n') : '(Chrome wrote nothing to stderr)';
  const gone = () => proc.exitCode !== null || proc.signalCode !== null;
  const how = () => spawnError ? `cannot run Chrome (${CHROME}): ${spawnError.code || spawnError.message}`
    : gone() ? `Chrome ${proc.signalCode ? 'was killed by signal ' + proc.signalCode : 'exited with code ' + proc.exitCode}`
    : 'Chrome is still running';
  let port = 0, ver = null, sawPortFile = false, sawTcp = false;
  try {
    while (Date.now() - started < CDP_START_MS) {
      if (spawnError) break;
      if (gone()) break;
      if (!port) { port = devToolsPort(dir); if (port) sawPortFile = true; }
      if (port) {
        if (!sawTcp) sawTcp = await tcpAnswers(port);
        if (sawTcp) {
          try {
            const r = await fetch(`http://127.0.0.1:${port}/json/version`, {signal: AbortSignal.timeout(2000)});
            if (r.ok) { ver = await r.json(); break; }
          } catch (_) {}
        }
      }
      await sleep(100);
    }
    if (!ver) {
      const waited = ((Date.now() - started) / 1000).toFixed(1);
      const why = spawnError || gone() ? how()
        : !sawPortFile ? `${how()}, and it never wrote DevToolsActivePort in ${waited}s (${path.join(dir, 'DevToolsActivePort')})`
        : !sawTcp ? `${how()}; DevToolsActivePort named port ${port}, but nothing accepted a TCP connection on 127.0.0.1:${port} in ${waited}s`
        : `${how()}; DevToolsActivePort named port ${port} and it accepts TCP, but /json/version did not answer in ${waited}s`;
      throw new Error(`CDP endpoint did not come up: ${why}\n--- Chrome stderr (last lines) ---\n${stderrTail()}`);
    }
    const ws = new WebSocket(ver.webSocketDebuggerUrl);
    await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });
    const cdp = new CDP(ws);
    try { return await fn(cdp, ver); } finally { try { ws.close(); } catch (_) {} }
  } finally {
    proc.kill('SIGKILL');
  }
}

const stats = (arr) => {
  if (!arr.length) return {n: 0, p50: 0, p95: 0, max: 0};
  const a = [...arr].sort((x, y) => x - y);
  const q = (p) => a[Math.min(a.length - 1, Math.max(0, Math.ceil(p * a.length) - 1))];
  return {n: a.length, p50: +q(0.5).toFixed(2), p95: +q(0.95).toFixed(2), max: +a[a.length - 1].toFixed(2)};
};

async function oneRep(cdp, page, url) {
  const S = (m, p) => cdp.send(m, p, page);
  await S('Page.enable');
  await S('Performance.enable');
  await S('Page.navigate', {url});
  await sleep(1200);
  const ev = async (expr) => {
    const r = await S('Runtime.evaluate', {expression: expr, returnByValue: true, awaitPromise: true});
    if (r.exceptionDetails) throw new Error('page threw: ' + JSON.stringify(r.exceptionDetails).slice(0, 300));
    return r.result.value;
  };
  if (!await ev('!!window.__ytfObs')) throw new Error('observer absent: the fixture did not run');
  const cold = await ev('JSON.stringify({hidden: __ytfObs.hidden, tFilter: __ytfObs.tFilter, lt: __ytfObs.lt, cards: document.querySelectorAll("ytm-video-with-context-renderer").length, blocked: document.querySelectorAll(".ytf-keyword-hidden").length})').then(JSON.parse);
  const heap0 = await S('Performance.getMetrics').then((r) => r.metrics.find((m) => m.name === 'JSHeapUsedSize').value);

  /* churn: 50 title mutations/s, the shape of a live feed. Every mutation leaves a timestamp; a hide that follows it
     gives the latency the user can see (last mutation of a round -> the card is gone). */
  const churn = await ev(`(async () => {
    __ytfObs.hidden.length = 0; __ytfObs.mut.length = 0; __ytfObs.lt.length = 0;
    const cards = [...document.querySelectorAll('ytm-video-with-context-renderer h3')];
    for (let sec = 0; sec < ${CHURN_SECS}; sec++) {
      for (let i = 0; i < 50; i++) { const k = sec * 50 + i; cards[k % cards.length].textContent = 'calm piano lofi video number ' + (k % 500) + ' relaxing study minecraft'; }
      __ytfObs.mut.push(performance.now());
      await new Promise((r) => setTimeout(r, 1000));
    }
    return JSON.stringify({hidden: __ytfObs.hidden, mut: __ytfObs.mut, lt: __ytfObs.lt});
  })()`).then(JSON.parse);

  /* scroll: 2000 more cards in 10 batches, the shape of infinite scroll */
  const scroll = await ev(`(async () => {
    __ytfObs.hidden.length = 0; __ytfObs.mut.length = 0; __ytfObs.lt.length = 0;
    const box = document.getElementById('feed');
    for (let b = 0; b < 10; b++) {
      const frag = document.createDocumentFragment();
      for (let i = 0; i < 200; i++) {
        const el = document.createElement('ytm-video-with-context-renderer');
        const a = document.createElement('a'); a.href = '/watch?v=x' + (b * 200 + i);
        const h = document.createElement('h3'); h.textContent = 'extra feed video ' + (b * 200 + i) + (i % 10 === 3 ? ' minecraft' : '');
        a.appendChild(h); el.appendChild(a); frag.appendChild(el);
      }
      __ytfObs.mut.push(performance.now());
      box.appendChild(frag);
      await new Promise((r) => setTimeout(r, 250));
    }
    return JSON.stringify({hidden: __ytfObs.hidden, mut: __ytfObs.mut, lt: __ytfObs.lt, dom: document.getElementsByTagName('*').length, blocked: document.querySelectorAll('.ytf-keyword-hidden').length});
  })()`).then(JSON.parse);

  const heap1 = await S('Performance.getMetrics').then((r) => r.metrics.find((m) => m.name === 'JSHeapUsedSize').value);
  const dom = await S('Memory.getDOMCounters').catch(() => ({nodes: 0, jsEventListeners: 0}));

  /* latency of a hide = time since the most recent mutation that could have caused it */
  const latencies = (obs) => {
    const out = [];
    for (const h of obs.hidden) {
      let m = -Infinity;
      for (const t of obs.mut) if (t <= h && t > m) m = t;
      if (m > -Infinity) out.push(h - m);
    }
    return out;
  };
  const churnLat = latencies(churn), scrollLat = latencies(scroll);
  const allLat = [...churnLat, ...scrollLat];
  const ltAll = [...churn.lt, ...scroll.lt];
  const coldLast = cold.hidden.length ? cold.hidden[cold.hidden.length - 1] - cold.tFilter : 0;
  if (process.env.YTF_DEBUG) console.log('DBG tFilter=' + cold.tFilter.toFixed(1) + ' first=' + (cold.hidden[0]||0).toFixed(1) + ' last=' + (cold.hidden[cold.hidden.length-1]||0).toFixed(1) + ' n=' + cold.hidden.length);
  return {
    cold_sweep_ms: +coldLast.toFixed(2), cold_hidden: cold.blocked, cold_cards: cold.cards,
    churn_hides: churn.hidden.length, churn_mutations: churn.mut.length,
    hide_p50_ms: stats(churnLat).p50, hide_p95_ms: stats(churnLat).p95,
    scroll_hides: scroll.hidden.length, scroll_p95_ms: stats(scrollLat).p95,
    hide_latency_p50_ms: stats(allLat).p50, hide_latency_p95_ms: stats(allLat).p95, hide_latency_max_ms: stats(allLat).max,
    longtask_count: ltAll.length, longtask_max_ms: ltAll.length ? Math.max(...ltAll.map((x) => x[1])) : 0,
    dom_nodes: dom.nodes, js_listeners: dom.jsEventListeners,
    heap_start_mb: +(heap0 / 1048576).toFixed(2), heap_end_mb: +(heap1 / 1048576).toFixed(2),
    heap_growth_mb: +((heap1 - heap0) / 1048576).toFixed(2)
  };
}

const median = (xs) => { const a = [...xs].sort((x, y) => x - y); return a.length ? a[Math.floor(a.length / 2)] : 0; };

(async () => {
  const html = `<!doctype html><html lang="en"><head><meta charset="utf-8"><title>ytf perf fixture</title>${OBSERVER}</head>
<body><div id="feed">${fixtureHtml()}</div>
<script>window.__ytfObs.tFilter = performance.now();</script>
<script id="ytf-js">${injectionSource()}</script></body></html>`;
  const file = path.join(mkdtempSync(path.join(tmpdir(), 'ytf-perf-fixture-')), 'feed.html');
  writeFileSync(file, html);
  const url = 'file://' + file;

  const reps = [];
  await withChrome(async (cdp, ver) => {
    for (let r = 0; r < REPS; r++) {
      const {targetId} = await cdp.send('Target.createTarget', {url: 'about:blank'});
      const {sessionId} = await cdp.send('Target.attachToTarget', {targetId, flatten: true});
      try { reps.push(await oneRep(cdp, sessionId, url)); }
      finally { await cdp.send('Target.closeTarget', {targetId}).catch(() => {}); }
      await sleep(300);
    }
    reps.forEach((x) => { x.chrome = ver.Browser; });
  });

  const keys = Object.keys(reps[0]).filter((k) => typeof reps[0][k] === 'number');
  const metrics = {};
  for (const k of keys) metrics[k] = +median(reps.map((r) => r[k])).toFixed(2);
  const out = {backend: 'host-chrome', when: new Date().toISOString(), chrome: reps[0].chrome, config: {cards: CARDS, churn_secs: CHURN_SECS, reps: REPS, keywords: KEYWORDS}, metrics, reps};
  if (OUT) writeFileSync(OUT, JSON.stringify(out, null, 1));
  const line = ['cold_sweep_ms', 'hide_latency_p50_ms', 'hide_latency_p95_ms', 'longtask_count', 'longtask_max_ms', 'dom_nodes', 'heap_growth_mb']
    .map((k) => `${k}=${metrics[k]}`).join(' ');
  console.log('HOST ' + line);
  console.log(JSON.stringify(out.metrics));
})().catch((e) => { console.error('FAIL host-bench: ' + e.message); process.exit(1); });
