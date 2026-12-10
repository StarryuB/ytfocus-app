// Wire HTML (unauthenticated curl captures) vs the splice replica and ytInitialData card shapes. Usage: node wire.mjs DIR
import { readFileSync, readdirSync } from 'node:fs'; import { createRequire } from 'node:module';
import { headClose, splice } from './splice-replica.mjs';
const require = createRequire(import.meta.url); const jsdomPath = process.env.JSDOM_PATH || 'jsdom'; const { JSDOM, VirtualConsole } = require(jsdomPath);
const parse5 = require(require.resolve('parse5', { paths: [require.resolve(jsdomPath)] }));
const DIR = process.argv[2] || new URL("./fixtures/wire", import.meta.url).pathname; const R = new URL('../../', import.meta.url).pathname;
const kt = readFileSync(R + 'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt', 'utf8'); const vk = kt.slice(kt.indexOf('val VIDEO_KEYS = setOf('), kt.indexOf(')', kt.indexOf('val VIDEO_KEYS = setOf(') + 20)); const VIDEO_KEYS = new Set([...vk.matchAll(/"(\w+)"/g)].map(m => m[1]));
const PAY = '<style id="ytf-css">x{}</style><script id="ytf-js">window.__ran=1;window.__before=(window.__order||[]).length</script>';
function endTag(html) { const bom = 0; const doc = parse5.parse(html, { sourceCodeLocationInfo: true }); let h = null; const f = n => { if (n.nodeName === 'head') h = n; for (const c of n.childNodes || []) if (!h) f(c); }; f(doc); const et = h.sourceCodeLocation && h.sourceCodeLocation.endTag; const heads = []; const g = n => { if (n.sourceCodeLocation) { } for (const c of n.childNodes || []) g(c); }; return { et: et ? et.startOffset : null, imp: (!et && h.sourceCodeLocation && h.sourceCodeLocation.endOffset != null) ? h.sourceCodeLocation.endOffset : null, nchild: h.childNodes.length, names: [...new Set(h.childNodes.map(c => c.nodeName))].join(',') }; }
function jsStr(src, i) { // JS string literal at src[i] (quote), returns [value, endIndex]
  const q = src[i]; let out = ''; let j = i + 1;
  for (; j < src.length && src[j] !== q; j++) { if (src[j] !== '\\') { out += src[j]; continue; } const c = src[++j]; if (c === 'x') { out += String.fromCharCode(parseInt(src.substr(j + 1, 2), 16)); j += 2; } else if (c === 'u') { out += String.fromCharCode(parseInt(src.substr(j + 1, 4), 16)); j += 4; } else if (c === 'n') out += '\n'; else if (c === 't') out += '\t'; else if (c === 'r') out += '\r'; else out += c; }
  return [out, j];
}
function extract(html, v) {
  const m = new RegExp('(?:var\\s+)?(?:window\\[?[\'"]?)?' + v + '[\'"\\]]?\\s*=\\s*').exec(html); if (!m) return null; let i = m.index + m[0].length;
  if (html[i] === "'" || html[i] === '"') { try { return JSON.parse(jsStr(html, i)[0]); } catch { return null; } }
  if (html.startsWith('JSON.parse(', i)) { i += 11; try { return JSON.parse(jsStr(html, i)[0]); } catch { return null; } }
  if (html[i] !== '{') return null;
  let d = 0, q = false, esc = false, j = i; for (; j < html.length; j++) { const c = html[j]; if (q) { if (esc) esc = false; else if (c === '\\') esc = true; else if (c === '"') q = false; continue; } if (c === '"') q = true; else if (c === '{') d++; else if (c === '}') { d--; if (d === 0) break; } }
  try { return JSON.parse(html.slice(i, j + 1)); } catch { return null; }
}
function shapes(o) { const byKey = {}; const walk = (n, k) => { if (Array.isArray(n)) { for (const x of n) walk(x, k); return; } if (n && typeof n === 'object') { const has = n.videoId || (n.navigationEndpoint && n.navigationEndpoint.watchEndpoint) || (n.onTap && JSON.stringify(n.onTap).includes('watchEndpoint')) || (n.rendererContext && JSON.stringify(n.rendererContext).includes('watchEndpoint')); if (k && has) byKey[k] = (byKey[k] || 0) + 1; for (const [kk, v] of Object.entries(n)) walk(v, kk); } }; walk(o, null); return byKey; }
const rows = [];
for (const fn of readdirSync(DIR).filter(f => /\.html(\.gz)?$/.test(f)).sort()) {
  const raw = readFileSync(DIR + '/' + fn); const html = (fn.endsWith('.gz') ? require('node:zlib').gunzipSync(raw) : raw).toString('utf8'); const k = headClose(html); const o = endTag(html);
  const cls = o.et !== null ? (k === o.et ? 'A' : 'B') : (k === -1 ? 'C' : (o.imp !== null && k === o.imp ? 'E' : 'D'));
  const scripts = [...html.matchAll(/<script\b[^>]*>/gi)].map(m => ({ off: m.index, src: /\bsrc=/.test(m[0]) })); const before = scripts.filter(s => s.off < k);
  // e2e: instrument inline scripts to record order; page scripts run (inline only; external are not fetched)
  let n = 0; const inst = html.replace(/<script\b([^>]*)>/gi, (m, a) => /\bsrc=/.test(a) ? m : m + `(window.__order=window.__order||[]).push(${n++});`);
  const k2 = headClose(inst); const sp = splice(inst, PAY); const errs = []; const vc = new VirtualConsole(); vc.on('jsdomError', e => errs.push(String(e.message).slice(0, 80)));
  const dom = new JSDOM(Buffer.from(sp, 'utf8'), { contentType: 'text/html; charset=utf-8', url: 'https://www.youtube.com/', runScripts: 'dangerously', virtualConsole: vc });
  const w = dom.window, d = w.document; const css = d.getElementById('ytf-css'); const inHead = !!css && css.parentNode === d.head;
  const attrs = before.slice(0, 40).map(sc => html.slice(sc.off, html.indexOf('>', sc.off) + 1)).filter(t => /\bsrc=/.test(t)).map(t => (/\basync\b/.test(t) ? 'async' : /\bdefer\b/.test(t) ? 'defer' : 'BLOCKING')); const row = { extBeforeAttrs: attrs.join(','), fn, bytes: html.length, cls, replica: k, parse5End: o.et ?? o.imp, headKids: o.nchild, customStyle: (html.match(/<custom-style/g) || []).length, scriptsBeforePayload: before.length, extBefore: before.filter(s => s.src).length, scriptsTotal: scripts.length, inHead, ran: w.__ran === 1, pageInlineRunBeforePayload: w.__before, errs: [...new Set(errs)].length, std: d.compatMode };
  w.close();
  const idata = extract(html, 'ytInitialData'); row.ytInitialData = !!idata; if (idata) { const sh = shapes(idata); row.cards = Object.entries(sh).filter(([key]) => /(Renderer|ViewModel|Lockup)$/.test(key)).sort((a, b) => b[1] - a[1]).slice(0, 8).map(([key, c]) => `${key}${VIDEO_KEYS.has(key) ? '' : '(NOT in VIDEO_KEYS)'}:${c}`).join(' '); const miss = Object.entries(sh).filter(([key]) => !VIDEO_KEYS.has(key) && /(Renderer|ViewModel|Lockup)$/.test(key) && !/^(button|listItem|menu|toggle)/i.test(key)); row.topKeys = Object.keys(idata).join(','); row.bytesJson = JSON.stringify(idata).length; row.notInKeys = miss.map(([key, c]) => key + ':' + c).join(' '); }
  const dd = new JSDOM(html, { url: 'https://www.youtube.com/' }).window.document; const q = s => dd.querySelectorAll(s).length; row.dom = { 'ytd-rich-item': q('ytd-rich-item-renderer'), 'ytd-video-renderer': q('ytd-video-renderer'), 'ytd-compact-video': q('ytd-compact-video-renderer'), 'ytm-*item': q('ytm-rich-item-renderer, ytm-video-with-context-renderer, ytm-compact-video-renderer'), 'ytd-app': q('ytd-app'), 'ytm-app/mobile': q('ytm-app, ytm-browse') };
  rows.push(row);
}
// Assertions. The committed mobile set is pinned to the numbers measured in wire-capture-results.md (the fixtures never change); any other DIR gets the generic checks only.
const MEASURED = { // scriptsBeforePayload, blocking external scripts before it, inline page scripts that run before it, replica head end == parse5 end (class A)
  'mob-channel.html.gz': { scripts: 5, ext: 1, inline: 4, end: 3999 }, 'mob-home.html.gz': { scripts: 5, ext: 1, inline: 4, end: 3879 },
  'mob-search.html.gz': { scripts: 5, ext: 1, inline: 4, end: 3888 }, 'mob-watch.html.gz': { scripts: 5, ext: 1, inline: 4, end: 3414 },
  // desktop captures, measured by running this test on the committed files (the end offsets are of the committed, scrubbed files; the table in wire-capture-results.md was taken before scrubbing and has other offsets)
  'desk-search.html.gz': { scripts: 18, ext: 5, inline: 13, end: 871512 }, 'desk-watch.html.gz': { scripts: 16, ext: 3, inline: 13, end: 867168 } };
const COMMITTED = !process.argv[2]; let bad = 0;
const fail = (fn, why) => { bad++; console.log('FAIL ' + fn + ': ' + why); };
if (rows.length === 0) fail('(none)', 'no captured pages found in ' + DIR);
if (COMMITTED && rows.length !== Object.keys(MEASURED).length) fail('(set)', 'expected the ' + Object.keys(MEASURED).length + ' committed captures, found ' + rows.length);
for (const r of rows) {
  const before = bad;
  if (!r.inHead) fail(r.fn, 'payload style is not inside <head> after the splice');
  if (!r.ran) fail(r.fn, 'payload script did not run');
  if (r.std !== 'CSS1Compat') fail(r.fn, 'splice put the page in quirks mode: ' + r.std);
  if (r.cls !== 'A') fail(r.fn, 'replica head end differs from parse5 (class ' + r.cls + ')');
  if (r.replica !== r.parse5End) fail(r.fn, 'replica ' + r.replica + ' != parse5 ' + r.parse5End);
  if (!r.ytInitialData) fail(r.fn, 'ytInitialData not found or not parseable');
  if (COMMITTED) {
    const m = MEASURED[r.fn];
    if (!m) fail(r.fn, 'not in the measured table');
    else {
      if (r.scriptsBeforePayload !== m.scripts) fail(r.fn, 'scripts before payload ' + r.scriptsBeforePayload + ' want ' + m.scripts);
      if (r.extBefore !== m.ext) fail(r.fn, 'external scripts before payload ' + r.extBefore + ' want ' + m.ext);
      if (r.pageInlineRunBeforePayload !== m.inline) fail(r.fn, 'inline page scripts run before payload ' + r.pageInlineRunBeforePayload + ' want ' + m.inline);
      if (r.parse5End !== m.end) fail(r.fn, 'head end ' + r.parse5End + ' want ' + m.end);
    }
    if (r.customStyle !== 0) fail(r.fn, 'custom-style elements in the wire page: ' + r.customStyle);
    const cardKey = r.fn.startsWith('desk-') ? (/search/.test(r.fn) ? 'videoRenderer' : 'lockupViewModel') : 'videoWithContextRenderer'; // desktop pages use other shapes than mobile; all three are in VIDEO_KEYS
    if (/search|watch/.test(r.fn) && !new RegExp('(^| )' + cardKey + ':\\d+').test(r.cards || '')) fail(r.fn, 'no ' + cardKey + ' cards (in VIDEO_KEYS) found: ' + (r.cards || ''));
  }
  if (process.env.WIRE_VERBOSE) console.log(JSON.stringify(r));
  if (bad === before) console.log('PASS ' + r.fn);
}
console.log(bad ? 'FAIL wire-capture: ' + bad + ' problem(s)' : 'PASS wire-capture: ' + rows.length + ' pages');
process.exit(bad ? 1 : 0);
