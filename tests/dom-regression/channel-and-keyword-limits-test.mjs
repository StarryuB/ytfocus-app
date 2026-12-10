// Hostile / extreme keyword lists through the REAL injection path in jsdom: config JSON as Kotlin builds it (FilterConfig.toJson: Android org.json
// string escaping, then "<" -> \u003c; PageInjector: String.replace of the tokens), spliced into <script id="ytf-js"> of an HTML page that jsdom PARSES and runs.
// org.json (Android JSONStringer) escaping is a HAND TRANSLATION: \" \\ \/ \b \t \n \f \r, other <=0x1F as \u00xx, everything else raw (U+2028/2029 raw). Kotlin NOT RUN.
// RED = script syntax error / page error, code that ran outside the config (window.__pwn), literal keyword not matched, regex-meta keyword treated as regex, or a limit-size list that is slow / wrong.
// Run: node channel-and-keyword-limits-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM, VirtualConsole } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, ok, x) => { ok ? pass++ : fail++; if (!ok) console.log(' FAIL', n, x || ''); };
const esc = s => JSON.stringify(s).replace(/[\u0080-\uFFFF]/g, c => '\\u' + c.charCodeAt(0).toString(16).padStart(4, '0')).slice(0, 60);
function orgStr(s) { let o = '"'; for (const c of s) { const k = c.codePointAt(0);
  if (c === '"' || c === '\\' || c === '/') o += '\\' + c; else if (c === '\t') o += '\\t'; else if (c === '\b') o += '\\b'; else if (c === '\n') o += '\\n'; else if (c === '\r') o += '\\r'; else if (c === '\f') o += '\\f';
  else if (k <= 0x1f) o += '\\u' + k.toString(16).padStart(4, '0'); else o += c; } return o + '"'; }
const orgArr = a => '[' + a.map(orgStr).join(',') + ']';
const toJsonKt = (cfg) => ('{' + Object.entries(cfg).map(([k, v]) => orgStr(k) + ':' + orgArr(v)).join(',') + '}').replace(/</g, '\\u003c');
const lone = s => s.replace(/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(?<![\uD800-\uDBFF])[\uDC00-\uDFFF]/g, '\uFFFD'); // UTF-8 transport
const page = (cfgJson, cards) => {
  const script = js.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => cfgJson); // Kotlin String.replace is literal
  return `<!doctype html><html><head><style id="ytf-css"></style>\n<script id="ytf-js">${script}</script>\n</head><body><ytm-app>${cards}</ytm-app></body></html>`;
};
const card = (i) => `<ytm-compact-video-renderer id="c${i}"><a href="/watch?v=x${i}"><h3 class="media-item-headline"></h3></a></ytm-compact-video-renderer>`;
async function run(cfg, titles, opt = {}) {
  const errs = []; const vc = new VirtualConsole(); vc.on('jsdomError', e => errs.push(String(e && e.message || e).slice(0, 120)));
  const html = lone(page(toJsonKt(cfg), titles.map((_, i) => card(i)).join('')));
  const t0 = Date.now();
  const dom = new JSDOM(html.replace(/(<h3 class="media-item-headline">)<\/h3>/g, '$1</h3>'), { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'dangerously', pretendToBeVisual: true, virtualConsole: vc });
  const w = dom.window; w.addEventListener('error', e => errs.push('window error ' + e.message));
  titles.forEach((t, i) => { w.document.querySelector('#c' + i + ' h3').textContent = t; });
  await sleep(opt.wait || 200);
  const hidden = titles.map((_, i) => w.document.getElementById('c' + i).classList.contains('ytf-keyword-hidden'));
  const out = { hidden, errs, pwn: w.__pwn, ms: Date.now() - t0, styleOk: !!w.document.getElementById('ytf-css') }; w.close(); return out;
}
// 0. the template itself must not break out of <script>
check('injection.js has no "</script" or "<!--"', !/<\/script|<!--/i.test(js));
// 1. hostile literal keywords: each must (a) not break the script, (b) not run code, (c) hide a card whose title contains it
const H = ['"', "'", '\\', '\\"', '"; window.__pwn=1; //', '");window.__pwn=1;("', "'+(window.__pwn=1)+'", '</script>', '</SCRIPT><script>window.__pwn=1</script>', '<!--<script>', '<!--', '<script>window.__pwn=1</script>', '`${window.__pwn=1}`', '${1+1}', '\u2028', 'a\u2028b', 'a\u2029b', 'a\u0000b', 'a\u0001b', 'a\u007fb', 'a\u0085b', '__YTF_SELECTORS__', '__YTF_CONFIG__', '$&', '$1', '$$', '$`', "$'", '/', '//', '/*', '*/', '\\u0022', '\\x22', '\\n', '\ud800', 'x\udc00y', '\ud83d\ude00', '}', '};window.__pwn=1;{', ']', '],window.__pwn=1,[', '{"a":1}', 'a\\', '\\\\', '%s', '%', '&lt;', '&#x3c;', '\uFEFF', 'a\u200bb',
  '.', '.*', '*', '+', '?', '|', '[', '[a-', '(', '(?', ')', '(a|b)', '[ab]', 'a.b', 'a*b', 'a+b', '^a', '=a.b', '\\d', '\\w+', '(?i)a', '{2}', 'a{2,1}'];
const EMPTYNORM = new Set(['\u2028', '\uFEFF']); /* norm() leaves nothing: the keyword is dropped, like an empty line */
const cfgKw = { keywords: H.filter(h => !/^[=^]/.test(h) && !EMPTYNORM.has(h)), hideChannels: [], showKeywords: [], showChannels: [] };
const titles = cfgKw.keywords.map(k => lone('x ' + k + ' y'));
const r1 = await run(cfgKw, titles.concat(['zzz plain', 'axb', 'a x', 'a', 'b']), { wait: 400 });
check('hostile list: no page/script error', r1.errs.length === 0, r1.errs.join(' | '));
check('hostile list: no foreign code ran (window.__pwn)', r1.pwn === undefined, String(r1.pwn));
// the "a" keywords? H has no bare "a" so the control titles must stay visible unless a keyword (like ".", "(", "?") is contained in them
let mism = 0; cfgKw.keywords.forEach((k, i) => { const nk = k.normalize('NFKC'); const want = true; if (!r1.hidden[i]) { mism++; check('literal keyword hides its card: ' + esc(k), false, 'visible'); } else pass++; });
check('plain control "zzz plain" visible', r1.hidden[titles.length] === false); check('"axb" visible (a.b, a*b, [ab] are not regexes)', r1.hidden[titles.length + 1] === false);
check('"a x" visible', r1.hidden[titles.length + 2] === false);
console.log('hostile keywords:', cfgKw.keywords.length, 'mismatch', mism, 'errs', r1.errs.length);
// 1b. each hostile keyword ALONE in a fresh page (a bad entry must not be hidden behind the others), regex-meta negative controls
let alone = 0;
for (const k of cfgKw.keywords) { alone++; const r = await run({ keywords: [k], hideChannels: [k], showKeywords: [], showChannels: [] }, [lone('x ' + k + ' y'), 'qqq'], { wait: 60 });
  if (r.errs.length || r.pwn !== undefined || !r.hidden[0] || (r.hidden[1] && !/^(\.|\*|\+|\?|\||\(|\)|\[|\^|\\|\{|\}|\$|%|'|"|\/|\]|`|&|;)*$/.test(k))) check('alone ' + esc(k), false, JSON.stringify({ errs: r.errs, pwn: r.pwn, h: r.hidden })); else pass++; }
console.log('alone pages:', alone);
const neg = [['a.b', 'axb'], ['a*b', 'aab'], ['a+b', 'aab'], ['[ab]', 'a'], ['(a|b)', 'a'], ['.*', 'zzz'], ['\\d', '5'], ['\\w+', 'abc'], ['a{2}', 'aa'], ['=a.b', 'a b'], ['^a.', 'abc'], ['a|b', 'a'], ['?', 'zzz'], ['*', 'zzz'], ['.', 'zzz']];
for (const [k, t] of neg) { const r = await run({ keywords: [k], hideChannels: [], showKeywords: [], showChannels: [] }, [t], { wait: 60 }); check('regex-meta literal: ' + esc(k) + ' must not hide ' + esc(t), r.hidden[0] === false && !r.errs.length); }
// 2. limits: 2000 lines x 200 chars (box limit), compiled list cap 256 KiB chars (+3 per line), 20000 short lines, 1-char lines, 4 lists at once
const rnd = (() => { let s = 12345; return () => (s = (s * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff; })();
const word = n => { let o = ''; while (o.length < n) o += String.fromCharCode(97 + Math.floor(rnd() * 26)); return o; };
const big = Array.from({ length: 2000 }, () => word(200));
const sets = [['2000 lines x 200 chars', big], ['20000 lines x 10 chars (MAX_COMPILED)', Array.from({ length: 20000 }, () => word(10))], ['256KiB budget of 200-char lines', big.slice(0, 1300)]];
for (const [nm, list] of sets) {
  const last = list[list.length - 1], first = list[0];
  const r = await run({ keywords: list, hideChannels: list.slice(0, 500), showKeywords: [], showChannels: [] }, ['t ' + first + ' t', 't ' + last + ' t', 'unrelated video title', last.slice(0, 199)], { wait: 800 });
  check(nm + ': no error', !r.errs.length, r.errs.join('|')); check(nm + ': first and last keyword hide', r.hidden[0] && r.hidden[1], JSON.stringify(r.hidden)); check(nm + ': unrelated title visible', !r.hidden[2], JSON.stringify(r.hidden)); check(nm + ': time ' + r.ms + ' ms < 8000', r.ms < 8000);
  console.log(' ', nm, 'ms', r.ms, 'page chars', page(toJsonKt({ keywords: list }), '').length);
}
// 2b. one-character lines
let r = await run({ keywords: ['a'], hideChannels: [], showKeywords: [], showChannels: [] }, ['banana', 'xyz'], { wait: 80 }); check('1-char keyword "a" (contains) hides banana, not xyz', r.hidden[0] && !r.hidden[1] && !r.errs.length, JSON.stringify(r));
r = await run({ keywords: ['=a', '^b', '\u0111'], hideChannels: ['x'], showKeywords: [], showChannels: [] }, ['a b', 'a1', 'bcd', 'dong', 'zzz'], { wait: 80 }); check('1-char =a, ^b, \u0111', r.hidden[0] && !r.hidden[1] && r.hidden[2] && r.hidden[3] && !r.hidden[4] && !r.errs.length, JSON.stringify(r.hidden));
// 2c. 100 topics worth of hostile lines (100 x 200 lines) in one list
const hostile = Array.from({ length: 20000 }, (_, i) => ['"', '\\', '</script>', '.*', '[', '\u2028x'][i % 6] + word(6) + i);
r = await run({ keywords: hostile, hideChannels: [], showKeywords: [], showChannels: [] }, ['t ' + hostile[19999] + ' t', 't ' + hostile[0] + ' t', 'nothing'], { wait: 800 }); check('20000 hostile lines: no error, hits work', !r.errs.length && r.pwn === undefined && r.hidden[0] && r.hidden[1] && !r.hidden[2], JSON.stringify({ e: r.errs, h: r.hidden, ms: r.ms })); console.log('  20000 hostile ms', r.ms);
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail ? 1 : 0);
