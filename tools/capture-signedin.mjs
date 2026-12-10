#!/usr/bin/env node
// Capture a SIGNED-IN ytInitialData (Home, Subscriptions, Shorts) from a Chromium-based browser over DevTools, strip identity, save as fixtures.
// Needs a browser that is ALREADY signed in to a test account and reachable at --cdp (see tools/capture-home.md). Run by a person or a rig that owns such an account.
// It reads page data only: no cookies, no storage, no account pages. It refuses to save from a signed-out page.
// Usage: node tools/capture-signedin.mjs --cdp http://127.0.0.1:9222 [--out tests/fixtures/real-signedin] [--pages home,subs,shorts] [--name Account Name ...]
import { writeFileSync, mkdirSync } from 'node:fs';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const { sanitize } = require('./capture-sanitize.js');
const argv = process.argv.slice(2);
const opt = (k, d) => { const i = argv.indexOf(k); return i >= 0 && argv[i + 1] ? argv[i + 1] : d; };
const CDP = opt('--cdp', 'http://127.0.0.1:9222');
const OUT = opt('--out', new URL('../tests/fixtures/real-signedin/', import.meta.url).pathname);
const WANT = opt('--pages', 'home,subs,shorts').split(',');
const EXTRA_NAMES = argv.flatMap((a, i) => argv[i - 1] === '--name' ? [a] : []);
const PAGES = { home: 'https://m.youtube.com/', subs: 'https://m.youtube.com/feed/subscriptions', shorts: 'https://m.youtube.com/shorts' };
const sleep = ms => new Promise(r => setTimeout(r, ms));
const fail = (m, code = 1) => { console.error('capture-signedin: ' + m); process.exit(code); };

async function newTab() {
  const r = await fetch(CDP + '/json/new?about:blank', { method: 'PUT' });
  if (!r.ok) fail('cannot open a tab at ' + CDP + ' (is the browser running and forwarded?)', 2);
  return r.json();
}
function connect(tab) {
  const ws = new WebSocket(tab.webSocketDebuggerUrl); let id = 0; const pend = new Map();
  ws.onmessage = m => { const d = JSON.parse(m.data); if (d.id && pend.has(d.id)) { pend.get(d.id)(d); pend.delete(d.id); } };
  const ready = new Promise((res, rej) => { ws.onopen = res; ws.onerror = () => rej(new Error('ws error')); });
  const send = (method, params = {}) => new Promise(r => { const i = ++id; pend.set(i, r); ws.send(JSON.stringify({ id: i, method, params })); });
  return { ready, send, close: () => ws.close() };
}
async function evalIn(c, expr) {
  const r = await c.send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true });
  if (r.error || r.result?.exceptionDetails) return { err: JSON.stringify(r.error || r.result.exceptionDetails).slice(0, 200) };
  return { v: r.result.result.value };
}

const tab = await newTab();
const c = connect(tab);
await c.ready;
let saved = 0;
try {
  await c.send('Page.enable');
  mkdirSync(OUT, { recursive: true });
  for (const name of WANT) {
    const url = PAGES[name]; if (!url) fail('unknown page ' + name);
    await c.send('Page.navigate', { url });
    let got = null;
    for (let i = 0; i < 30 && !got; i++) {   // up to ~30 s for the page data
      await sleep(1000);
      const r = await evalIn(c, `JSON.stringify({ li: !!(window.ytcfg && ytcfg.get && ytcfg.get('LOGGED_IN')), d: window.ytInitialData || null, reel: window.ytInitialReelWatchSequenceResponse || null, href: location.pathname })`);
      if (r.v) { const o = JSON.parse(r.v); if (o.d || o.reel) got = o; }
    }
    if (!got) fail(name + ': no ytInitialData within 30 s', 3);
    if (!got.li) fail(name + ': the browser is NOT signed in (ytcfg LOGGED_IN is false). Nothing saved. Sign in to the test account in that browser first.', 4);
    const data = sanitize({ page: name, path: got.href, ytInitialData: got.d, ytInitialReelWatchSequenceResponse: got.reel }, EXTRA_NAMES);
    const file = OUT + (OUT.endsWith('/') ? '' : '/') + name + '.json';
    writeFileSync(file, JSON.stringify(data));
    saved++; console.log('saved ' + file + ' (' + JSON.stringify(data).length + ' bytes)');
  }
} finally {
  c.close();
  try { await fetch(CDP + '/json/close/' + tab.id); } catch {}
}
console.log('ran ' + saved + ' captures');
process.exit(saved === 0 ? 1 : 0);
