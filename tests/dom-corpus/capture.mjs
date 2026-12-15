#!/usr/bin/env node
/* Capture real, hydrated m.youtube.com / music.youtube.com pages into the DOM corpus.
 *
 * Why a browser: the server HTML of every page type is a shell. Cards, the watch
 * metadata, comments and shelves are rendered by YouTube's own scripts from
 * ytInitialData. A curl capture therefore holds <ytm-app> and nothing to match a
 * selector against, which is why this harness drives a real Chromium over CDP and
 * reads document.documentElement after hydration.
 *
 * Output per page: a normalized serialization of the live DOM (see normalize()
 * below), gzipped, plus one manifest row. Normalization keeps every element,
 * attribute and text node that a CSS selector or the keyword matcher can see and
 * drops what only costs bytes: <script> bodies (ytInitialData), <style>, media
 * payloads, base64 image sources. Nothing that filtering depends on is removed.
 *
 * Run:
 *   node tests/dom-corpus/capture.mjs --out tests/dom-corpus/pages --state /tmp/dom-corpus-state.json --target 1100
 *   node tests/dom-corpus/capture.mjs --out ... --state ... --target 60 --concurrency 1 --dry   # plan only
 *
 * CHROME=/path/to/chrome overrides the browser. Resumable: pages already in the
 * state file are skipped, so an interrupted crawl continues where it stopped.
 */
import { writeFileSync, readFileSync, existsSync, mkdirSync, appendFileSync } from 'node:fs';
import { createHash } from 'node:crypto';
import { gzipSync } from 'node:zlib';
import { dirname, join } from 'node:path';
/* puppeteer-core is a dev dependency of the capture step only (never of the tests or
 * CI): resolve it from the environment when it is installed somewhere else. */
async function loadPuppeteer() {
  const cands = [process.env.PUPPETEER_CORE, 'puppeteer-core', '/tmp/cap/node_modules/puppeteer-core'].filter(Boolean);
  for (const c of cands) { try { const m = await import(c); return m.default || m; } catch (e) { /* next */ } }
  throw new Error('puppeteer-core not found: `npm i --no-save puppeteer-core`, or set PUPPETEER_CORE to its esm entry point');
}

const argv = process.argv.slice(2);
const arg = (n, d) => { const i = argv.indexOf('--' + n); return i >= 0 ? argv[i + 1] : d; };
const flag = n => argv.includes('--' + n);
const OUT = arg('out', 'tests/dom-corpus/pages');
const STATE = arg('state', '/tmp/dom-corpus-state.json');
const TARGET = +arg('target', 1000);
const CONC = +arg('concurrency', 2);
const RAW_EVERY = +arg('raw-every', 0);
const CHROME = process.env.CHROME || '/usr/bin/google-chrome';
const UA = 'Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/159.0.0.0 Mobile Safari/537.36';

/* ---------------- the URL plan ----------------
 * Breadth over page type x locale x content kind. Queries and topics are chosen to
 * hit the shapes the filter cares about: video results, channels, playlists, mixes,
 * Shorts shelves, live streams, long comment lists, music surfaces. */
const LOCALES = [
  { hl: 'en', gl: 'US' }, { hl: 'vi', gl: 'VN' }, { hl: 'ja', gl: 'JP' }, { hl: 'ko', gl: 'KR' },
  { hl: 'es', gl: 'MX' }, { hl: 'hi', gl: 'IN' }, { hl: 'pt', gl: 'BR' }, { hl: 'ar', gl: 'SA' },
];
const QUERIES = [
  'lofi beats', 'study music', 'gaming highlights', 'minecraft let\'s play', 'cooking recipe', 'street food',
  'news today', 'asmr', 'vlog', 'workout at home', 'football highlights', 'tech review', 'iphone 17 review',
  'python tutorial', 'javascript course', 'math lecture', 'physics explained', 'history documentary',
  'drawing timelapse', 'diy woodworking', 'car review', 'travel vlog japan', 'language learning', 'unboxing',
  'podcast episode', 'live news', 'piano cover', 'k-pop dance', 'nhạc lofi', 'học tiếng anh', 'nấu ăn',
  'jav hd', 'music video', 'shorts compilation', 'kids songs', 'cartoon', 'movie trailer', 'anime opening',
  'gym motivation', 'meditation', 'rain sounds', 'chess', 'stock market', 'crypto', 'fitness', 'makeup tutorial',
  'soccer skills', 'basketball', 'esports', 'react tutorial', 'rust programming', 'linux tips', 'ai news',
  'korean street food', 'japanese cooking', 'indian recipes', 'thai food', 'vietnamese food', 'bread baking',
  'guitar lesson', 'drum cover', 'violin practice', 'opera', 'karaoke', 'dance workout', 'yoga for beginners',
  'marathon training', 'swimming technique', 'boxing training', 'chess openings', 'poker strategy', 'speedrun',
  'retro gaming', 'mobile game review', 'vr games', 'drone footage', 'photography tips', 'video editing',
  'graphic design', '3d modeling', 'blender tutorial', 'unity tutorial', 'godot engine', 'data science',
  'machine learning', 'statistics', 'calculus', 'chemistry lab', 'biology lecture', 'space documentary',
  'ancient history', 'philosophy lecture', 'psychology', 'economics explained', 'personal finance', 'real estate',
  'small business', 'interview tips', 'resume review', 'english grammar', 'ielts speaking', 'toeic listening',
  'học lập trình', 'dạy nấu ăn', 'tin tức việt nam', 'nhạc thiền', 'truyện ma', 'phim hoạt hình',
];
const SEARCH_FILTERS = ['', '&sp=EgIQAQ%3D%3D', '&sp=EgIQAw%3D%3D', '&sp=EgIQAg%3D%3D', '&sp=CAI%253D', '&sp=EgJAAQ%253D%253D'];
const MUSIC_QUERIES = ['lofi', 'k-pop', 'nhạc trẻ', 'classical piano', 'jazz', 'hip hop', 'rock classics', 'chill'];

function seeds() {
  const q = [];
  const push = (type, url, why) => q.push({ type, url, why });
  for (const l of LOCALES) push('home', `https://m.youtube.com/?hl=${l.hl}&gl=${l.gl}`, 'home-feed');
  for (const l of [{ hl: 'en', gl: 'US' }, { hl: 'vi', gl: 'VN' }]) push('home', `https://www.youtube.com/?hl=${l.hl}&gl=${l.gl}&persist_hl=1`, 'home-desktop');
  let i = 0;
  for (const l of LOCALES) {
    for (const s of QUERIES) {
      const sp = SEARCH_FILTERS[i++ % SEARCH_FILTERS.length];
      push('search', `https://m.youtube.com/results?search_query=${encodeURIComponent(s)}&hl=${l.hl}&gl=${l.gl}${sp}`, sp ? 'search-filtered' : 'search');
    }
  }
  for (const s of QUERIES.slice(0, 24)) push('search', `https://www.youtube.com/results?search_query=${encodeURIComponent(s)}&hl=en&gl=US`, 'search-desktop');
  for (const s of MUSIC_QUERIES) push('music', `https://music.youtube.com/search?q=${encodeURIComponent(s)}`, 'music-search');
  push('music', 'https://music.youtube.com/', 'music-home');
  push('music', 'https://music.youtube.com/explore', 'music-explore');
  push('music', 'https://music.youtube.com/library', 'music-library');
  return q;
}

/* URLs discovered while crawling (channels, watch pages, shorts, playlists) are
 * queued by the crawler itself from the ids it sees on each page. */
const DISCOVER_LIMIT = { channel: 260, watch: 300, shorts: 150, playlist: 130, music: 90, hashtag: 24, embed: 16 };

function loadState() {
  if (existsSync(STATE)) return JSON.parse(readFileSync(STATE, 'utf8'));
  return { done: [], queued: [], seen: {}, counts: {}, started: new Date().toISOString() };
}
const state = loadState();
const saveState = () => writeFileSync(STATE, JSON.stringify(state, null, 0));
mkdirSync(OUT, { recursive: true });
mkdirSync(dirname(STATE), { recursive: true });

const slug = (type, url) => {
  const u = new URL(url);
  const h = createHash('sha1').update(url).digest('hex').slice(0, 8);
  const tail = (u.pathname.replace(/[^a-zA-Z0-9]+/g, '-').replace(/^-|-$/g, '') || 'root').slice(0, 48);
  return `${type}-${tail}-${h}`;
};

function interleave(list) {
  const W = { search: 3, channel: 3, watch: 3, shorts: 2, playlist: 2, music: 2, home: 1, hashtag: 1, embed: 1 };
  const buckets = {};
  for (const it of list) (buckets[it.type] = buckets[it.type] || []).push(it);
  const out = [];
  let left = true;
  while (left) {
    left = false;
    for (const t of Object.keys(buckets)) {
      const take = W[t] || 1;
      for (let i = 0; i < take && buckets[t].length; i++) out.push(buckets[t].shift());
      if (buckets[t].length) left = true;
    }
  }
  return out;
}
/* once a type has enough pages, drop the rest of its queue: a watch page that only
 * ever returns YouTube's bot check costs a browser navigation and yields nothing */
const HAVE_ENOUGH = { 'watch-comments': 90, watch: 140, embed: 12, music: 90, channel: 400, shorts: 220, playlist: 220, home: 24, hashtag: 30 };
/* YTF_TYPES=shorts,playlist crawls only those types: useful to fill a thin page type */
const ONLY = (process.env.YTF_TYPES || '').split(',').filter(Boolean);
const wantsMore = it => (!ONLY.length || ONLY.includes(it.type)) && (state.counts[it.type] || 0) < (HAVE_ENOUGH[it.type] || 1e9);
const EXTRA = (() => { const f = arg('queue-file', null); if (!f || !existsSync(f)) return []; return JSON.parse(readFileSync(f, 'utf8')); })();
const queue = interleave(seeds().filter(s => !state.done.includes(s.url)).slice(0, 900)
  .concat(state.queued.filter(u => !state.done.includes(u.url) && wantsMore(u))).concat(EXTRA.filter(u => !state.done.includes(u.url))).filter(wantsMore));

/* ---------------- in-page extraction ----------------
 * Runs inside the page. Serializes the live DOM with a documented, small set of
 * removals. Kept: every element, id, class, aria-*, data-*, role, href (path only),
 * title, lang, and up to 120 chars of each text node. Dropped: script/style/link/
 * meta/noscript bodies, media and image payloads, inline style, srcset, comments. */
function extract({ maxText, dropAttrs, maxAttr }) {
  const DROP_TAGS = new Set(['script', 'style', 'link', 'meta', 'noscript', 'base', 'iframe', 'img', 'source', 'track', 'video', 'audio', 'canvas', 'picture', 'embed', 'object', 'map', 'area', 'col', 'colgroup', 'wbr']);
  const VOID = new Set(['area', 'base', 'br', 'col', 'embed', 'hr', 'img', 'input', 'link', 'meta', 'param', 'source', 'track', 'wbr']);
  const drop = new Set(dropAttrs);
  const clean = s => String(s).replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F\u007F]+/g, '').replace(/[\u200B-\u200D\uFEFF]/g, '').replace(/\s+/g, ' ');
  const attrVal = (name, v) => {
    v = clean(v);
    if (name === 'href' || name === 'src' || name === 'action' || name === 'poster') {
      try { const u = new URL(v, location.href); return u.pathname + u.search; } catch (e) { return v.slice(0, 120); }
    }
    return v.length > maxAttr ? v.slice(0, maxAttr) : v;
  };
  const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
  const eq = s => s.replace(/&/g, '&amp;').replace(/"/g, '&quot;');
  let out = '';
  const walk = (el, depth) => {
    if (depth > 90) return;
    const tag = el.tagName.toLowerCase();
    if (DROP_TAGS.has(tag)) { out += VOID.has(tag) ? `<${tag}>` : `<${tag}></${tag}>`; return; }
    out += '<' + tag;
    const attrs = el.attributes;
    for (let i = 0; i < attrs.length; i++) {
      const a = attrs[i];
      if (drop.has(a.name)) continue;
      if (a.name.startsWith('on')) continue;
      out += ' ' + a.name + '="' + eq(attrVal(a.name, a.value)) + '"';
    }
    out += '>';
    if (VOID.has(tag)) return;
    for (let n = el.firstChild; n; n = n.nextSibling) {
      if (n.nodeType === 1) walk(n, depth + 1);
      else if (n.nodeType === 3) { const t = clean(n.data); if (t.trim()) out += esc(t.length > maxText ? t.slice(0, maxText) : t); }
    }
    out += '</' + tag + '>';
  };
  const head = document.head ? document.head.querySelector('title') : null;
  out = '<!DOCTYPE html><html lang="' + eq(clean(document.documentElement.getAttribute('lang') || '')) + '"><head><title>' +
    esc(clean(head ? head.textContent : document.title)) + '</title></head>';
  const body = document.body;
  out += body ? `<body${body.id ? ` id="${eq(body.id)}"` : ''}${body.getAttribute('class') ? ` class="${eq(body.getAttribute('class'))}"` : ''}>` : '<body>';
  if (body) for (let n = body.firstChild; n; n = n.nextSibling) {
    if (n.nodeType === 1) walk(n, 0);
    else if (n.nodeType === 3) { const t = clean(n.data); if (t.trim()) out += esc(t.length > maxText ? t.slice(0, maxText) : t); }
  }
  out += '</body></html>';
  /* ids for the next crawl round, read from the live data object and from the markup */
  const ids = { video: new Set(), channel: new Set(), playlist: new Set(), shorts: new Set(), handle: new Set() };
  const add = (set, v) => { if (v && set.size < 400) set.add(v); };
  const data = (() => { try { return JSON.stringify(window.ytInitialData || {}); } catch (e) { return ''; } })();
  for (const m of data.matchAll(/"videoId":"([\w-]{11})"/g)) add(ids.video, m[1]);
  for (const m of data.matchAll(/"channelId":"(UC[\w-]{20,24})"/g)) add(ids.channel, m[1]);
  for (const m of data.matchAll(/"playlistId":"((?:PL|RD|OL|UU|LL|WL)[\w-]{10,40})"/g)) add(ids.playlist, m[1]);
  for (const a of document.querySelectorAll('a[href]')) {
    const h = a.getAttribute('href') || '';
    let m;
    if ((m = h.match(/^\/watch\?v=([\w-]{11})/))) add(ids.video, m[1]);
    if ((m = h.match(/^\/shorts\/([\w-]{11})/))) add(ids.shorts, m[1]);
    if ((m = h.match(/^\/playlist\?list=([\w-]{10,40})/))) add(ids.playlist, m[1]);
    if ((m = h.match(/^\/(@[\w.-]{3,40})/))) add(ids.handle, m[1]);
    if ((m = h.match(/^\/channel\/(UC[\w-]{20,24})/))) add(ids.channel, m[1]);
  }
  const comments = document.querySelectorAll('ytm-comment-thread-renderer,yt-comment-view-model,ytm-comment-view-model,ytd-comment-thread-renderer').length;
  const cards = document.querySelectorAll('ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer,ytm-shorts-lockup-view-model,ytd-video-renderer,ytd-rich-item-renderer,yt-lockup-view-model,ytm-playlist-panel-video-renderer,ytd-playlist-video-renderer,ytm-slim-video-metadata-section-renderer,ytd-watch-metadata,ytmusic-responsive-list-item-renderer,ytmusic-two-row-item-renderer').length;
  const bot = /confirm you.re not a bot|unusual traffic|\/sorry\//i.test((document.body && document.body.innerText || '').slice(0, 4000));
  return { html: out, bot, cards, comments, ids: Object.fromEntries(Object.entries(ids).map(([k, v]) => [k, [...v]])) };
}

const CARD_SEL = 'ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-rich-item-renderer,ytm-shorts-lockup-view-model,ytd-video-renderer,ytd-rich-item-renderer,yt-lockup-view-model,ytm-playlist-panel-video-renderer,ytd-playlist-video-renderer,ytm-slim-video-metadata-section-renderer,ytd-watch-metadata,ytmusic-responsive-list-item-renderer,ytmusic-two-row-item-renderer';
const WAIT = {
  home: 'ytm-rich-item-renderer,ytm-rich-section-renderer,ytm-video-with-context-renderer,ytd-rich-item-renderer',
  search: 'ytm-video-with-context-renderer,ytm-compact-video-renderer,ytm-channel-renderer,ytm-shorts-lockup-view-model,ytd-video-renderer',
  channel: 'ytm-rich-item-renderer,ytm-compact-video-renderer,ytm-shorts-lockup-view-model,ytd-video-renderer,yt-lockup-view-model',
  watch: 'ytm-slim-video-metadata-section-renderer,ytd-watch-metadata,#player',
  shorts: 'ytm-reel-player-overlay-renderer,yt-reel-channel-bar-view-model,ytm-shorts-lockup-view-model',
  playlist: 'ytm-playlist-panel-video-renderer,ytm-video-with-context-renderer,ytd-playlist-video-renderer,yt-lockup-view-model',
  music: 'ytmusic-responsive-list-item-renderer,ytmusic-two-row-item-renderer,ytmusic-player-page,ytmusic-shelf-renderer',
  hashtag: 'ytm-video-with-context-renderer,ytm-rich-item-renderer,ytd-rich-item-renderer',
  embed: '#player,.html5-video-player',
  'watch-comments': 'comments-entry-point-teaser-view-model,yt-comments-entry-point-message-view-model,ytm-comments-entry-point-header-renderer,ytm-comment-thread-renderer',
};

async function captureOne(browser, item) {
  const page = await browser.newPage();
  try {
    await page.setUserAgent(UA);
    await page.setViewport({ width: 412, height: 915, isMobile: true, hasTouch: true, deviceScaleFactor: 1 });
    await page.setExtraHTTPHeaders({ 'Accept-Language': item.url.includes('hl=vi') ? 'vi-VN,vi;q=0.9' : 'en-US,en;q=0.9' });
    await page.setRequestInterception(true);
    page.on('request', r => {
      const t = r.resourceType();
      if (t === 'image' || t === 'media' || t === 'font') return r.abort();
      if (r.url().includes('/generate_204') || r.url().includes('/ptracking')) return r.abort();
      return r.continue();
    });
    await page.setCookie(
      { name: 'SOCS', value: 'CAI', domain: '.youtube.com' },
      { name: 'CONSENT', value: 'YES+1', domain: '.youtube.com' },
      { name: 'PREF', value: 'hl=en&tz=UTC', domain: '.youtube.com' },
    );
    const t0 = Date.now();
    await page.goto(item.url, { waitUntil: 'domcontentloaded', timeout: 40000 });
    const sel = WAIT[item.type] || 'ytm-app';
    if (item.type === 'watch-comments') {
      /* comments are lazy: the watch page ships a teaser, the threads arrive only after
       * the panel is opened and scrolled */
      try {
        await page.waitForSelector('comments-entry-point-teaser-view-model,yt-comments-entry-point-message-view-model,ytm-comments-entry-point-header-renderer', { timeout: 6000 });
        await page.evaluate(() => {
          const t = document.querySelector('comments-entry-point-teaser-view-model,yt-comments-entry-point-message-view-model,ytm-comments-entry-point-header-renderer');
          if (t) { const c = t.closest('button,a,[role="button"]') || t; c.click(); }
        });
      } catch (e) { /* no teaser: the page may already show threads */ }
      try {
        await page.waitForFunction(() => document.querySelectorAll('ytm-comment-thread-renderer,yt-comment-view-model,ytm-comment-view-model,ytd-comment-thread-renderer').length > 0, { timeout: 9000, polling: 250 });
      } catch (e) { /* no threads */ }
      for (let k = 0; k < 2; k++) {
        await page.evaluate(() => { const p = document.querySelector('ytm-engagement-panel-section-list-renderer[target-identifier="engagement-panel-comments-section"],#comments,ytm-comment-section-renderer'); if (p) p.scrollBy(0, 900); else window.scrollBy(0, 900); });
        await new Promise(r => setTimeout(r, 500));
      }
    }
    try { await page.waitForFunction(s => !!document.querySelector(s), { timeout: 5000, polling: 200 }, sel); } catch (e) { /* shell only: still captured, flagged below */ }
    /* a card element can exist before its text does (real capture: 5 yt-lockup-view-model
     * with no text at all); wait for one card with text so a skeleton is not committed */
    await page.waitForFunction(s => { const c = document.querySelectorAll(s); for (const e of c) if ((e.textContent || '').trim().length > 15) return true; return false; }, { timeout: 2500, polling: 200 }, CARD_SEL).catch(() => {});
    await new Promise(r => setTimeout(r, 250));
    const res = await page.evaluate(extract, { maxText: 120, maxAttr: 200, dropAttrs: ['src', 'srcset', 'sizes', 'style', 'poster', 'nonce', 'integrity', 'crossorigin', 'referrerpolicy', 'loading', 'decoding', 'fetchpriority', 'ping', 'media', 'autoplay', 'preload', 'controlslist', 'data-src', 'data-thumb', 'data-poster'] });
    if (res.bot) return { url: item.url, type: item.type, skip: 'bot-check', ms: Date.now() - t0 };
    if (res.html.length < 800) return { url: item.url, type: item.type, skip: 'empty-shell', ms: Date.now() - t0 };
    const cards = res.cards;
    /* a single Shorts page has a reel player, not a card list; embed and music are not card pages either */
    if (cards === 0 && !['embed', 'music', 'shorts'].includes(item.type)) return { url: item.url, type: item.type, skip: 'no-cards', ms: Date.now() - t0 };
    return { url: item.url, type: item.type, html: res.html, ids: res.ids, cards, ms: Date.now() - t0, title: await page.title() };
  } finally { await page.close().catch(() => {}); }
}

function enqueueDiscovered(item, ids) {
  const want = (type) => (state.counts[type] || 0) + state.queued.filter(q => q.type === type).length < DISCOVER_LIMIT[type];
  const push = (type, url, why) => {
    if (state.done.includes(url) || state.seen[url]) return;
    state.seen[url] = 1;
    state.queued.push({ type, url, why });
  };
  if (item.type === 'search' || item.type === 'home' || item.type === 'hashtag') {
    for (const v of ids.video || []) { if (want('watch')) push('watch', `https://m.youtube.com/watch?v=${v}`, 'from-' + item.type); }
    for (const s of ids.shorts || []) { if (want('shorts')) push('shorts', `https://m.youtube.com/shorts/${s}`, 'from-' + item.type); }
    for (const p of ids.playlist || []) { if (want('playlist')) push('playlist', `https://m.youtube.com/playlist?list=${p}`, 'from-' + item.type); }
  }
  if (item.type === 'search' || item.type === 'watch' || item.type === 'channel') {
    for (const h of (ids.handle || []).slice(0, 12)) {
      if (want('channel')) push('channel', `https://m.youtube.com/${h}/videos`, 'from-' + item.type);
      if (want('channel')) push('channel', `https://m.youtube.com/${h}/shorts`, 'from-' + item.type);
      if (want('channel')) push('channel', `https://m.youtube.com/${h}/playlists`, 'from-' + item.type);
    }
  }
  if (item.type === 'watch' && want('embed')) {
    const v = (item.url.match(/v=([\w-]{11})/) || [])[1];
    if (v) push('embed', `https://www.youtube.com/embed/${v}?hl=en`, 'from-watch');
  }
}

let stopping = false;
for (const sig of ['SIGTERM', 'SIGINT']) process.on(sig, () => { stopping = true; });

async function main() {
  if (flag('dry')) {
    console.log(JSON.stringify({ queued: queue.length, types: queue.reduce((a, b) => (a[b.type] = (a[b.type] || 0) + 1, a), {}) }, null, 1));
    return;
  }
  const puppeteer = await loadPuppeteer();
  const browser = await puppeteer.launch({
    executablePath: CHROME, headless: true, protocolTimeout: 120000,
    args: ['--no-sandbox', '--disable-dev-shm-usage', '--disable-gpu', '--no-first-run', '--no-default-browser-check', '--disable-extensions', '--disable-background-networking', '--blink-settings=imagesEnabled=false', '--window-size=412,915'],
  });
  const manifest = [];
  let n = 0;
  const started = Date.now();
  try {
    while (queue.length && n < TARGET && !stopping) {
      const batch = queue.splice(0, CONC);
      const results = await Promise.all(batch.map(async item => {
        try { return { item, res: await captureOne(browser, item) }; }
        catch (e) { return { item, res: { url: item.url, type: item.type, skip: 'error: ' + String(e.message).slice(0, 120) } }; }
      }));
      for (const { item, res } of results) {
        state.done.push(item.url);
        if (res.skip) { const row = { url: item.url, type: item.type, skipped: res.skip }; manifest.push(row); appendFileSync(join(OUT, '..', 'manifest.jsonl'), JSON.stringify(row) + '\n'); continue; }
        const name = slug(item.type, item.url) + '.html.gz';
        const dir = join(OUT, item.type);
        mkdirSync(dir, { recursive: true });
        writeFileSync(join(dir, name), gzipSync(Buffer.from(res.html, 'utf8'), { level: 9 }));
        const row = {
          file: `${item.type}/${name}`, type: item.type, url: item.url, why: item.why || '',
          title: res.title, bytes_html: Buffer.byteLength(res.html), bytes_gz: gzipSync(Buffer.from(res.html)).length,
          sha256: createHash('sha256').update(res.html).digest('hex').slice(0, 16), ms: res.ms, cards: res.cards,
        };
        manifest.push(row);
        appendFileSync(join(OUT, '..', 'manifest.jsonl'), JSON.stringify(row) + '\n');
        state.counts[item.type] = (state.counts[item.type] || 0) + 1;
        saveState();
        enqueueDiscovered(item, res.ids || {});
        n++;
        if (n % 25 === 0) {
          const dt = (Date.now() - started) / 1000;
          console.log(`${n} pages, ${(n / dt).toFixed(2)}/s, ${JSON.stringify(state.counts)}, queue ${queue.length}`);
          saveState();
        }
      }
      saveState();
      await new Promise(r => setTimeout(r, 60 + Math.random() * 120));
    }
  } finally {
    saveState();
    await browser.close().catch(() => {});
  }
  const ok = manifest.filter(m => !m.skipped).length;
  const skips = {};
  for (const m of manifest) if (m.skipped) skips[m.skipped] = (skips[m.skipped] || 0) + 1;
  console.log(`done: ${ok} pages captured, ${manifest.length - ok} skipped ${JSON.stringify(skips)}, counts ${JSON.stringify(state.counts)}`);
}
main().catch(e => { console.error(e); process.exit(1); });
