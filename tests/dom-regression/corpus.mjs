// Capture real YouTube card titles + channels (EN and VI) for filter testing.
// Uses the same selectors injection.js uses, so the corpus measures what the app sees.
// Usage: node corpus.mjs [--cdp URL] [--assets DIR] [--out corpus/corpus.json]
import { writeFileSync, mkdirSync } from 'node:fs';
import { buildManifest } from './manifest.mjs';

const args = process.argv.slice(2);
const opt = (n, d) => { const i = args.indexOf(n); return i >= 0 ? args[i + 1] : d; };
const CDP = opt('--cdp', 'http://127.0.0.1:9223');
const ASSETS = opt('--assets', new URL('../../app/src/main/assets/', import.meta.url).pathname);
const OUT = opt('--out', new URL('./corpus/corpus.json', import.meta.url).pathname);

const manifest = buildManifest(ASSETS);
const conts = manifest.filter(e => e.group === 'js-containers').map(e => e.sel).join(',');
const titleSel = manifest.filter(e => e.group === 'js-title-sel').map(e => e.sel).join(',');
const chanSel = manifest.filter(e => e.group === 'js-channel-sel').map(e => e.sel).join(',');

const SOURCES = [
  { name: 'search-en-lofi', url: 'https://m.youtube.com/results?search_query=lofi%20beats' },
  { name: 'search-en-guitar', url: 'https://m.youtube.com/results?search_query=guitar%20lesson' },
  { name: 'search-en-cooking', url: 'https://m.youtube.com/results?search_query=cooking' },
  { name: 'search-vi-nhac-tre', url: 'https://m.youtube.com/results?search_query=nh%E1%BA%A1c%20tr%E1%BA%BB' },
  { name: 'search-vi-hai-kich', url: 'https://m.youtube.com/results?search_query=h%C3%A0i%20k%E1%BB%8Bch' },
  { name: 'search-vi-game-thu', url: 'https://m.youtube.com/results?search_query=game%20th%E1%BB%A7' },
  { name: 'watch-related', url: 'https://m.youtube.com/watch?v=aqz-KE-bpKQ' },
  { name: 'channel-videos', url: 'https://m.youtube.com/@BlenderOfficial/videos' },
  { name: 'channel-shorts', url: 'https://m.youtube.com/@BlenderOfficial/shorts' },
];

const sleep = ms => new Promise(r => setTimeout(r, ms));
let msgId = 0;
const pending = new Map();
let ws;
function send(method, params = {}, sid = null) {
  return new Promise((resolve) => {
    const id = ++msgId;
    pending.set(id, resolve);
    const m = { id, method, params };
    if (sid) m.sessionId = sid;
    ws.send(JSON.stringify(m));
  });
}
function cap(p, ms, label) {
  return Promise.race([p, sleep(ms).then(() => { throw new Error('timeout ' + label); })]);
}

async function main() {
  const v = await (await fetch(CDP + '/json/version')).json();
  ws = new WebSocket(v.webSocketDebuggerUrl);
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  ws.onmessage = ev => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) { pending.get(m.id)(m.result); pending.delete(m.id); }
  };

  const corpus = { ts: new Date().toISOString(), sources: {} };

  for (const s of SOURCES) {
    let sid = null, tid = null;
    try {
      const t = await send('Target.createTarget', { url: 'about:blank' });
      tid = t.targetId;
      const a = await send('Target.attachToTarget', { targetId: tid, flatten: true });
      sid = a.sessionId;
      await send('Page.enable', {}, sid);
      await send('Network.enable', {}, sid);
      await send('Network.setBlockedURLs', { urls: ['*://*.googlevideo.com/*', '*://*.youtube.com/api/stats/*', '*://*.doubleclick.net/*', '*://*.googlesyndication.com/*'] }, sid);
      await send('Emulation.setUserAgentOverride', { userAgent: 'Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/153.0.0.0 Mobile Safari/537.36' }, sid);
      await send('Emulation.setDeviceMetricsOverride', { width: 412, height: 900, deviceScaleFactor: 2.625, mobile: true }, sid);
      await send('Page.navigate', { url: s.url }, sid);
      await sleep(9000);
      const r = await cap(send('Runtime.evaluate', { expression: `(function(){
        const conts = ${JSON.stringify(conts)}.split(',');
        const titleSel = ${JSON.stringify(titleSel)};
        const chanSel = ${JSON.stringify(chanSel)};
        const out = [];
        for (const sel of conts) {
          for (const c of document.querySelectorAll(sel)) {
            const t = c.querySelector(titleSel);
            const ch = c.querySelector(chanSel);
            const title = t ? (t.getAttribute('aria-label') || t.textContent || '').trim() : '';
            const channel = ch ? (ch.textContent || '').trim() : '';
            const href = (c.querySelector('a[href]') || {}).href || '';
            if (title) out.push({ container: sel, title: title.slice(0, 200), channel: channel.slice(0, 100), href: href.slice(0, 120) });
          }
        }
        return out;
      })()`, returnByValue: true }, sid), 20000, 'extract');
      corpus.sources[s.name] = { url: s.url, cards: r.result.value };
      console.log(s.name, '->', r.result.value.length, 'cards');
    } catch (e) {
      corpus.sources[s.name] = { url: s.url, error: String(e).slice(0, 200) };
      console.log(s.name, 'ERROR', e.message);
    } finally {
      if (tid) await send('Target.closeTarget', { targetId: tid });
    }
  }

  mkdirSync(new URL('./corpus/', import.meta.url).pathname, { recursive: true });
  writeFileSync(OUT, JSON.stringify(corpus, null, 1));
  const total = Object.values(corpus.sources).reduce((n, s) => n + (s.cards ? s.cards.length : 0), 0);
  console.log('corpus written:', OUT, '-', total, 'cards total');
  ws.close();
  process.exit(0);
}

main().catch(e => { console.error('FATAL', e); process.exit(2); });
