#!/usr/bin/env node
'use strict';
/* Grow the crawl queue from pages already on disk: every stored page keeps its hrefs,
 * so a corpus of 600 pages yields thousands of watch / shorts / playlist / channel
 * URLs without touching the network. Ids already captured are skipped.
 *
 * node tests/dom-corpus/queue-from-corpus.js --state /downloads/dom-corpus-state.json
 */
const fs = require('fs');
const path = require('path');
const C = require('./lib/corpus');

const argv = process.argv.slice(2);
const val = (n, d) => { const i = argv.indexOf('--' + n); return i >= 0 ? argv[i + 1] : d; };
const STATE = val('state', '/tmp/dom-corpus-state.json');
const LIMIT = +val('limit', 4000);

const state = JSON.parse(fs.readFileSync(STATE, 'utf8'));
const done = new Set(state.done);
const seen = new Set(Object.keys(state.seen || {}));
const have = {};
for (const u of done) { const t = /\/shorts\//.test(u) ? 'shorts' : /\/playlist/.test(u) ? 'playlist' : /\/watch/.test(u) ? 'watch' : /\/results/.test(u) ? 'search' : /\/@|\/channel\//.test(u) ? 'channel' : 'other'; have[t] = (have[t] || 0) + 1; }
const want = { shorts: 220, playlist: 220, channel: 400, watch: 140, search: 520 };
const add = [];
const push = (type, url) => {
  if (done.has(url) || seen.has(url) || add.length >= LIMIT) return;
  if ((have[type] || 0) + add.filter(x => x.type === type).length >= want[type]) return;
  seen.add(url);
  add.push({ type, url, why: 'from-corpus' });
};
const rows = C.rows();
for (const row of rows) {
  let html = '';
  try { html = C.html(row); } catch (e) { continue; }
  for (const m of html.matchAll(/href="(\/(?:watch\?v=|shorts\/|playlist\?list=|@|channel\/)[^"]*)"/g)) {
    const h = m[1];
    if (h.startsWith('/shorts/')) push('shorts', 'https://m.youtube.com' + h.split('?')[0]);
    else if (h.startsWith('/playlist')) push('playlist', 'https://m.youtube.com' + h.split('&')[0]);
    else if (h.startsWith('/watch')) push('watch', 'https://m.youtube.com' + h.split('&')[0]);
    else if (h.startsWith('/@')) push('channel', 'https://m.youtube.com' + h.replace(/\/$/, '') + '/videos');
    else if (h.startsWith('/channel/')) push('channel', 'https://m.youtube.com' + h.split('/').slice(0, 3).join('/') + '/videos');
  }
}
state.queued = add;
state.seen = Object.fromEntries([...seen].map(u => [u, 1]));
fs.writeFileSync(STATE, JSON.stringify(state));
console.log(`queued ${add.length} new URLs from ${rows.length} pages:`, add.reduce((m, x) => (m[x.type] = (m[x.type] || 0) + 1, m), {}));
