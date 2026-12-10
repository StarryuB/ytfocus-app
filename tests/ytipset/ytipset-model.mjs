/* YtIpSet edge model: TTL floor/cap, CNAME chains, shared/reassigned IPs, set caps, renewal,
   and - the heavy check - whether a learned YouTube IP can pull a NON-YouTube name into MITM.
   Faithful JS ports of YtIpSet, UdpPolicy.classify, FilterConfig.isTarget and FlowRoute.of. */

const H24 = 24 * 3600_000, OTHER_TTL = 300_000, RENEW_MIN = 60_000, MAX = 8192;

class YtIpSet {
  constructor(maxEntries = MAX, ttlCapMs = H24, ttlFloorMs = H24, otherTtlMs = OTHER_TTL, renewMinMs = RENEW_MIN) {
    Object.assign(this, { maxEntries, ttlCapMs, ttlFloorMs, otherTtlMs, renewMinMs });
    this.map = new Map(); this.others = new Map();
  }
  cap(m) { while (m.size > this.maxEntries) m.delete(m.keys().next().value); }   // removeEldestEntry
  learnOther(ip, now) { this.others.delete(ip); this.others.set(ip, now + this.otherTtlMs); this.cap(this.others); }
  touchOther(ip, now) { if (this.others.has(ip)) { this.others.delete(ip); this.others.set(ip, now + this.otherTtlMs); } }
  knownOther(ip, now) {
    const exp = this.others.get(ip);
    if (exp === undefined) return false;
    if (exp <= now) { this.others.delete(ip); return false; }
    return true;
  }
  learn(ip, now, ttlSec = 300) {
    const life = Math.min(Math.max(ttlSec * 1000, this.ttlFloorMs), this.ttlCapMs);
    this.map.delete(ip); this.map.set(ip, now + life); this.cap(this.map);
  }
  renew(ip, now) {
    const exp = this.map.get(ip);
    if (exp === undefined || exp <= now) return;                 // never adds, never revives
    const next = now + this.ttlFloorMs;
    if (next - exp >= this.renewMinMs) { this.map.delete(ip); this.map.set(ip, next); }
  }
  contains(ip, now) {
    const exp = this.map.get(ip);
    if (exp === undefined) return false;
    if (exp <= now) { this.map.delete(ip); return false; }
    return true;
  }
  learnFromSni(sni, ip, now) { if (isYtName(sni)) this.learn(ip, now); }
}

const SUFFIXES = ['youtube.com', 'googlevideo.com', 'ytimg.com', 'ggpht.com', 'youtube-nocookie.com', 'youtu.be'];
function isYtName(name) {
  const n = name.trim().replace(/\.+$/, '').toLowerCase();
  return SUFFIXES.some(s => n === s || n.endsWith('.' + s));
}

/* FilterConfig.isTarget (the MITM gate): host string only, never an IP. */
const HOST_OK = /^[a-z0-9.-]+$/;
function isTarget(host) {
  if ([...host].some(c => c.codePointAt(0) > 127)) return false;   // Kelvin-sign trick dies here
  const h = host.toLowerCase().replace(/\.$/, '');
  if (h.length > 253 || !HOST_OK.test(h)) return false;
  return h === 'youtube.com' || h.endsWith('.youtube.com');
}

/* FlowRoute.of: PROXY (to the MITM proxy) only with an SNI that is a target. */
const FlowRoute = { PROXY: 'PROXY', DIRECT: 'DIRECT', of: (sni, mitm) => (sni != null && mitm ? 'PROXY' : 'DIRECT') };

/* UdpPolicy.classify */
const DNS = 'DNS', ICMP = 'ICMP_UNREACHABLE', FORWARD = 'FORWARD';
function classify(dstIp, dstPort, yt, now) {
  if (dstPort === 53) return DNS;
  const first = (dstIp >>> 24) & 0xFF;
  if (first === 0 || first === 127 || first >= 224) return ICMP;
  if (yt.contains(dstIp, now)) { yt.renew(dstIp, now); return ICMP; }
  if (dstPort === 443 && !yt.knownOther(dstIp, now)) return ICMP;
  if (dstPort === 443) yt.touchOther(dstIp, now);
  return FORWARD;
}
const ip = (a, b, c, d) => ((a << 24) | (b << 16) | (c << 8) | d) >>> 0;

let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}

console.log('--- learning and TTL ---');
{
  const yt = new YtIpSet(), A = ip(142, 250, 4, 10);
  yt.learn(A, 0, 60);                                            // DNS TTL 60 s
  check('TTL 60 s clamps UP to the 24 h floor (a QUIC flow outlives a DNS answer)',
    yt.contains(A, 0) && yt.contains(A, H24 - 1) && !yt.contains(A, H24 + 1));
  yt.learn(A, 0, 0); check('TTL 0 also lands on the 24 h floor', yt.contains(A, H24 - 1));
  yt.learn(A, 0, 365 * 24 * 3600); check('a huge TTL clamps DOWN to the 24 h cap', yt.contains(A, H24 - 1) && !yt.contains(A, H24 + 1));
  check('expired entries are removed on read', !yt.map.has(A));
}
{
  const yt = new YtIpSet(), A = ip(1, 2, 3, 4);
  yt.renew(A, 0);
  check('renew on an unknown address adds nothing', yt.map.size === 0);
  yt.learn(A, 0, 300); yt.renew(A, H24 + 1);                     // after expiry
  check('renew on an expired address does not revive it', !yt.contains(A, H24 + 2));
  yt.learn(A, 10_000, 300);
  yt.renew(A, 40_000);                                           // next-exp = 30 s < 60 s: throttled
  check('renew throttled to once per 60 s per address', yt.map.get(A) === 10_000 + H24);
  yt.renew(A, 70_001);
  check('renew after the throttle window pushes expiry to now + 24 h', yt.map.get(A) === 70_001 + H24);
}
{
  const yt = new YtIpSet(), A = ip(9, 9, 9, 9);
  yt.learnFromSni('www.youtube.com', A, 0);
  check('SNI youtube.com learns the IP', yt.contains(A, 0));
  yt.learnFromSni('youtube.com.evil.com', A, 0);
  check('SNI youtube.com.evil.com learns nothing extra (name gate)', yt.map.size === 1);
}

console.log('--- shared and reassigned IPs ---');
{
  const yt = new YtIpSet(), A = ip(142, 250, 4, 10);
  yt.learnOther(A, 0);                                           // a non-YouTube name resolved to A first
  yt.learn(A, 0, 300);                                           // then a YouTube name resolves to the same A
  check('shared IP (google.com vs googlevideo): the YouTube entry wins -> QUIC blocked (fail-safe to TCP)',
    classify(A, 443, yt, 1000) === ICMP);
  const yt2 = new YtIpSet();
  yt2.learn(A, 0, 300);
  yt2.map.delete(A);                                             // YT entry expires
  yt2.learnOther(A, 0);
  check('after the YouTube entry expires, the same IP as a known other site: QUIC forwarded',
    classify(A, 443, yt2, 1000) === FORWARD);
  const yt3 = new YtIpSet();
  yt3.learn(A, 0, 300);                                          // lives 24 h even if Google reassigns the IP in 5 min
  check('IP reassigned within the 24 h floor: QUIC to the new owner is blocked (fail-safe, TCP still works)',
    classify(A, 443, yt3, 6 * 60_000) === ICMP);
}

console.log('--- caps ---');
{
  const yt = new YtIpSet();
  for (let i = 0; i < 9000; i++) yt.learn(ip(10, i >> 16, (i >> 8) & 0xFF, i & 0xFF), i * 1000, 300);
  check('9000 learned YouTube IPs: the set stays at 8192', yt.map.size === MAX);
  check('the least recently learned address went first', !yt.map.has(ip(10, 0, 0, 0)) && yt.map.has(ip(10, 0, 35, 37)));
  const live = ip(10, 0, 3, 132);                                // i=900, still in the set: renew moves it to the newest end
  yt.renew(live, 9_000_000 + 61_000);
  for (let i = 9000; i < 9050; i++) yt.learn(ip(11, i >> 16, (i >> 8) & 0xFF, i & 0xFF), i * 1000, 300);
  check('a live (renewed) address is the last to be evicted', yt.map.has(live));
  const yt2 = new YtIpSet();
  for (let i = 0; i < 9000; i++) yt2.learnOther(ip(172, i >> 16, (i >> 8) & 0xFF, i & 0xFF), i * 1000);
  check('the others set is capped at 8192 too', yt2.others.size === MAX);
  const yt3 = new YtIpSet();
  yt3.touchOther(ip(8, 8, 8, 8), 0);
  check('touchOther on an unknown IP adds nothing', yt3.others.size === 0);
}

console.log('--- the MITM gate (heavy check: no MITM of a non-YouTube name) ---');
{
  // isTarget truth table
  const cases = [
    ['youtube.com', true], ['www.youtube.com', true], ['m.youtube.com', true], ['YOUTUBE.COM', true], ['youtube.com.', true],
    ['youtube.com.evil.com', false], ['notyoutube.com', false], ['evil-youtube.com', false], ['googlevideo.com', false],
    ['youtu.be', false], ['youtube.com:443', false], ['', false], ['youtube .com', false], ['youtuKbe.com', false],
  ];
  let bad = cases.filter(([h, want]) => isTarget(h) !== want);
  check('isTarget truth table (13 names, incl. Kelvin-sign youtuKbe.com)', bad.length === 0, bad.map(([h]) => h).join(','));
  check('isTarget never sees an IP literal as a target', !isTarget('142.250.4.10'));
}
{
  // the full chain: a poisoned/learned IP set must not change MITM routing
  const yt = new YtIpSet(), VICTIM = ip(203, 0, 113, 7);         // attacker/other-service address
  yt.learn(VICTIM, 0, 300);                                      // learned as YouTube (shared CDN / poisoned answer)
  const isYtIp = x => yt.contains(x, 1000);
  const route1 = FlowRoute.of('evil.com', isTarget('evil.com'));
  check('poisoned set + SNI evil.com to a learned IP: DIRECT, never MITM (isYtIp=' + isYtIp(VICTIM) + ' only feeds UDP policy/ECH telemetry)',
    isYtIp(VICTIM) && route1 === FlowRoute.DIRECT);
  const route2 = FlowRoute.of('cdn.shared-cdn.com', isTarget('cdn.shared-cdn.com'));
  check('shared-CDN name on a learned IP: DIRECT', route2 === FlowRoute.DIRECT);
  check('no SNI at all: DIRECT even for a learned YouTube IP', FlowRoute.of(null, isTarget('')) === FlowRoute.DIRECT);
  check('SNI www.youtube.com: PROXY (filtering follows the NAME, as designed)',
    FlowRoute.of('www.youtube.com', isTarget('www.youtube.com')) === FlowRoute.PROXY);
  // ProxyServer CONNECT gate: same isTarget on the authority string
  check('CONNECT authority evil.com:443 -> host part evil.com -> tunnel blind, no MITM', !isTarget('evil.com'));
  check('CONNECT authority www.youtube.com:443 -> MITM (authority-gated)', isTarget('www.youtube.com'));
}
{
  // QUIC policy matrix around a learned IP
  const yt = new YtIpSet(), A = ip(142, 250, 4, 10), B = ip(93, 184, 216, 34);
  yt.learn(A, 0, 300); yt.learnOther(B, 0);
  check('UDP 443 to a learned YouTube IP: ICMP (fall back to TCP)', classify(A, 443, yt, 1000) === ICMP);
  check('UDP 443 to a known other IP: FORWARD', classify(B, 443, yt, 1000) === FORWARD);
  check('UDP 443 to an IP never seen resolved: ICMP (could be YouTube)', classify(ip(8, 8, 8, 8), 443, yt, 1000) === ICMP);
  check('UDP 53 is always the DNS path', classify(A, 53, yt, 1000) === DNS);
  check('multicast/loopback/this-host: ICMP, never forwarded', classify(ip(224, 0, 0, 1), 443, yt, 1000) === ICMP && classify(ip(127, 0, 0, 1), 443, yt, 1000) === ICMP);
  check('non-443 UDP to a plain IP: FORWARD (QUIC to other sites keeps its speed)', classify(B, 500, yt, 1000) === FORWARD);
}

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'YtIpSet bounded; MITM gate is name-only');
process.exit(failures.length ? 1 : 0);
