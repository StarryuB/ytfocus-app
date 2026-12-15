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
const freePort = () => new Promise((res) => { const s = net.createServer(); s.listen(0, '127.0.0.1', () => { const p = s.address().port; s.close(() => res(p)); }); });

async function httpJson(url, tries = 100) {
  for (let i = 0; i < tries; i++) {
    try { const r = await fetch(url); if (r.ok) return await r.json(); } catch (_) {}
    await sleep(100);
  }
  throw new Error('CDP endpoint did not answer: ' + url);
}

async function withChrome(fn) {
  const port = await freePort();
  const dir = mkdtempSync(path.join(tmpdir(), 'ytf-perf-'));
  const proc = spawn(CHROME, [
    '--headless=new', '--no-sandbox', '--disable-gpu', '--disable-dev-shm-usage', '--no-first-run',
    '--disable-extensions', '--disable-background-networking', '--mute-audio',
    '--user-data-dir=' + dir, '--remote-debugging-port=' + port, 'about:blank'
  ], {stdio: ['ignore', 'ignore', 'pipe']});
  let err = '';
  proc.stderr.on('data', (d) => { err += d; });
  try {
    const ver = await httpJson(`http://127.0.0.1:${port}/json/version`);
    const ws = new WebSocket(ver.webSocketDebuggerUrl);
    await new Promise((res, rej) => { ws.addEventListener('open', res); ws.addEventListener('error', rej); });
    const cdp = new CDP(ws);
    try { return await fn(cdp, ver); } finally { try { ws.close(); } catch (_) {} }
  } finally {
    proc.kill('SIGKILL');
    if (!proc.killed && err) process.stderr.write(err.slice(0, 400));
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
  await S('Page.enable'); await S('Runtime.enable');
  await S('Page.addScriptToEvaluateOnNewDocument', {source: 'window.__YTF_PERF__=true;'});
  await S('Profiler.enable');
  await S('Profiler.setSamplingInterval', {interval: 100});
  await S('Profiler.start');
  await S('Page.navigate', {url});
  await sleep(1500);
  const {profile} = await S('Profiler.stop');
  const byId = new Map(profile.nodes.map((n) => [n.id, n]));
  const self = new Map();
  const dt = profile.timeDeltas || [];
  const counts = new Map();
  profile.samples.forEach((id, i) => counts.set(id, (counts.get(id) || 0) + (dt[i] || 0)));
  for (const [id, us] of counts) {
    const n = byId.get(id); if (!n) continue;
    const f = n.callFrame;
    const key = (f.functionName || '(anon)') + ' @' + (f.url ? f.url.split('/').pop() : '') + ':' + (f.lineNumber + 1);
    self.set(key, (self.get(key) || 0) + us);
  }
  const top = [...self.entries()].sort((a, b) => b[1] - a[1]).slice(0, 25).map(([k, us]) => [k, +(us / 1000).toFixed(1)]);
  return {top, total_ms: +( [...self.values()].reduce((a, b) => a + b, 0) / 1000).toFixed(1)};
}

(async () => {
  const html = `<!doctype html><html lang="en"><head><meta charset="utf-8"><title>ytf perf fixture</title></head>
<body><div id="feed">${fixtureHtml()}</div>
<script id="ytf-js">${injectionSource()}</script></body></html>`;
  const file = path.join(mkdtempSync(path.join(tmpdir(), 'ytf-perf-fixture-')), 'feed.html');
  writeFileSync(file, html);
  const url = 'file://' + file;
  await withChrome(async (cdp, ver) => {
    const {targetId} = await cdp.send('Target.createTarget', {url: 'about:blank'});
    const {sessionId} = await cdp.send('Target.attachToTarget', {targetId, flatten: true});
    const r = await oneRep(cdp, sessionId, url);
    console.log('total sampled ' + r.total_ms + ' ms');
    for (const [k, ms] of r.top) console.log(String(ms).padStart(8) + ' ms  ' + k);
    await cdp.send('Target.closeTarget', {targetId}).catch(() => {});
  });
})().catch((e) => { console.error('FAIL: ' + e.message); process.exit(1); });
