// Model: DNS/DoH/DoT bypass paths vs the filter. Main's question: if Chrome resolves YouTube via
// DoH, YtIpSet is never loaded - is youtube.com then tunnelled unfiltered? Answer from the code:
// NO. MITM target selection is SNI-based (FlowRoute.of + isMitmHost == FilterConfig.isTarget),
// the proxy CONNECT is sent BY NAME (TcpUtil.proxyConnect) and the proxy resolves the origin
// itself. YtIpSet only steers QUIC/ICMP decisions and ECH stats, never the tunnel/MITM choice.
// Run: node doh-bypass-model.mjs  (exit 0 = every check green)
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { dirname, join } from 'node:path';

const here = dirname(fileURLToPath(import.meta.url));
const vpn = name => readFileSync(join(here, '..', '..', 'app', 'src', 'main', 'java', 'com', 'ytfocus', 'app', 'vpn', name), 'utf8');
const dohSrc = vpn('DohBlock.kt');
const bridgeSrc = vpn('TcpBridge.kt');
const svcSrc = vpn('YtVpnService.kt');
const dnsUtilSrc = vpn('DnsUtil.kt');
const tcpUtilSrc = vpn('TcpUtil.kt');
const flowSrc = vpn('FlowRoute.kt');
const ipSetSrc = vpn('YtIpSet.kt');

let pass = 0, fail = 0;
const red = [];
function ok(name, cond) {
  if (cond) { pass++; console.log('PASS ' + name); }
  else { fail++; red.push(name); console.log('RED  ' + name); }
}

/* ---------- extract the real DoH lists from DohBlock.kt ---------- */
const noComments = dohSrc.replace(/\/\*[\s\S]*?\*\//g, '');
const namesBlock = noComments.slice(noComments.indexOf('val NAMES'), noComments.indexOf('private fun ip'));
const NAMES = [...namesBlock.matchAll(/"([^"]+)"/g)].map(m => m[1]);
const ipsBlock = noComments.slice(noComments.indexOf('private val IPS'));
const IPS = [...ipsBlock.matchAll(/ip\((\d+), (\d+), (\d+), (\d+)\)/g)].map(m => [+m[1], +m[2], +m[3], +m[4]].join('.'));

ok('DoH name list parsed (34 well-known names)', NAMES.length === 34);
ok('DoH address list parsed (11 addresses)', IPS.length === 11);
ok('Chrome bootstrap addresses for dns.google (8.8.8.8, 8.8.4.4) are refused', IPS.includes('8.8.8.8') && IPS.includes('8.8.4.4'));
ok('Cloudflare bootstrap addresses (1.1.1.1, 1.0.0.1) are refused', IPS.includes('1.1.1.1') && IPS.includes('1.0.0.1'));

/* ---------- ports of the decision functions ---------- */
function isDohName(name) {
  const n = name.trim().replace(/\.$/, '').toLowerCase();
  return NAMES.some(it => n === it || n.endsWith('.' + it));
}
const refuseTcp = (ip, port) => port === 443 && IPS.includes(ip);

/* TcpBridge SYN handling order: 853 (DoT) -> DoH address -> 53 -> flow table -> flow. */
function synRoute({ port, ip, strictPrivateDns }) {
  if (port === 853 && !strictPrivateDns) return 'RST';
  if (refuseTcp(ip, port)) return 'RST';
  if (port === 53) return 'DNS';
  return 'FLOW';
}
/* DnsUtil.nxdomainFor: a well-known DoH name -> NXDOMAIN, except the strict Private DNS host (fail-open on read error). */
function nxdomainFor(name, strictHost) {
  if (!isDohName(name)) return null;
  if (strictHost != null && strictHost.trim().replace(/\.$/, '').toLowerCase() === name) return null;
  return 'NXDOMAIN';
}
/* UdpPolicy.classify (YtIpSet.kt). */
function udpClassify({ ip, port, ytIp, knownOther }) {
  if (port === 53) return 'DNS';
  const first = +ip.split('.')[0];
  if (first === 0 || first === 127 || first >= 224) return 'ICMP';
  if (ytIp) return 'ICMP';
  if (port === 443 && !knownOther) return 'ICMP';
  return 'FORWARD';
}
/* FlowRoute.of + isMitmHost == FilterConfig.isTarget. */
const HOST_OK = /^[a-z0-9_-]+(\.[a-z0-9_-]+)*$/;
function isTarget(host) {
  if ([...host].some(c => c.codePointAt(0) > 127)) return false;
  const h = host.toLowerCase().replace(/\.$/, '');
  if (h.length > 253 || !HOST_OK.test(h)) return false;
  return h === 'youtube.com' || h.endsWith('.youtube.com');
}
const flowRoute = sni => (sni != null && isTarget(sni) ? 'PROXY-MITM' : 'DIRECT-TUNNEL');

/* ---------- source pins ---------- */
ok('SYN to 853 is RST unless strict Private DNS (TcpBridge)', /sPort == 853 && !strictPrivateDns\(\)/.test(bridgeSrc));
ok('SYN to a DoH address is refused via DohBlock.observeSyn', /DohBlock\.observeSyn\(sIpI, sPort\)/.test(bridgeSrc));
ok('MITM choice is isTarget(SNI): tcpBridge.isMitmHost = FilterConfig.isTarget', svcSrc.includes('tcpBridge.isMitmHost = { h -> com.ytfocus.app.inject.FilterConfig.isTarget(h) }'));
ok('FlowRoute: PROXY only when SNI present AND mitm host', /if \(sni != null && mitm\) PROXY else DIRECT/.test(flowSrc));
ok('proxy CONNECT is sent BY NAME (proxy resolves the origin, browser DNS irrelevant)', tcpUtilSrc.includes('"CONNECT $sni:$sPort HTTP/1.1'));
ok('no-SNI TLS flow connects direct to the original IP:port (protect())', /protect\(s\)[\s\S]{0,120}s\.connect\(InetSocketAddress\(ipStr, f\.sPort\)/.test(bridgeSrc));
ok('YtIpSet also learns from SNI (a DoH-bypassed name still loads the set on first TCP)', svcSrc.includes('ytIps.learnFromSni(sni, ip'));
ok('DNS relay order: HTTPS/SVCB NODATA first, then DoH-name NXDOMAIN', svcSrc.includes('DnsUtil.nodataFor(query) ?: DnsUtil.nxdomainFor(query)'));
ok('strict Private DNS host is exempt from NXDOMAIN, fail-open on read error', dnsUtilSrc.includes('catch (_: Throwable) { return null }'));
ok('unknown UDP 443 gets ICMP (treated as possible YouTube)', ipSetSrc.includes('if (dstPort == 443 && !yt.knownOther(dstIp, nowMs)) return UdpAction.ICMP_UNREACHABLE'));

/* ---------- scenario simulations ---------- */
// S1: Private DNS "Automatic" (DoT probe to 853)
{
  const r = synRoute({ port: 853, ip: '192.168.1.1', strictPrivateDns: false });
  ok('S1 DoT Automatic: probe to 853 refused, system falls back to plain DNS (the relay)', r === 'RST');
}
// S2: Private DNS strict, hostname dns.google
{
  const nx = nxdomainFor('dns.google', 'dns.google');
  const r = synRoute({ port: 853, ip: '8.8.8.8', strictPrivateDns: true });
  ok('S2 DoT strict: provider host still resolves (NXDOMAIN exempt)', nx === null);
  ok('S2 DoT strict: 853 carried as a normal flow (DNS happens outside the relay)', r === 'FLOW');
  ok('S2 DoT strict: YouTube still filtered - MITM by SNI, not by learned IP', flowRoute('www.youtube.com') === 'PROXY-MITM');
}
// S3: Chrome Secure DNS automatic (dns.google): name NXDOMAIN + bootstrap IP RST -> fallback to relay
{
  ok('S3 Chrome auto Secure DNS: dns.google answered NXDOMAIN by the relay', nxdomainFor('dns.google', null) === 'NXDOMAIN');
  ok('S3 Chrome auto Secure DNS: TCP 443 to 8.8.8.8 refused', synRoute({ port: 443, ip: '8.8.8.8', strictPrivateDns: false }) === 'RST');
  ok('S3 Chrome auto Secure DNS: cloudflare name and address also blocked', nxdomainFor('cloudflare-dns.com', null) === 'NXDOMAIN' && synRoute({ port: 443, ip: '1.1.1.1', strictPrivateDns: false }) === 'RST');
}
// S4: Chrome Secure DNS custom provider (doh.example.net): bypasses DohBlock - filtering still holds
{
  const dohFlow = synRoute({ port: 443, ip: '203.0.113.9', strictPrivateDns: false });
  ok('S4 custom DoH: provider connection passes (not listed - documented limit)', dohFlow === 'FLOW');
  ok('S4 custom DoH: the DoH connection itself is a blind tunnel (not a target host)', flowRoute('doh.example.net') === 'DIRECT-TUNNEL');
  // THE feared hole: YtIpSet empty, browser connects to an IP the app never saw
  const ytIpSetLoaded = false;
  ok('S4 custom DoH: youtube.com TCP is STILL MITM-filtered (SNI decides, not YtIpSet)', flowRoute('www.youtube.com') === 'PROXY-MITM' && ytIpSetLoaded === false);
  ok('S4 custom DoH: QUIC 443 to the unseen YouTube IP gets ICMP (unknown-443 rule) -> TCP fallback', udpClassify({ ip: '142.250.4.93', port: 443, ytIp: false, knownOther: false }) === 'ICMP');
  // ECH: the only way filtering fails here is DoH delivering HTTPS records with ECH keys AND the browser using ECH
  const browserEchEnabled = false; // Chrome default off; counted by EchWatch; documented limit
  ok('S4 custom DoH: with ECH off the ClientHello SNI is visible -> filtered', !browserEchEnabled && flowRoute('www.youtube.com') === 'PROXY-MITM');
}
// S5: relay still learns on the first TCP even under full DoH bypass
ok('S5 learnFromSni loads the YouTube IP into YtIpSet on the first TCP flow', /learnFromSni\(sni: String, ip: Int.*isYtName\(sni\)\) learn\(ip/.test(ipSetSrc.replace(/\s+/g, ' ')));

/* ---------- docs consistency ---------- */
const kl = readFileSync(join(here, '..', '..', 'docs', 'KNOWN_LIMITS.md'), 'utf8');
const readme = readFileSync(join(here, '..', '..', 'README.md'), 'utf8');
ok('KNOWN_LIMITS documents the custom-DoH gap', kl.includes('A DoH server with another name or address is not blocked'));
ok('KNOWN_LIMITS documents strict Private DNS', kl.includes('Private DNS in strict mode'));
ok('KNOWN_LIMITS documents ECH', kl.includes('ECH'));
ok('README setup step 5 says to turn Secure DNS off (blocked DoH can break resolution)', readme.includes('Secure DNS'));

console.log('---');
console.log(pass + ' PASS, ' + fail + ' RED');
if (fail) { red.forEach(r => console.log(' - ' + r)); process.exit(1); }
