'use strict';
/* Corpus access for the DOM corpus harness (tests/dom-corpus/).
 * Reads tests/dom-corpus/manifest.jsonl, one row per captured page:
 *   {file, type, url, title, bytes_html, bytes_gz, sha256, ms}
 * Nothing here talks to the network: the corpus is committed. */
const fs = require('fs');
const path = require('path');
const zlib = require('zlib');
const { JSDOM, VirtualConsole } = require('jsdom');

const ROOT = path.join(__dirname, '..', '..', '..');
const CORPUS = path.join(ROOT, 'tests', 'dom-corpus');
const MANIFEST = path.join(CORPUS, 'manifest.jsonl');
const PAGES = path.join(CORPUS, 'pages');
const TYPES = ['home', 'search', 'channel', 'watch', 'watch-comments', 'shorts', 'playlist', 'music', 'hashtag', 'embed', 'explore', 'subscriptions', 'watch-desktop'];

let cache = null;
function rows() {
  if (cache) return cache;
  if (!fs.existsSync(MANIFEST)) { cache = []; return cache; }
  cache = fs.readFileSync(MANIFEST, 'utf8').split('\n').filter(Boolean)
    .map(l => { try { return JSON.parse(l); } catch (e) { return null; } })
    .filter(r => r && !r.skipped && r.file && fs.existsSync(path.join(PAGES, r.file)));
  /* One page file, one row: a re-capture appends a row for a file that already has one, and counting
     both would inflate the corpus size and the card sums. Last row wins, the same rule the queue uses. */
  const seen = new Map();
  for (const r of cache) seen.set(r.file, r);
  cache = [...seen.values()];
  return cache;
}

function byType(type) { return rows().filter(r => r.type === type); }
function types() { return TYPES.filter(t => byType(t).length > 0); }

function html(row) {
  const b = fs.readFileSync(path.join(PAGES, row.file));
  return (row.file.endsWith('.gz') ? zlib.gunzipSync(b) : b).toString('utf8');
}

/* A page as a jsdom document at its real URL, so the injected script sees the same
 * location it sees on the phone. Scripts are not run (runScripts: 'outside-only'):
 * the filter script is evaluated explicitly by the harness. */
function makeDom(row) {
  return new JSDOM(html(row), {
    url: row.url,
    runScripts: 'outside-only',
    pretendToBeVisual: true,
    virtualConsole: new VirtualConsole(),
  });
}

/* Deterministic sample: same pages on every run and on every machine, so a red gate
 * points at the same page twice. */
function sample(list, n, seed) {
  if (n <= 0 || n >= list.length) return list.slice();
  let a = (seed >>> 0) || 1;
  const rnd = () => { a = (a + 0x6D2B79F5) >>> 0; let t = a; t = Math.imul(t ^ (t >>> 15), t | 1); t ^= t + Math.imul(t ^ (t >>> 7), t | 61); return ((t ^ (t >>> 14)) >>> 0) / 4294967296; };
  const pool = list.slice();
  const out = [];
  for (let i = 0; i < n && pool.length; i++) out.push(pool.splice(Math.floor(rnd() * pool.length), 1)[0]);
  return out;
}

module.exports = { ROOT, CORPUS, PAGES, MANIFEST, TYPES, rows, byType, types, html, makeDom, sample };
