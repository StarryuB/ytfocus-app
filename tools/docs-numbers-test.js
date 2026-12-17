// Pins numbers that appear in 2+ docs to the constants in app/src/main. Run from the repo root: node tools/docs-numbers-test.js
// Reads text only (no build). Each pin looks for the NUMBER next to a unit or a constant name, not for a whole sentence, so a reworded sentence does not turn it red.
// Rule: a pair of docs in two languages must show the same number. Units are given for each language; a line anchor (watchdog, lockdown, RebuildGate) keeps the number tied to its subject.
const fs = require('fs'), path = require('path');
const root = process.cwd();
const rd = f => fs.readFileSync(path.join(root, f), 'utf8');
const J = 'app/src/main/java/com/ytfocus/app/';
let fail = 0, ok = 0;
function check(name, cond, detail) { if (cond) { ok++; console.log('ok   ' + name); } else { fail++; console.log('FAIL ' + name + (detail ? ': ' + detail : '')); } }
function codeNum(file, re) {
  const m = rd(file).match(re);
  if (!m) { check('code constant found ' + file + ' ' + re, false, 'pattern not found'); return null; }
  return Number(m[1].replace(/[_,]/g, ''));
}
function docHas(file, phrase) { return rd(file).includes(phrase); }
function pin(name, value, docs) {
  if (value === null || Number.isNaN(value)) return;
  for (const [file, make] of docs) {
    const phrase = make(value);
    check(name + ' = ' + value + ' in ' + file, docHas(file, phrase), 'expected the text: ' + phrase);
  }
}

// Number-near-unit pin. entry = [file, {unit, anchor, id}]. id: a constant name with the number within 4 non-letters after it (MAX_FLOWS 256, MAX_FLOWS (256)).
// Otherwise the number plus unit must be on one line that also matches anchor (when given). The number is not part of a longer number.
function numIn(file, value, o) {
  const N = String(value).replace(/\B(?=(\d{3})+(?!\d))/g, '[.,]?');
  const txt = rd(file);
  if (o.id) return new RegExp(o.id + '[^\\p{L}\\d]{0,4}(?<![\\d.,])' + N + '(?![\\d]|[.,]\\d)', 'u').test(txt);
  const re = new RegExp('(?<![\\d.,])' + N + '\\s*(?:' + o.unit + ')(?![\\p{L}\\d])', 'iu'), an = o.anchor ? new RegExp(o.anchor, 'i') : null;
  return txt.split('\n').some(l => re.test(l) && (!an || an.test(l)));
}
function pinNum(name, value, docs) {
  if (value === null || Number.isNaN(value)) return;
  for (const [file, o] of docs) check(name + ' = ' + value + ' in ' + file, numIn(file, value, o), 'no ' + (o.id ? 'constant ' + o.id + ' next to ' : (o.unit + ' after ')) + value + (o.anchor ? ' on a line with ' + o.anchor : ''));
}
// Config toggles
const cfg = rd(J + 'inject/FilterConfig.kt');
const ctor = cfg.slice(cfg.indexOf('data class Config'));
const decl = [...ctor.matchAll(/^\s*val (\w+): Boolean = (true|false),?/gm)];
const toggles = decl.length, defOn = decl.filter(m => m[2] === 'true').length;
pinNum('toggle count', toggles, [['docs/GUIDE.md', { unit: 'toggles' }], ['docs/en-docs-audit.md', { unit: 'toggles' }]]);
/* docs/RELEASE_NOTES_1.0.md describes a build that shipped, not this tree: the published v1.0 asset has 29 toggles
   (whitelistOn, the 30th field in Config today, is not in its classes.dex - checked 2026-12-17), so it is pinned to
   that number and not to the current code's. */
pinNum('toggle count (v1.0 asset)', 29, [['docs/RELEASE_NOTES_1.0.md', { unit: 'toggles' }]]);
pinNum('default-on count', defOn, [['docs/GUIDE.md', { unit: 'on by default' }], ['docs/en-docs-audit.md', { unit: 'default-on' }]]);
// Limits
const flows = codeNum(J + 'vpn/TcpBridge.kt', /MAX_FLOWS = (\d+)/);
const tunnels = codeNum(J + 'proxy/SlowGuards.kt', /MAX_TUNNELS = (\d+)/);
const mitm = codeNum(J + 'proxy/SlowGuards.kt', /MAX_MITM_SESSIONS = (\d+)/);
const udp = codeNum(J + 'vpn/YtVpnService.kt', /MAX_UDP_FLOWS = (\d+)/);
const dnsT = codeNum(J + 'vpn/YtVpnService.kt', /DNS_THREADS = (\d+)/);
const dnsQ = codeNum(J + 'vpn/YtVpnService.kt', /DNS_QUEUE = (\d+)/);
pinNum('MAX_FLOWS', flows, [['docs/MEMORY.md', { id: 'MAX_FLOWS' }], ['docs/THREADS.md', { id: 'MAX_FLOWS' }], ['docs/GUIDE.md', { unit: 'handler threads' }]]);
pinNum('MAX_TUNNELS', tunnels, [['docs/MEMORY.md', { id: 'MAX_TUNNELS' }], ['docs/THREADS.md', { id: 'MAX_TUNNELS' }]]);
pinNum('MAX_MITM_SESSIONS', mitm, [['docs/MEMORY.md', { id: 'MAX_MITM_SESSIONS' }]]);
pinNum('MAX_UDP_FLOWS', udp, [['docs/MEMORY.md', { id: 'MAX_UDP_FLOWS' }], ['docs/THREADS.md', { id: 'MAX_UDP_FLOWS' }]]);
pinNum('DNS threads', dnsT, [['docs/MEMORY.md', { unit: 'threads', anchor: 'DNS' }], ['docs/THREADS.md', { id: 'DNS_THREADS' }]]);
pinNum('DNS queue', dnsQ, [['docs/MEMORY.md', { unit: 'queued|queue', anchor: 'DNS' }]]);
if (tunnels !== null && mitm !== null) { const h = codeNum(J + 'proxy/SlowGuards.kt', /MAX_HANDLER_THREADS = MAX_TUNNELS \+ MAX_MITM_SESSIONS \+ (\d+)/); if (h !== null) pinNum('MAX_HANDLER_THREADS', tunnels + mitm + h, [['docs/MEMORY.md', { id: 'MAX_HANDLER_THREADS' }], ['docs/THREADS.md', { id: 'MAX_HANDLER_THREADS' }]]); }
// Topics and keyword lines
pinNum('MAX_TOPICS', codeNum(J + 'inject/Topics.kt', /MAX_TOPICS = (\d+)/), [['docs/GUIDE.md', { unit: 'topics' }]]);
const lines = codeNum(J + 'inject/KeywordText.kt', /MAX_LINES = (\d+)/);
pinNum('MAX_LINES', lines, [['docs/GUIDE.md', { unit: 'lines' }], ['docs/RC_CHECKLIST.md', { unit: 'lines' }], ['docs/device-checks.md', { unit: 'lines' }]]);
// Budgets
const mib = 1024 * 1024;
const body = rd(J + 'proxy/Http1.kt'), bb = body.match(/object BodyBudget[\s\S]{0,600}?var LIMIT = (\d+)L \* 1024/), tb = body.match(/object TailBudget[\s\S]{0,600}?var LIMIT = (\d+)L \* 1024/);
check('BodyBudget/TailBudget found', !!bb && !!tb);
if (bb) pinNum('BodyBudget', Number(bb[1]), [['docs/MEMORY.md', { unit: 'MiB', anchor: 'BodyBudget' }]]);
if (tb) pinNum('TailBudget', Number(tb[1]), [['docs/MEMORY.md', { unit: 'MiB', anchor: 'TailBudget' }]]);
pinNum('MAX_REWRITE MiB', codeNum(J + 'proxy/Http1.kt', /MAX_REWRITE = (\d+) \* 1024 \* 1024/), [['docs/MEMORY.md', { unit: 'MiB', anchor: 'MAX_REWRITE\\b(?!_)' }]]);
pinNum('MAX_REWRITE_JSON MiB', codeNum(J + 'proxy/Http1.kt', /MAX_REWRITE_JSON = (\d+) \* 1024 \* 1024/), [['docs/MEMORY.md', { unit: 'MiB', anchor: 'MAX_REWRITE_JSON' }]]);
// Times
const rb = codeNum(J + 'vpn/RebuildGate.kt', /RESTART_MS = ([\d_]+)L/);
if (rb !== null) pinNum('rebuild restart seconds', rb / 1000, [['docs/RESTART_PATHS.md', { unit: 's', anchor: 'rebuild' }]]);
const run = codeNum(J + 'vpn/Watchdog.kt', /RUNNING_MS = (\d+) \* 60_000L/);
pinNum('watchdog running tick minutes', run, [['docs/GUIDE.md', { unit: 'minutes?', anchor: 'watchdog' }], ['docs/RISKS.md', { unit: 'minutes?', anchor: 'watchdog' }]]);
const lk = codeNum(J + 'vpn/Watchdog.kt', /INTERVAL_MS = ([\d_]+)L/);
if (lk !== null) pinNum('watchdog down/lockdown interval seconds', lk / 1000, [['docs/RISKS.md', { unit: 's', anchor: 'lockdown' }]]);
const dnsMs = codeNum(J + 'vpn/DnsUpstream.kt', /totalMs: Long = (\d+)/);
if (dnsMs !== null) pinNum('DNS upstream total seconds', dnsMs / 1000, [['docs/TIMEOUTS.md', { unit: 's', anchor: 'total' }]]);
console.log((fail ? 'FAILED ' : 'PASSED ') + ok + ' ok, ' + fail + ' fail');
process.exit(fail ? 1 : 0);
