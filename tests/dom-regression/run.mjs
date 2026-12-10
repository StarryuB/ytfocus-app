// YTFocus DOM regression harness: drives Cromite on the Android VM via CDP,
// loads real m.youtube.com pages, counts every selector the app depends on,
// screenshots each page, diffs against baseline.
// Usage: node run.mjs [--write-baseline] [--assets DIR] [--cdp http://127.0.0.1:9222]
import { readFileSync, writeFileSync, mkdirSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { buildManifest } from './manifest.mjs';

const args = process.argv.slice(2);
const flag = n => args.includes(n);
const opt = (n, d) => { const i = args.indexOf(n); return i >= 0 ? args[i + 1] : d; };
const CDP = opt('--cdp', 'http://127.0.0.1:9222');
const ASSETS = opt('--assets', new URL('../../app/src/main/assets/', import.meta.url).pathname);
const OUTDIR = opt('--out', new URL('./results/', import.meta.url).pathname);
mkdirSync(OUTDIR, { recursive: true });

const PAGES = [
  { name: 'home', url: 'https://m.youtube.com/' },
  { name: 'search', url: 'https://m.youtube.com/results?search_query=lofi%20beats' },
  { name: 'watch', url: 'https://m.youtube.com/watch?v=aqz-KE-bpKQ' },
  { name: 'channel', url: 'https://m.youtube.com/@BlenderOfficial' },
  { name: 'channel-shorts', url: 'https://m.youtube.com/@BlenderOfficial/shorts' },
  { name: 'shorts', url: 'DYNAMIC' },
  { name: 'subscriptions', url: 'https://m.youtube.com/feed/subscriptions' },
];

setTimeout(() => { console.error('WATCHDOG: run exceeded 10 min'); process.exit(2); }, 600000);
const manifest = buildManifest(ASSETS);
const ONLY = opt('--only', null) ? opt('--only', '').split(',') : null;
const probeSrc = readFileSync(new URL('./probe.js', import.meta.url), 'utf8')
  .replace(/^[\s\S]*?function ytfProbe/, 'function ytfProbe'); // keep only the function
const probeCall = `(function(){${probeSrc};return ytfProbe(${JSON.stringify(manifest)});})()`;

// ---------- minimal CDP client ----------
let msgId = 0;
const pending = new Map();
const listeners = [];
let ws;
function send(method, params = {}, sid = sessionId) {
  return new Promise((resolve, reject) => {
    const id = ++msgId;
    pending.set(id, { resolve, reject });
    const m = { id, method, params };
    if (sid) m.sessionId = sid;
    ws.send(JSON.stringify(m));
  });
}
function onEvent(fn) { listeners.push(fn); return () => { const i = listeners.indexOf(fn); if (i >= 0) listeners.splice(i, 1); }; }
const sleep = ms => new Promise(r => setTimeout(r, ms));
function cap(p, ms, label) {
  return Promise.race([p, sleep(ms).then(() => { throw new Error('timeout ' + label + ' ' + ms + 'ms'); })]);
}

let sessionId = null;
let browserTargetId = null;

async function getTarget() {
  // Android Cromite refuses /json/new; use the browser-level WS + Target domain.
  // Always a fresh dedicated tab; never hijack another agent's tab.
  const v = await (await fetch(CDP + '/json/version')).json();
  return v.webSocketDebuggerUrl;
}

async function closeTarget() {
  try { if (browserTargetId) await send('Target.closeTarget', { targetId: browserTargetId }, null); } catch {}
}

async function navigate(url, waitMs = 20000) {
  let loaded = false;
  const off = onEvent(ev => { if (ev.method === 'Page.loadEventFired') loaded = true; });
  await send('Page.navigate', { url });
  const t0 = Date.now();
  while (!loaded && Date.now() - t0 < waitMs) await sleep(250);
  off();
  // settle: poll until card count stable or timeout
  let last = -1, stable = 0;
  for (let i = 0; i < 14; i++) {
    await sleep(1000);
    const r = await send('Runtime.evaluate', { expression: 'document.querySelectorAll("ytm-video-with-context-renderer,ytm-rich-item-renderer,ytm-shorts-lockup-view-model,ytd-video-renderer,ytm-lockup-view-model").length', returnByValue: true });
    const n = r.result && r.result.value || 0;
    if (n === last) { if (++stable >= 2) break; } else { stable = 0; last = n; }
  }
}

const CONSENT_JS = `(function(){
  const btns = [...document.querySelectorAll('button, [role="button"]')];
  const b = btns.find(x => /accept all|accept cookies/i.test(x.textContent || ''));
  if (b) { b.click(); return 'clicked'; }
  return document.querySelector('form[action*="consent"]') ? 'consent-no-button' : 'none';
})()`;

async function handleConsent() {
  for (let i = 0; i < 3; i++) {
    let r = 'none';
    try { r = await cap(evaluate(CONSENT_JS), 8000, 'consent'); } catch {}
    if (r === 'clicked') { await sleep(4000); return true; }
    if (r === 'none') return false;
    await sleep(1500);
  }
  return false;
}

async function evaluate(expr) {
  const r = await send('Runtime.evaluate', { expression: expr, returnByValue: true, awaitPromise: true });
  if (r.exceptionDetails) throw new Error('page eval failed: ' + JSON.stringify(r.exceptionDetails).slice(0, 200));
  return r.result.value;
}

async function main() {
  ws = new WebSocket(await getTarget());
  await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; });
  ws.onmessage = ev => {
    const m = JSON.parse(ev.data);
    if (m.id && pending.has(m.id)) { pending.get(m.id).resolve(m.result); pending.delete(m.id); }
    else if (m.method) listeners.forEach(f => f(m));
  };
  async function openPageTarget(blockMedia) {
    const t = await send('Target.createTarget', { url: 'about:blank' }, null);
    browserTargetId = t.targetId;
    const a = await send('Target.attachToTarget', { targetId: browserTargetId, flatten: true }, null);
    sessionId = a.sessionId;
    await send('Page.enable');
    await send('Runtime.enable');
    // DOM-only probing: keep media and stats beacons out so watch pages stay light.
    // Exception: the shorts player only builds its overlay when media can load.
    await send('Network.enable');
    const blocked = ['*://*.youtube.com/api/stats/*', '*://*.doubleclick.net/*', '*://*.googlesyndication.com/*'];
    if (blockMedia !== false) blocked.push('*://*.googlevideo.com/*', '*.googlevideo.com/*');
    await send('Network.setBlockedURLs', { urls: blocked });
    if (!flag('--no-mobile')) {
    await send('Emulation.setUserAgentOverride', {
      userAgent: 'Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/153.0.0.0 Mobile Safari/537.36',
      userAgentMetadata: { platform: 'Android', platformVersion: '14', mobile: true, model: 'Pixel 8', architecture: 'arm', bitness: '64', fullVersion: '153.0.0.0', brands: [{ brand: 'Chromium', version: '153' }, { brand: 'Google Chrome', version: '153' }] }
    });
    await send('Emulation.setDeviceMetricsOverride', { width: 412, height: 900, deviceScaleFactor: 2.625, mobile: true });
      await send('Emulation.setTouchEmulationEnabled', { enabled: true, maxTouchPoints: 5 });
    }
  }

  const run = { ts: new Date().toISOString(), cdp: CDP, pages: {} };
  const fixtureMeta = {};
  let dynamicShorts = null;

  let metaShorts = null;
  try { metaShorts = JSON.parse(readFileSync(new URL('./fixtures/fixture-meta.json', import.meta.url), 'utf8')).shorts; } catch {}
  for (const pageDef of PAGES) {
    const p = { ...pageDef };
    if (ONLY && !ONLY.includes(p.name)) continue;
    if (p.url === 'DYNAMIC') {
      const dyn = dynamicShorts || (metaShorts && metaShorts.url);
      if (!dyn) { run.pages[p.name] = { skipped: 'no shorts link found' }; continue; }
      p.url = dyn;
    }
    const rec = { url: p.url };
    run.pages[p.name] = rec;
    for (let attempt = 1; attempt <= 2; attempt++) {
    try {
      await openPageTarget(p.name !== 'shorts');
      console.log('[' + p.name + '] navigating ' + p.url + (attempt > 1 ? ' (retry)' : ''));
      await cap(navigate(p.url), 45000, 'navigate');
      if (await handleConsent()) { await cap(navigate(p.url), 45000, 'navigate-after-consent'); }
      if (p.name === 'shorts') {
        for (let i = 0; i < 15; i++) {
          const n = await cap(evaluate(`document.querySelectorAll('ytm-reel-player-overlay-renderer, yt-reel-player-overlay-view-model').length`), 8000, 'shorts-wait').catch(() => 0);
          if (n > 0) break;
          await sleep(1000);
        }
      }
      console.log('[' + p.name + '] probing');
      const data = await cap(evaluate(probeCall), 20000, 'probe');
      rec.probe = data;
      if (p.name === 'channel-shorts') {
        dynamicShorts = await cap(evaluate(`(document.querySelector('a[href^="/shorts/"]')||{}).href || null`), 10000, 'shorts-link');
      }
      if (flag('--save-fixtures')) {
        try {
          const html = await cap(evaluate('document.documentElement.outerHTML'), 20000, 'fixture');
          const { gzipSync } = await import('node:zlib');
          mkdirSync(new URL('./fixtures/', import.meta.url).pathname, { recursive: true });
          writeFileSync(new URL('./fixtures/' + p.name + '.html.gz', import.meta.url).pathname, gzipSync(Buffer.from(html, 'utf8')));
          rec.fixture = p.name + '.html.gz';
          const m = { url: data.url, title: data.title };
          if (p.name === 'watch') {
            m.channel = await cap(evaluate(`(document.querySelector('yt-channel-bar-header-view-model')||{}).getAttribute ? document.querySelector('yt-channel-bar-header-view-model').getAttribute('aria-label') : null`), 8000, 'meta').catch(() => null);
          }
          if (p.name === 'shorts') {
            m.channel = await cap(evaluate(`((document.querySelector("yt-reel-channel-bar-view-model a[href^='/@'], ytm-reel-player-overlay-renderer a[href^='/@']")||{}).getAttribute||(()=>null)).call(document.querySelector("yt-reel-channel-bar-view-model a[href^='/@'], ytm-reel-player-overlay-renderer a[href^='/@']")||{}, 'href')`), 8000, 'meta').catch(() => null);
            if (m.channel) m.channel = m.channel.replace(/^\/@/, '');
          }
          fixtureMeta[p.name] = m;
        } catch (fe) { rec.fixtureError = String(fe).slice(0, 120); }
      }
      try {
        const shot = await cap(send('Page.captureScreenshot', { format: 'png' }), 15000, 'screenshot');
        const file = `${p.name}.png`;
        writeFileSync(OUTDIR + file, Buffer.from(shot.data, 'base64'));
        rec.screenshot = file;
      } catch (se) { rec.screenshotError = String(se).slice(0, 120); }
      rec.ok = true;
      break;
    } catch (e) {
      rec.ok = false; rec.error = String(e).slice(0, 300);
      await closeTarget(); sessionId = null;
      if (attempt < 2) { console.log('[' + p.name + '] attempt failed: ' + rec.error + ' - retrying'); continue; }
    }
    }
    console.log(`[${p.name}] ok=${rec.ok} cards=${rec.probe ? rec.probe.cards : '-'} title=${rec.probe ? JSON.stringify(rec.probe.title).slice(0, 60) : '-'}`);
    await closeTarget();
    sessionId = null;
  }

  writeFileSync(OUTDIR + 'latest.json', JSON.stringify(run, null, 1));
  if (flag('--save-fixtures')) {
    writeFileSync(new URL('./fixtures/fixture-meta.json', import.meta.url).pathname, JSON.stringify(fixtureMeta, null, 1));
  }

  // ---------- diff vs baseline ----------
  const baselinePath = new URL('./baseline.json', import.meta.url).pathname;
  if (flag('--write-baseline')) {
    const bad = Object.entries(run.pages).filter(([, r]) => !r.probe && !r.skipped);
    if (bad.length && !flag('--force')) {
      console.log('BASELINE REFUSED: pages without probe: ' + bad.map(([n]) => n).join(', ') + ' (use --force to override)');
      ws.close();
      process.exit(2);
    }
    writeFileSync(baselinePath, JSON.stringify(run, null, 1));
    console.log('baseline written:', baselinePath);
    ws.close();
    process.exit(0);
  }
  let baseline;
  try { baseline = JSON.parse(readFileSync(baselinePath, 'utf8')); }
  catch { console.log('NO BASELINE - run with --write-baseline'); process.exit(2); }

  let broke = 0, fixed = 0, errs = 0;
  const changes = [];
  for (const [page, rec] of Object.entries(run.pages)) {
    if (!rec.probe) continue;
    const base = baseline.pages[page] && baseline.pages[page].probe;
    if (!base) continue;
    const baseById = Object.fromEntries(base.results.map(r => [r.id, r]));
    for (const r of rec.probe.results) {
      const b = baseById[r.id];
      if (r.err) { errs++; changes.push({ page, level: 'EVAL-ERR', ...r }); continue; }
      if (!b) continue;
      if (b.count > 0 && r.count === 0) { broke++; changes.push({ page, level: 'BROKE', sel: r.sel, group: r.group, was: b.count, now: 0 }); }
      else if (b.count === 0 && r.count > 0) { fixed++; changes.push({ page, level: 'NOW-MATCHES', sel: r.sel, group: r.group, was: 0, now: r.count }); }
    }
  }
  writeFileSync(OUTDIR + 'diff.json', JSON.stringify(changes, null, 1));
  console.log(`diff: ${broke} broke, ${fixed} now-matches, ${errs} eval-errors`);
  for (const c of changes.filter(c => c.level === 'BROKE')) console.log(' BROKE', c.page, c.group, c.sel, `(${c.was}->0)`);
  ws.close();
  process.exit(broke > 0 ? 1 : 0);
}

main().catch(e => { console.error('FATAL', e); process.exit(2); });
