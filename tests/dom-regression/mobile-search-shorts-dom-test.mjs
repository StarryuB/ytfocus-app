// lane/shorts-dom-css: the 19 videoWithContextRenderer cards of the real mobile search answer (api-mob-search) rendered as <ytm-video-with-context-renderer> in jsdom, injection.js REAL.
// WEAK EVIDENCE: the card DOM is built here from the JSON (title text, url, SHORTS overlay marker) with the same markup the other jsdom tests use; no real mobile DOM capture of these cards exists.
// Expect: the 10 cards whose JSON has reelWatchEndpoint / url /shorts/ are hidden (ytf-keyword-hidden), the 9 /watch cards stay. Run: node mobile-search-shorts-dom-test.mjs
import { readFileSync } from 'node:fs'; import zlib from 'node:zlib'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const doc = JSON.parse(zlib.gunzipSync(readFileSync(HERE + '../fixtures/json-corpus/api-mob-search.json.gz')).toString());
const cards = []; (function w(n) { if (Array.isArray(n)) n.forEach(w); else if (n && typeof n === 'object') for (const [k, v] of Object.entries(n)) { if (k === 'videoWithContextRenderer') cards.push(v); w(v); } })(doc);
const esc = s => s.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/"/g, '&quot;');
const OV = '<ytm-thumbnail-overlay-time-status-renderer data-style="SHORTS">60</ytm-thumbnail-overlay-time-status-renderer>';
const rows = cards.map((c, i) => { const url = c.navigationEndpoint?.commandMetadata?.webCommandMetadata?.url || ''; const title = (c.headline?.runs || []).map(r => r.text).join('') || c.headline?.simpleText || 'x';
  const isShort = 'reelWatchEndpoint' in (c.navigationEndpoint || {}); return { i, url, title, isShort }; });
const html = rows.map(r => `<ytm-video-with-context-renderer id="c${r.i}"><a href="${esc(r.url)}"><h3 class="media-item-headline">${esc(r.title)}</h3>${r.isShort ? OV : ''}</a></ytm-video-with-context-renderer>`).join('');
const dom = new JSDOM(`<!doctype html><html><head></head><body><ytm-app><ytm-search><ytm-section-list-renderer><ytm-item-section-renderer>${html}</ytm-item-section-renderer></ytm-section-list-renderer></ytm-search></ytm-app></body></html>`, { url: 'https://m.youtube.com/results?search_query=test', runScripts: 'outside-only' });
dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: true })));
await new Promise(r => setTimeout(r, 500));
let pass = 0, fail = 0; const check = (n, c) => { c ? pass++ : fail++; if (!c) console.log(' FAIL', n); };
for (const r of rows) { const hid = dom.window.document.getElementById('c' + r.i).classList.contains('ytf-keyword-hidden'); check(`card ${r.i} (${r.isShort ? 'Shorts' : 'video'}) ${r.url.slice(0, 20)} hidden=${hid}`, hid === r.isShort); }
console.log(`cards ${rows.length}: shorts ${rows.filter(r => r.isShort).length}, videos ${rows.filter(r => !r.isShort).length}; checks ${pass + fail}: ${pass} pass, ${fail} fail`);
process.exit(fail ? 1 : 0);
