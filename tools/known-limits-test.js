// Pins the numbers in docs/KNOWN_LIMITS.md and docs/KNOWN_LIMITS.vi.md to the Kotlin constants. Run from the repo root: node tools/known-limits-test.js
// Text only, no build. Heap-tier values are computed here from the same formulas as HeapCap.cap, TcpBridge.flowLimit and TcpBridge.upWindow.
const fs = require('fs'), path = require('path');
const root = process.cwd();
const rd = f => fs.readFileSync(path.join(root, f), 'utf8');
const J = 'app/src/main/java/com/ytfocus/app/';
let fail = 0, ok = 0;
function check(name, cond, detail) { if (cond) { ok++; console.log('ok   ' + name); } else { fail++; console.log('FAIL ' + name + (detail ? ': ' + detail : '')); } }
function num(file, re) { const m = rd(J + file).match(re); if (!m) { check('code constant ' + file + ' ' + re, false, 'pattern not found'); return null; } return Number(m[1].replace(/[_,]/g, '')); }
const MiB = 1024 * 1024;
const DOCS = { en: rd('docs/KNOWN_LIMITS.md'), vi: rd('docs/KNOWN_LIMITS.vi.md') };
function pin(name, value, en, vi) {
  if (value === null || Number.isNaN(value)) return;
  for (const [lang, make] of [['en', en], ['vi', vi]]) { if (!make) continue; const p = make(value); check(name + ' = ' + value + ' in KNOWN_LIMITS' + (lang === 'vi' ? '.vi' : '') + '.md', DOCS[lang].includes(p), 'expected the text: ' + p); }
}
// DoH list sizes
const doh = rd(J + 'vpn/DohBlock.kt').replace(/\/\*[\s\S]*?\*\//g, '');
const names = (doh.slice(doh.indexOf('val NAMES'), doh.indexOf('private fun ip')).match(/"[^"]+"/g) || []).length;
const ips = (doh.slice(doh.indexOf('private val IPS'), doh.indexOf('fun isDohName')).match(/ip\(\d+, ?\d+, ?\d+, ?\d+\)/g) || []).length;
pin('DoH names', names, n => n + ' well-known DoH host names', n => 'Chỉ chặn ' + n + ' tên DoH');
pin('DoH addresses', ips, n => n + ' well-known addresses', n => n + ' địa chỉ phổ biến');
// Other numbers
pin('filters.json MAX_BYTES', num('inject/FilterList.kt', /MAX_BYTES = ([\d_]+)/), n => 'limited to ' + n.toLocaleString('en-US') + ' bytes');
pin('MAX_CHUNKED MiB', num('proxy/Http1.kt', /MAX_CHUNKED = (\d+)L \* 1024 \* 1024/), n => 'grows past ' + n + ' MiB is not held in memory');
pin('STREAM_REQ_MIN MiB', num('proxy/Http1.kt', /STREAM_REQ_MIN = (\d+)L \* 1024 \* 1024/), n => 'Content-Length over ' + n + ' MiB');
const rw = num('proxy/Http1.kt', /MAX_REWRITE = (\d+) \* 1024 \* 1024/), rj = num('proxy/Http1.kt', /MAX_REWRITE_JSON = (\d+) \* 1024 \* 1024/);
pin('MAX_REWRITE MiB', rw, n => 'HTML page over ' + n + ' MiB');
pin('MAX_REWRITE_JSON MiB', rj, n => 'JSON answer over ' + n + ' MiB');
const hf = num('proxy/Http1.kt', /HTML_MEM_FACTOR = (\d+)L/), jf = num('proxy/Http1.kt', /JSON_MEM_FACTOR = (\d+)L/);
const tail = num('proxy/Http1.kt', /object TailBudget[\s\S]{0,600}?var LIMIT = (\d+)L \* 1024/);
const cap = (c, per, heapMiB) => { const h = heapMiB * MiB; const room = (h < 128 * MiB ? h / 3 : Math.floor(h / 5) * 2) - tail * MiB; return room <= 0 ? 0 : Math.min(c * MiB, room / per) / MiB; };
if (rw && rj && hf && jf && tail) {
  const f1 = x => (Math.floor(x * 10) / 10).toFixed(1);
  pin('HTML cap at 128 MiB', f1(cap(rw, hf + 1, 128)), n => 'about ' + n + ' MiB for HTML');
  pin('JSON cap at 128 MiB', f1(cap(rj, jf + 1, 128)), n => n.length ? 'and ' + n + ' MiB for JSON' : '');
  const thr = Math.ceil((rw * (hf + 1) + tail) / 0.4);
  pin('heap below which caps shrink (MiB, rounded to 5)', Math.round(thr / 5) * 5, n => 'under about ' + n + ' MiB');
  check('cap is the constant at 256 MiB', cap(rw, hf + 1, 256) === rw && cap(rj, jf + 1, 256) === rj);
}
pin('heap fraction', 40, n => 'more than ' + n + '% of the heap');
const flows = num('vpn/TcpBridge.kt', /MAX_FLOWS = (\d+)/);
const fl = h => Math.min(flows, Math.max(32, flows - Math.floor(3 * (flows - h) / 2)));
const win = h => Math.min(65535, Math.max(16384, Math.floor(h * MiB / 4096)));
if (flows) {
  pin('flows at 128 MiB', fl(128), n => 'at most ' + n + ' TCP connections');
  pin('window at 128 MiB', win(128) / 1024, n => 'uploads use a ' + n + ' KiB window');
  pin('flows at 96 MiB', fl(96), n => 'at 96 MiB: ' + n + ' connections');
  pin('window at 96 MiB', win(96) / 1024, n => 'and a ' + n + ' KiB window)');
  check('no limit at 256 MiB', fl(256) === flows && win(256) === 65535);
}
pin('ORIGIN_HANDSHAKE_MS s', (num('proxy/OriginPool.kt', /ORIGIN_HANDSHAKE_MS = ([\d_]+)L/) || 0) / 1000, n => 'has a ' + n + '-second deadline (ORIGIN_HANDSHAKE_MS)', n => 'hạn chót ' + n + ' giây (ORIGIN_HANDSHAKE_MS)');
pin('watchdog INTERVAL_MS s', (num('vpn/Watchdog.kt', /INTERVAL_MS = ([\d_]+)L/) || 0) / 1000, n => 'every ' + n + ' seconds');
pin('Undo WINDOW_MS s', (num('ui/TopicsUi.kt', /WINDOW_MS = ([\d_]+)L?/) || 0) / 1000, n => 'Undo lasts ' + n + ' seconds');
pin('DoT port', num('vpn/TcpBridge.kt', /sPort == (853)\b/), n => 'Only port ' + n + ' is handled');
// Citations in the doc must still point at the code they name
for (const [lang, t] of Object.entries(DOCS)) {
  const L = rd(J + 'proxy/Http1.kt').split('\n');
  const a = /Http1\.kt:(\d+), Http1\.kt:(\d+)/.exec(t);
  check('KNOWN_LIMITS ' + lang + ' Http1.kt citations found', !!a);
  if (a) { check('Http1.kt:' + a[1] + ' is the pool borrow try (' + lang + ')', /try \{/.test(L[a[1] - 1]) && /pool\.borrow/.test(L.slice(a[1] - 1, a[1] + 3).join('\n'))); check('Http1.kt:' + a[2] + ' is the 502 on a failed retry (' + lang + ')', /badGateway/.test(L[a[2] - 1])); }
}
console.log((fail ? 'FAILED ' : 'PASSED ') + ok + ' ok, ' + fail + ' fail');
process.exit(fail ? 1 : 0);
