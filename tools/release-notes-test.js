// Pins numbers and quoted app strings in docs/RELEASE_NOTES_1.0(.vi).md and docs/RELEASE_NOTES_1.39(.vi).md to the Kotlin constants and values/strings.xml.
// Run from the repo root: node tools/release-notes-test.js. Text only, no build. Reads the code, not a device.
const fs = require('fs'), path = require('path');
const root = process.cwd();
const rd = f => fs.readFileSync(path.join(root, f), 'utf8');
const J = 'app/src/main/java/com/ytfocus/app/';
let fail = 0, ok = 0;
function check(name, cond, detail) { if (cond) { ok++; console.log('ok   ' + name); } else { fail++; console.log('FAIL ' + name + (detail ? ': ' + detail : '')); } }
function num(file, re) { const m = rd(J + file).match(re); if (!m) { check('code constant ' + file + ' ' + re, false, 'pattern not found'); return null; } return Number(m[1].replace(/[_,]/g, '')); }
const N = { en10: rd('docs/RELEASE_NOTES_1.0.md'), vi10: rd('docs/RELEASE_NOTES_1.0.vi.md'), en39: rd('docs/RELEASE_NOTES_1.39.md'), vi39: rd('docs/RELEASE_NOTES_1.39.vi.md') };
function has(name, which, phrase) { check(name + ' [' + which + ']', N[which].includes(phrase), 'expected the text: ' + phrase); }
// 1. MitmFailPolicy: 3 failures in 5 minutes, pause 5 minutes, then 10, 20, 40, 60
const thr = num('proxy/MitmFailPolicy.kt', /threshold: Int = (\d+)/), win = num('proxy/MitmFailPolicy.kt', /windowMs: Long = (\d+) \* 60_000/), tun = num('proxy/MitmFailPolicy.kt', /tunnelMs: Long = (\d+) \* 60_000/);
const sh = num('proxy/MitmFailPolicy.kt', /tunnelMs shl minOf\(n, (\d+)\)/);
const capX = (rd(J + 'proxy/MitmFailPolicy.kt').match(/minOf\(tunnelMs shl minOf\(n, \d+\), (\d+) \* tunnelMs\)/) || [, null])[1];
check('pause cap is 12 x tunnelMs', capX === '12', String(capX));
if (thr && win && tun && sh !== null) {
  const steps = []; for (let n = 0; n <= 4; n++) steps.push(Math.min(tun * (2 ** Math.min(n, sh)), 12 * tun));
  check('pause steps are 5, 10, 20, 40, 60 minutes', JSON.stringify(steps) === JSON.stringify([5, 10, 20, 40, 60]), steps.join(','));
  has('MitmFail first pause and escalation', 'en10', 'After ' + thr + ' failed TLS handshakes in ' + win + ' minutes for one host, the filter lets that host through unfiltered for ' + tun + ' minutes (then 10, 20, 40 and 60 minutes while the failures continue)');
  has('MitmFail first pause and escalation', 'vi10', 'Sau ' + thr + ' lần bắt tay TLS thất bại trong ' + win + ' phút cho một máy chủ, bộ lọc để máy chủ đó đi qua không lọc trong ' + tun + ' phút (rồi 10, 20, 40 và 60 phút nếu lỗi vẫn tiếp diễn)');
  has('MitmFail known-limit line', 'en10', 'After ' + thr + ' failed TLS handshakes in ' + win + ' minutes for one host the filter lets that host through unfiltered for ' + tun + ' minutes (then 10, 20, 40 and 60 minutes while the failures continue)');
  has('MitmFail known-limit line', 'vi10', 'Sau ' + thr + ' lần bắt tay TLS thất bại trong ' + win + ' phút cho một máy chủ, bộ lọc cho máy chủ đó đi qua mà không lọc trong ' + tun + ' phút (rồi 10, 20, 40 và 60 phút nếu lỗi vẫn tiếp diễn)');
}
// 2. UDP NAT table (1.39)
const flows = num('vpn/YtVpnService.kt', /MAX_UDP_FLOWS = (\d+)/), idle = num('vpn/YtVpnService.kt', /UDP_IDLE_MS = ([\d_]+)L/);
const perSrcMin = num('vpn/UdpNat.kt', /maxPerSrc: Int = maxOf\((\d+), maxFlows \/ \d+\)/), perSrcDiv = num('vpn/UdpNat.kt', /maxPerSrc: Int = maxOf\(\d+, maxFlows \/ (\d+)\)/);
const back = num('vpn/UdpNat.kt', /failBackoffMs: Long = ([\d_]+)/), memo = num('vpn/UdpNat.kt', /maxFailMemo: Int = (\d+)/), sweep = num('vpn/YtVpnService.kt', /sweep\(System\.currentTimeMillis\(\)\) \} \}, (\d+), \d+, java\.util\.concurrent\.TimeUnit\.SECONDS/);
if (flows && idle && perSrcMin && perSrcDiv && back && memo && sweep) {
  const per = Math.max(perSrcMin, Math.floor(flows / perSrcDiv));
  has('UDP NAT numbers', 'en39', '(' + flows + ' flows, LRU, ' + per + ' per source, ' + back / 1000 + ' s failure back-off with a ' + memo + '-entry memo, ' + idle / 1000 + ' s idle swept every ' + sweep + ' s)');
  has('UDP NAT numbers', 'vi39', '(' + flows + ' luồng, LRU, ' + per + ' luồng mỗi nguồn, lùi ' + back / 1000 + ' giây khi lỗi với bộ nhớ ' + memo + ' mục, nhàn rỗi ' + idle / 1000 + ' giây quét mỗi ' + sweep + ' giây');
}
// 3. Restart and stall timings (1.39)
const r3 = num('vpn/RebuildGate.kt', /RESTART_MS = ([\d_]+)L/) / 1000, wi = num('vpn/Watchdog.kt', /INTERVAL_MS = ([\d_]+)L/) / 60000, wmax = num('vpn/Watchdog.kt', /MAX_MS = (\d+) \* 60_000L/);
const seq = []; for (let d = 1; d <= 5; d++) seq.push(Math.min(wmax, wi * 2 ** (d - 1)));
has('restart back-off', 'en39', 'first restart after ' + r3 + ' s, then ' + seq.slice(0, 4).join(', ') + ', ' + seq[4] + ' minutes');
has('upload stall to origin', 'en39', 'the upload to the origin after ' + num('proxy/Http1.kt', /uploadIdleMs: Long = ([\d_]+)/) / 1000 + ' s');
has('TCP upload pump stall', 'en39', "the filter's own TCP upload pump after " + num('vpn/TcpBridge.kt', /upStallMs = ([\d_]+)L/) / 1000 + ' s');
// 4. Numbers in 1.0 notes
has('plain relay read timeout', 'en10', 'Plain relay has a ' + num('proxy/PlainRelay.kt', /PLAIN_READ_TIMEOUT_MS = ([\d_]+)/) / 1000 + ' s read timeout');
has('tunnel cap', 'en10', 'Tunnel cap ' + num('proxy/SlowGuards.kt', /MAX_TUNNELS = (\d+)/));
has('offline backoff', 'en10', 'Offline filter-list fetch backs off ' + num('inject/FilterList.kt', /OFFLINE_RETRY_MS = (\d+)L \* 60 \* 1000/) / 60 + ' h');
has('rewrite caps', 'en10', '(' + num('proxy/Http1.kt', /MAX_REWRITE = (\d+) \* 1024 \* 1024/) + ' MiB for HTML, ' + num('proxy/Http1.kt', /MAX_REWRITE_JSON = (\d+) \* 1024 \* 1024/) + ' MiB for JSON)');
has('exact alarm intervals', 'en10', 'every ' + num('vpn/Watchdog.kt', /RUNNING_MS = (\d+) \* 60_000L/) + ' minutes while the filter runs, every ' + wi * 60 + ' seconds');
const cfg = rd(J + 'inject/FilterConfig.kt'), ctor = cfg.slice(cfg.indexOf('data class Config'));
check('hideInapt on by default, hideInaptShelves off by default (1.0 notes)', /val hideInapt: Boolean = true/.test(ctor) && /val hideInaptShelves: Boolean = false/.test(ctor) && N.en10.includes('"Unrelated results" toggle is on by default') && N.en10.includes('(hideInaptShelves) is off by default'));
// 4b. Behaviour claims of the 1.0 notes pinned to code text
{ const svc = rd(J + 'vpn/YtVpnService.kt');
  check('DNS upstream order 8.8.8.8 then 1.1.1.1, then the network servers (1.0 notes)', /UPSTREAM_DNS = listOf\("8\.8\.8\.8", "1\.1\.1\.1"\)/.test(svc) && /DnsUpstream\(UPSTREAM_DNS, systemServers = /.test(svc) && N.en10.includes('8.8.8.8, then 1.1.1.1, then the network\'s own servers') && N.vi10.includes('8.8.8.8, rồi 1.1.1.1, rồi DNS của chính mạng'));
  const dns = rd(J + 'vpn/DnsUtil.kt'), nd = dns.slice(dns.indexOf('fun nodataFor'));
  check('AAAA (type 28) for a YouTube name gets NODATA (1.0 notes)', /qtype == 28/.test(nd) && /YtIpSet\.isYtName\(n\)/.test(nd) && /resp\[2\] = 0x81\.toByte\(\); resp\[3\] = 0x80\.toByte\(\)/.test(nd) && N.en10.includes('IPv6 lookups for YouTube names get "no address"') && N.vi10.includes('Truy vấn IPv6 cho tên YouTube được trả lời "không có địa chỉ"'));
  const ys = rd(J + 'vpn/YtIpSet.kt');
  check('QUIC block entry lives 24 h per address (1.0 notes)', /ttlCapMs: Long = 24 \* 3_600_000L/.test(ys) && /ttlFloorMs: Long = 24 \* 3_600_000L/.test(ys) && /ICMP port-unreachable/.test(rd(J + 'vpn/YtVpnService.kt')) && N.en10.includes('(for 24 hours per address)') && N.vi10.includes('(24 giờ mỗi địa chỉ)'));
  const h1 = rd(J + 'proxy/Http1.kt');
  check('CSP header dropped only when stripCsp: injected HTML true, other responses false (1.0 notes)', /name in SKIP_RESP && \(stripCsp \|\| !name\.startsWith\("content-security-policy"\)\)/.test(h1) && /stripCsp = isInjectableType\(header\(respHeaders, "content-type"\)\)/.test(h1) && /clientResponseHeaders\(respHeaders, stripCsp = false/.test(h1) && N.en10.includes('removes this header only on YouTube HTML it injects code into') && N.vi10.includes('chỉ gỡ header này trên HTML của YouTube mà nó chèn mã vào')); }
check('bundled filter list version (1.0 notes)', N.en10.includes('bundled filter list in this build is version ' + JSON.parse(rd('filters/filters.json')).version + '.') && N.vi10.includes('phiên bản ' + JSON.parse(rd('filters/filters.json')).version + '.'));
check('lockdown notification after 3 down ticks (1.0 notes)', /AFTER = 3\b/.test(rd(J + 'vpn/AlwaysOn.kt')) && N.en10.includes('after 3 failed restarts the app posts a notification'));
check('29 toggles (1.0 notes)', [...ctor.matchAll(/^\s*val (\w+): Boolean = (true|false),?/gm)].length === 29 && N.en10.includes('29 toggles'));
check('certificate limited to youtube.com (Name Constraints)', /CA_PERMITTED_DNS = "youtube\.com"/.test(rd(J + 'proxy/Certs.kt')) && N.en10.includes('limited to youtube.com by a Name Constraints extension'));
check('filter list signature is ECDSA P-256 over SHA-256', /SHA256withECDSA/.test(rd(J + 'inject/FilterList.kt')) && N.en10.includes('ECDSA P-256'));
check('proxy auth header name', new RegExp('HEADER = "' + (N.en10.match(/\(the (X-YTF-Auth) header\)/) || [, '?'])[1] + '"').test(rd(J + 'proxy/ProxyAuth.kt')));
// 5. Quoted app strings
const xml = rd('app/src/main/res/values/strings.xml');
const res = k => { const m = xml.match(new RegExp('<string name="' + k + '"[^>]*>([\\s\\S]*?)</string>')); return m ? m[1].replace(/\\'/g, "'").replace(/\\"/g, '"').replace(/&amp;/g, '&') : null; };
for (const [k, doc] of [['home_canary', 'en10'], ['attn_cert_untrusted', 'en10'], ['browser_missing', 'en10'], ['browser_get', 'en10'], ['attn_battery', 'en10'], ['attn_data_saver', 'en10']]) { const v = res(k); check('RELEASE_NOTES_1.0 quotes ' + k, v !== null && N[doc].includes(v.replace(/\.$/, '')), String(v)); }
check('status_page_skipped quoted with N', N.en10.includes('"' + (res('status_page_skipped') || '?').replace('%1$d', 'N') + '"'));
check('status_json_skipped quoted', N.en10.includes('"Filtering skipped: N response(s)"') && /Filtering skipped: %1\$d response/.test(xml));
for (const k of ['alert_browser_title', 'alert_ipv6_title', 'alert_lockdown_title']) check('RELEASE_NOTES_1.39 quotes ' + k, N.en39.includes('"' + res(k) + '"'), String(res(k)));
check('filters_updated quoted (1.39)', N.en39.includes('"' + res('filters_updated') + '"'));
// 6. Audit docs named in 1.39 exist
for (const d of ['THREAD_LIMITS', 'RESTART_PATHS', 'REVOKE_PATHS', 'START_PATHS', 'FGS_PATHS', 'DOZE_PATHS', 'NETWORK_PATHS', 'CONTRAST', 'A11Y', 'SCRUB_PLAN']) check('docs/' + d + '.md exists and is named in 1.39 notes', fs.existsSync(path.join(root, 'docs/' + d + '.md')) && N.en39.includes(d));
console.log((fail ? 'FAILED ' : 'PASSED ') + ok + ' ok, ' + fail + ' fail');
process.exit(fail ? 1 : 0);
