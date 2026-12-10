// Differential test: replica of PageInjector.headClose/splice (splice-replica.mjs) vs the real HTML5 parser (parse5, via jsdom) on N seeded random structured pages.
// Oracle: parse5 sourceCodeLocationInfo gives the start offset of the end tag that really closes <head>.
//   A agree        oracle has an explicit </head> at offset k and headClose === k
//   B MISMATCH     oracle has an explicit </head> at k, headClose !== k           -> splice puts the payload at the wrong place (RED unless "accepted")
//   C ok-implied   head has no end tag (implied close), headClose === -1           -> payload goes after the doctype, before <html>: lands in head (checked end to end)
//   E implicit    head has no end tag, headClose === the offset where the parser closed the head implicitly (payload goes right before the element that closed it)
//   D stray        head has no end tag, headClose >= 0 (a "</head" the parser ignores or sees in body) -> payload in body or elsewhere
// Each B/D row is then checked end to end (splice -> parse -> payload in <head>, script ran, doctype pages stay standards mode).
// Memory (measured, node 22, jsdom 1 window per page, never freed): about 1.7 MB per page. N=50 -> 0.46 GB, 250 -> 0.82 GB, 500 -> 1.2 GB peak RSS; N=1000 does not finish under --max-old-space-size=2048 and the default N=5000 runs out of heap (exit 134). Keep N <= 250 per process.
// Run (jsdom windows leak, so do 250 per process): bash splice-diff-run.sh   or   node splice-diff-test.mjs [N] [seed] [--dump=file.json] [--write-vectors]
import { createRequire } from 'node:module';
import { writeFileSync } from 'node:fs';
import { headClose, splice } from './splice-replica.mjs';
const require = createRequire(import.meta.url);
const { JSDOM } = require(process.env.JSDOM_PATH || 'jsdom');
const parse5 = require(process.env.PARSE5_PATH || require.resolve('parse5', { paths: [require.resolve(process.env.JSDOM_PATH || 'jsdom')] }));
const N = +(process.argv[2] && !process.argv[2].startsWith('--') ? process.argv[2] : 5000);
if (N > 250 && !process.env.SPLICE_DIFF_RUNNER) { console.error('splice-diff-test: N=' + N + ' in one process runs out of heap (jsdom windows are never freed, about 1.7 MB per page, exit 134). Run `bash tests/dom-regression/splice-diff-run.sh` (20 x 250 pages), or pass N <= 250.'); process.exit(2); }
let seed = +(process.argv[3] && !process.argv[3].startsWith('--') ? process.argv[3] : 1) >>> 0;
const rnd = n => { seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0; return (seed >>> 8) % n; };
const pick = a => a[rnd(a.length)];
const chance = p => rnd(1000) < p * 1000;
const WORDS = ['x', 'a b', 'foo()', '&amp;', '&lt;/head&gt;', '&#60;/head>', '&copy', '&#x0;', 'var s="</head>";', '"', "'", '<', '>', '--', '-->', '<!--', '--!>', '</', '\r\n', '\r', '\n', '\t', '\0', '\u00A0', '\uFEFF', 'é', '🎮', '</HEAD>', '</head ', '</headx>', '<head>', '</body>', '<html>', '<body>', '</script>', '</style>', '</title>', '</textarea>', '</svg>', '</math>', '</xmp>', '</iframe>', '</noscript>', '</template>'];
const text = () => { let s = ''; for (let i = rnd(4); i >= 0; i--) s += pick(WORDS); return s; };
const longAttr = () => ' data-x="' + 'a'.repeat(3000 + rnd(9000)) + '"';
const attrs = () => { let s = ''; for (let i = rnd(3); i > 0; i--) s += pick([' a=1', ' b="x>y"', " c='</head>'", ' d', ' e=</head>', ' f="q', ' g=\'', '/', ' h = "z"', ' title="</head>"']); if (chance(0.03)) s += longAttr(); return s; };
const el = (tag, inner) => `<${chance(0.2) ? tag.toUpperCase() : tag}${attrs()}>${inner}${chance(0.85) ? `</${tag}>` : ''}`;
function frag(d) {
  switch (rnd(d > 3 ? 8 : 22)) {
    case 0: case 1: return text();
    case 2: return `<!--${text()}${pick(['-->', '-->', '--!>', '', '--->'])}`;
    case 3: return pick(['<!-->', '<!--->', '<?pi ' + text() + '>', '<!x ' + text() + '>', '</ ' + text() + '>', '</' + text() + '>', '<![CDATA[' + text() + ']]>', '<!doctype html>']);
    case 4: return el('script', pick(['', text(), `var s="${text()}";`, `<!--${text()}`, `<!--<script>${text()}</script>${text()}`, `<!--${text()}-->`, '/* </head> */']));
    case 5: return el('style', text());
    case 6: return el('textarea', text());
    case 7: return el('title', text());
    case 8: return el('xmp', text());
    case 9: return el('iframe', text());
    case 10: return el('noembed', text()) + el('noframes', text());
    case 11: return el('svg', frag(d + 1) + pick(['<![CDATA[' + text() + ']]>', '<title>' + text() + '</title>', '<script>' + text() + '</script>', '<style>' + text() + '</style>', '']));
    case 12: return el('math', el('mi', frag(d + 1)) + pick(['<annotation-xml encoding="text/html">' + text() + '</annotation-xml>', '<mtext>' + text() + '</mtext>']));
    case 13: return el('noscript', frag(d + 1));
    case 14: return el('template', frag(d + 1));
    case 15: return el('div', frag(d + 1) + frag(d + 1));
    case 16: return el('select', el('option', text()));
    case 17: return `<meta${attrs()}>`;
    case 18: return `<a href=${pick(['"', "'", ''])}${text()}>`;
    case 19: return `</${pick(['div', 'span', 'script', 'head', 'body', 'p', 'br'])}${attrs()}>`;
    case 20: return `<${pick(['p', 'link', 'base', 'br'])}${attrs()}>`;
    default: return frag(d + 1) + frag(d + 1);
  }
}
const seq = (d, n) => { let s = ''; for (let i = n; i > 0; i--) s += frag(d); return s; };
function page() {
  let s = '';
  if (chance(0.12)) s += '\uFEFF';
  if (chance(0.15)) s += pick(['<!-- c -->', '  \n', '\r\n', '<!--c-->\n<!--d-->']);
  const doc = chance(0.8); if (doc) s += pick(['<!doctype html>', '<!DOCTYPE html>', '<!doctype html >', '<!DOCTYPE html PUBLIC "-//W3C//DTD HTML 4.01//EN">']);
  if (chance(0.9)) s += '<html' + (chance(0.3) ? attrs() : '') + '>';
  if (chance(0.92)) { s += '<head>' + seq(0, rnd(5)); s += pick(['</head>', '</head>', '</head>', '</head >', '</HEAD>', '</head/>', '']); }
  s += chance(0.9) ? '<body' + (chance(0.3) ? attrs() : '') + '>' : '';
  s += seq(0, rnd(6)) + (chance(0.7) ? '</body>' : '') + (chance(0.7) ? '</html>' : '');
  if (chance(0.15)) s = s.replace(/\n/g, '\r\n');
  return s;
}
const PAY = '<style id="ytf-css">x{}</style><script id="ytf-js">window.__ran=1</script>';
const cause = (c, html, k, o, imp) => {
  if (c === 'B') return /^<\/head\//i.test(html.slice(o, o + 7)) ? 'B1 "</head/>" (parse5 accepts "/" after head, port needs > or space)' : 'B2 other';
  if (c === 'D') {
    if (/<noscript/i.test(html) && headEndNoNoscript(html) !== null && headEndNoNoscript(html) === k) return 'D1 <noscript> in head is raw text (scripting on): the port sees "</head" inside it';
    if (imp !== null && imp <= k) return 'D2 head closed implicitly (text or a body element in head) BEFORE the literal </head>; payload lands in body';
    return 'D3 other (no head end offset from parse5)';
  }
  return '';
};
function headEndNoNoscript(html) { return headEnd(html.replace(/<noscript/gi, '<nosxript').replace(/<\/noscript/gi, '</nosxript')); }
const causes = {}; const stats = { A: 0, B: 0, C: 0, D: 0, E: 0 }, rows = { B: [], D: [] }, e2e = { B: [0, 0], D: [0, 0], A: [0, 0], C: [0, 0], E: [0, 0] };
function headEnd(html) {
  /* a browser decodes bytes and drops a leading BOM; parse5 on a string would see it as text: parse without it, offsets +1 */
  const bom = html.startsWith('\uFEFF') ? 1 : 0;
  const doc = parse5.parse(html.slice(bom), { sourceCodeLocationInfo: true });
  const find = n => { if (n.nodeName === 'head') return n; for (const c of n.childNodes || []) { const r = find(c); if (r) return r; } return null; };
  const h = find(doc); const et = h && h.sourceCodeLocation && h.sourceCodeLocation.endTag;
  headEnd.implicitAt = (!et && h && h.sourceCodeLocation && h.sourceCodeLocation.endOffset != null) ? h.sourceCodeLocation.endOffset + bom : null;
  return et ? et.startOffset + bom : null;
}
function e2eOk(html) {
  const out = splice(html, PAY);
  const dom = new JSDOM(Buffer.from(out, 'utf8'), { contentType: 'text/html; charset=utf-8', runScripts: 'dangerously', virtualConsole: new (require('jsdom').VirtualConsole)() }); const d = dom.window.document;
  const css = d.getElementById('ytf-css');
  const had = /^[\s\uFEFF]*(<!--[\s\S]*?-->\s*)*<!doctype/i.test(html);
  const res = { inHead: !!css && css.parentNode === d.head, ran: dom.window.__ran === 1, std: !had || d.compatMode === 'CSS1Compat' };
  dom.window.close();   // free the window: 5000 of them exhaust the heap
  return res;
}
const pages = []; for (let n = 0; n < N; n++) pages.push(page());
for (const html of pages) {
  const k = headClose(html), o = headEnd(html); const imp = headEnd.implicitAt;
  let c;
  if (o !== null) c = k === o ? 'A' : 'B'; else c = k === -1 ? 'C' : (imp !== null && k === imp ? 'E' : 'D');
  stats[c]++;
  const need = c === 'B' || c === 'D' || (stats[c] <= 300);
  if (need) { const r = e2eOk(html); const good = r.inHead && r.ran && r.std; e2e[c][good ? 0 : 1]++; if (c === 'B' || c === 'D') { const cz = cause(c, html, k, o, imp); const z = causes[cz] || (causes[cz] = { n: 0, ranOk: 0, inHead: 0, smallest: html }); z.n++; if (r.ran) z.ranOk++; if (r.inHead) z.inHead++; if (html.length < z.smallest.length) z.smallest = html;
      if (rows[c].length < 400) rows[c].push({ html, cause: cz, replica: k, parse5: o, e2eOk: good, inHead: r.inHead, ran: r.ran, std: r.std }); } }
}
console.log(`pages ${N} seed-start ${process.argv[3] || 1}`);
console.log('class  count   end-to-end OK / bad (A, C: first 300 sampled)');
for (const c of ['A', 'B', 'C', 'D', 'E']) console.log(`${c}      ${String(stats[c]).padEnd(6)}  ${e2e[c][0]} / ${e2e[c][1]}`);
console.log('\ncause table (B/D rows): count, script ran, payload in head');
for (const [k, z] of Object.entries(causes).sort()) console.log(`${String(z.n).padStart(5)}  ran ${z.ranOk}  inHead ${z.inHead}  ${k}\n       smallest: ${JSON.stringify(z.smallest.slice(0, 200))}`);
// ---- real captures: every saved YouTube page in the repo (class A or C expected, payload in head)
{
  const { readdirSync, readFileSync: rf } = await import('node:fs'); const { gunzipSync } = await import('node:zlib');
  const ROOT = new URL('../../', import.meta.url).pathname; const dirs = ['tests/dom-regression/fixtures', 'tools/fixtures', 'app/src/test/resources', 'tools/fuzz'];
  let rn = 0; const rb = [];
  for (const d of dirs) for (const fn of readdirSync(ROOT + d)) {
    if (!/\.html(\.gz)?$/.test(fn)) continue;
    let b = rf(ROOT + d + '/' + fn); if (fn.endsWith('.gz')) b = gunzipSync(b); const html = b.toString('utf8');
    const k = headClose(html), o = headEnd(html); const r = e2eOk(html); rn++;
    const cls = o !== null ? (k === o ? 'A' : 'B') : (k === -1 ? 'C' : (headEnd.implicitAt !== null && k === headEnd.implicitAt ? 'E' : 'D'));
    console.log(`real ${cls} ${d}/${fn} bytes ${html.length} replica ${k} parse5 ${o} inHead ${r.inHead} ran ${r.ran} std ${r.std}`);
    if (!(r.inHead && r.ran && r.std)) rb.push(fn);
  }
  console.log(`real captures: ${rn} pages, ${rb.length} where the payload does not end up running in <head>${rb.length ? ': ' + rb.join(', ') : ''}`);
  if (rb.length) process.exitCode = 1;
}
const dump = process.argv.find(a => a.startsWith('--dump=')); if (dump) writeFileSync(dump.slice(7), JSON.stringify({ stats, e2e, B: rows.B, D: rows.D }));
if (process.argv.includes('--write-vectors')) writeFileSync(new URL('../fixtures/splice-fuzz5000.json', import.meta.url).pathname, JSON.stringify(pages.map(h => ({ html: h, headClose: headClose(h), splice: splice(h, PAY) }))) + '\n');
// exit code: 1 only when a REAL capture does not get the payload running in <head> (random B/D classes are listed, see splice-diff-results.md)
