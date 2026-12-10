// Row kinds in REAL fixtures x flags: which kinds injection.js hides (ytf-keyword-hidden / ytf-inapt-hidden on the element or an ancestor). Prints a table.
import { readFileSync } from 'node:fs'; import { gunzipSync } from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
export const PAGES = [
  ['home', 'home.html.gz', 'https://m.youtube.com/'], ['subscriptions', 'subscriptions.html.gz', 'https://m.youtube.com/feed/subscriptions'],
  ['m-search', 'm-search.html.gz', 'https://m.youtube.com/results?search_query=lofi'], ['search', 'search.html.gz', 'https://m.youtube.com/results?search_query=lofi'],
  ['watch', 'watch.html.gz', 'https://m.youtube.com/watch?v=PZHR29X75Hk'], ['channel-videos', 'channel-videos-real.html.gz', 'https://m.youtube.com/@Blender/videos'],
  ['channel-shorts', 'channel-shorts.html.gz', 'https://m.youtube.com/@Blender/shorts'], ['desktop-lockups', 'dom-lockup-3b1b-playlists.html.gz', 'https://www.youtube.com/@3blue1brown/playlists'],
  // Watch / Shorts / channel sweep (lane/watch-and-shorts-real-markup-sweep): every full-page REAL capture that exists. Fragments (watch-kotlin-live,
  // rich-item-channel, shorts-overlay, chan-featured-*) are pinned by their own tests, not surveyed here. URLs from each capture's canonical/og:url.
  ['watch-mix-mobile', '../../../tools/fixtures/watch-mix-mobile.html.gz', 'https://m.youtube.com/watch?v=aqz-KE-bpKQ&list=RDaqz-KE-bpKQ'],
  ['watch-live-mobile', '../../../tools/fixtures/watch-live-mobile.html.gz', 'https://m.youtube.com/watch?v=jfKfPfyJRdk'],
  ['watch-playlist', 'watch-playlist-hydrated.html.gz', 'https://www.youtube.com/watch?v=pvUy69I_Xuk&list=PLa1F2ddGya_-I9y1nXALrBqrZNdlUE012'],
  ['watch-mix-desktop', '../../../tools/fixtures/watch-mix-desktop.html.gz', 'https://www.youtube.com/watch?v=aqz-KE-bpKQ&list=RDaqz-KE-bpKQ'],
  ['watch-live-desktop', '../../../tools/fixtures/watch-live-desktop.html.gz', 'https://www.youtube.com/watch?v=jfKfPfyJRdk'],
  ['watch-player-desktop', '../../../tools/fixtures/watch-player-desktop.html.gz', 'https://www.youtube.com/watch?v=aqz-KE-bpKQ'],
  ['shorts', 'shorts.html.gz', 'https://m.youtube.com/shorts/ljj8nhLYt6A'],
  ['channel', 'channel.html.gz', 'https://m.youtube.com/@BlenderOfficial'],
  ['channel-videos2', 'channel-videos.html.gz', 'https://m.youtube.com/@BlenderOfficial/videos'],
];
export const CONFIGS = { off: {}, shorts: { hideShorts: true }, mixes: { hideMixes: true }, playlist: { hidePlaylist: true }, inapt: { hideInaptShelves: true }, kw: { keywords: ['lofi', 'blender', 'the'] }, all: { hideShorts: true, hideMixes: true, hidePlaylist: true, hideInaptShelves: true } };
const isH = e => { for (let x = e; x; x = x.parentElement) if (x.classList && (x.classList.contains('ytf-keyword-hidden') || x.classList.contains('ytf-inapt-hidden'))) return true; return false; };
export async function survey(file, url, cfg) {
  const raw = readFileSync(HERE + 'fixtures/' + file);   /* plain .html and .gz both occur; paths may reach ../../../tools/fixtures */
  let html = (raw[0] === 0x1f && raw[1] === 0x8b ? gunzipSync(raw) : raw).toString('utf8');
  html = html.replace(/\s+ytf-[a-z0-9-]+/gi, '').replace(/\sdata-ytf-[a-z-]+="[^"]*"/gi, '');   /* captures taken with YTFocus active carry our own classes/attrs: strip them */
  const dom = new JSDOM(html, { url, runScripts: 'outside-only', pretendToBeVisual: true }); const w = dom.window;
  w.eval(js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg)))); await sleep(900);
  const per = {}; const tags = [...w.document.querySelectorAll('*')].filter(e => /^(ytm|ytd|yt)-/.test(e.tagName.toLowerCase()) && /(shelf|section|lockup|reel|radio|item|card|slot|nudge|header-layout|continuation|grid-renderer|watch-card|carousel|search-bar)/.test(e.tagName.toLowerCase()) && !/touch-feedback|pivot-bar|badge/.test(e.tagName.toLowerCase()));
  for (const e of tags) { const k = e.tagName.toLowerCase(); (per[k] = per[k] || [0, 0])[1]++; if (isH(e)) per[k][0]++; }
  w.close(); return per;
}
if (process.argv[1] && process.argv[1].endsWith('home-shelf-survey.mjs')) {
  const only = process.argv.slice(2);   /* optional page-name filter, for parallel batches */
  for (const [name, file, url] of PAGES) { if (only.length && only.indexOf(name) === -1) continue; const rows = {}; for (const [cn, cfg] of Object.entries(CONFIGS)) { const p = await survey(file, url, cfg); for (const [k, v] of Object.entries(p)) (rows[k] = rows[k] || {})[cn] = v; }
    console.log('== ' + name); for (const [k, r] of Object.entries(rows)) console.log('  ' + k.padEnd(40), Object.keys(CONFIGS).map(c => c + ':' + (r[c] ? r[c][0] + '/' + r[c][1] : '-')).join(' ')); }
}
