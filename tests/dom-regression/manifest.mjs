// Build the selector manifest from YTFocus injection assets.
// Every selector the app depends on becomes one probe entry, so a YouTube DOM
// change shows up as a count dropping to zero.
import { readFileSync } from 'node:fs';

function splitTop(s) {
  // split on top-level commas, aware of () [] and quotes
  const out = []; let cur = '', depth = 0, q = null;
  for (const ch of s) {
    if (q) { cur += ch; if (ch === q) q = null; continue; }
    if (ch === '"' || ch === "'") { q = ch; cur += ch; continue; }
    if (ch === '(' || ch === '[') depth++;
    if (ch === ')' || ch === ']') depth--;
    if (ch === ',' && depth === 0) { out.push(cur); cur = ''; continue; }
    cur += ch;
  }
  if (cur.trim()) out.push(cur);
  return out;
}

function strArrays(js) {
  // all [...] literals made only of single-quoted strings (allow .join(',') tail)
  const out = [];
  const re = /\[((?:\s*'(?:[^'\\]|\\.)*',?)*)\s*]\s*(?:\.join\('\s*,\s*'\))?/g;
  let m;
  while ((m = re.exec(js))) {
    const items = [...m[1].matchAll(/'((?:[^'\\]|\\.)*)'/g)].map(x => x[1]);
    if (items.length) out.push(items);
  }
  return out;
}

function pickArray(arrays, anchor) {
  return arrays.find(a => a.some(s => s.includes(anchor))) || [];
}

function concatStrings(js, anchor) {
  // find the querySelector(All) call whose string literal(s) contain the anchor
  const re = /querySelector(?:All)?\(\s*((?:'(?:[^'\\]|\\.)*'\s*\+?\s*)+)\)/g;
  let m;
  while ((m = re.exec(js))) {
    if (!m[1].includes(anchor)) continue;
    return [...m[1].matchAll(/'((?:[^'\\]|\\.)*)'/g)].map(x => x[1]);
  }
  return [];
}

export function buildManifest(assetsDir) {
  const css = readFileSync(assetsDir + '/injection.css', 'utf8');
  const js = readFileSync(assetsDir + '/injection.js', 'utf8');
  const entries = [];
  const seen = new Set();
  function add(group, sel, ours, pageHints) {
    sel = sel.trim();
    if (!sel) return;
    const key = group + '|' + sel;
    if (seen.has(key)) return;
    seen.add(key);
    entries.push({ id: 'e' + entries.length, group, sel, ours: !!ours, pages: pageHints || null });
  }

  // ---- CSS rules ----
  const ruleRe = /([^{}@]+)\{[^{}]*\}/g;
  let m;
  while ((m = ruleRe.exec(css))) {
    const selText = m[1].replace(/\/\*[^]*?\*\//g, '').trim();
    if (!selText) continue;
    for (const part of splitTop(selText)) {
      const orig = part.trim();
      if (!orig) continue;
      const tm = orig.match(/^html\.(ytf-[\w-]+)/);
      const group = tm ? tm[1] : 'ytf-self';
      const sel = orig.replace(/^html(?:\.ytf-[\w-]+)*(?:\[data-ytf-page="[\w-]+"\])?\s*/, '');
      const ours = sel.startsWith('.ytf-');
      add(group, sel, ours);
    }
  }

  // ---- JS selector tables ----
  const arrays = strArrays(js);
  const containers = pickArray(arrays, 'ytm-video-with-context-renderer');
  for (const c of containers) add('js-containers', c, false);
  for (const s of pickArray(arrays, 'h3.media-item-headline')) add('js-title-sel', s, false);
  for (const s of pickArray(arrays, '.media-item-byline')) add('js-channel-sel', s, false);
  for (const s of pickArray(arrays, '.slim-owner-browse')) add('js-watch-channel', s, false, ['watch']);
  for (const s of pickArray(arrays, 'ytm-reel-player-overlay-renderer')) add('js-shorts-channel', s, false, ['shorts']);
  // comments selectors live in a single comma-joined string inside querySelectorAll
  for (const s of concatStrings(js, 'ytd-comment-view-model')) for (const p of s.split(',')) add('js-comments', p, false, ['watch']);
  for (const s of concatStrings(js, 'ytp-autonav-toggle-button')) for (const p of s.split(',')) add('js-autoplay', p, false, ['watch']);
  for (const s of concatStrings(js, 'ytm-search ytm-section-list-renderer')) for (const p of s.split(',')) add('js-search-results', p, false, ['search']);

  return entries;
}

if (process.argv[1] && process.argv[1].endsWith('manifest.mjs') && process.argv[2]) {
  const e = buildManifest(process.argv[2]);
  console.log(JSON.stringify({ count: e.length, entries: e }, null, 1));
}
