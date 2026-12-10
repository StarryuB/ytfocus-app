'use strict';
/* Pins the claims of docs/LOW_MEMORY_KILL.md that decide whether a kill leaks or silently stays off. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..'), V = path.join(ROOT, 'app/src/main/java/com/ytfocus/app/vpn');
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '');
function check(svc, ipset, gate, doc) {
  const e = [];
  const stop = svc.indexOf('Kind.STOP'); const blk = stop < 0 ? '' : svc.slice(stop, stop + 700);
  const d = blk.indexOf('Watchdog.disarm(this)'), t = blk.indexOf('tearDown(stopStartId');
  if (d < 0 || t < 0 || d > t) e.push('Stop must disarm before tearDown');
  if (!/if\s*\(dstPort == 443 && !yt\.knownOther\(dstIp, nowMs\)\) return UdpAction\.ICMP_UNREACHABLE/.test(ipset)) e.push('unknown UDP 443 must be refused');
  if (/SharedPreferences|filesDir|java\.io\.File|DataStore/.test(ipset)) e.push('YtIpSet must stay memory only');
  if (!/fun stickyStartAllowed\(hasIntent: Boolean, armed: Boolean\): Boolean = hasIntent \|\| armed/.test(gate)) e.push('sticky start needs armed');
  for (const w of ['YtIpSet', 'ytf_watchdog', 'filesDir/ca', 'Watchdog.disarm', 'stickyStartAllowed', 'UdpPolicy.classify']) if (!doc.includes(w)) e.push('doc misses ' + w);
  return e;
}
const svc = strip(fs.readFileSync(path.join(V, 'YtVpnService.kt'), 'utf8')), ipset = strip(fs.readFileSync(path.join(V, 'YtIpSet.kt'), 'utf8')), gate = strip(fs.readFileSync(path.join(V, 'StartGate.kt'), 'utf8'));
const doc = fs.readFileSync(path.join(ROOT, 'docs/LOW_MEMORY_KILL.md'), 'utf8');
let failed = 0; const T = (n, f) => { try { f(); } catch (x) { failed++; console.log('FAIL ' + n + ' - ' + x.message); } };
T('real tree matches the doc', () => assert.deepStrictEqual(check(svc, ipset, gate, doc), []));
T('mutation: tearDown before disarm is caught', () => assert.ok(check(svc.replace(/(Watchdog\.disarm\(this\))(\s*)(tearDown\(stopStartId = startId\))/, '$3$2$1'), ipset, gate, doc).length > 0));
T('mutation: unknown QUIC forwarded is caught', () => assert.ok(check(svc, ipset.replace('!yt.knownOther(dstIp, nowMs)) return UdpAction.ICMP_UNREACHABLE', 'false) return UdpAction.FORWARD'), gate, doc).length > 0));
T('mutation: persisted ipset is caught', () => assert.ok(check(svc, ipset + ' val f = java.io.File("x")', gate, doc).length > 0));
T('mutation: sticky start without armed is caught', () => assert.ok(check(svc, ipset, gate.replace('hasIntent || armed', 'true'), doc).length > 0));
T('mutation: doc without the gap rule is caught', () => assert.ok(check(svc, ipset, gate, doc.split('stickyStartAllowed').join('x')).length > 0));
console.log(failed ? 'FAIL ' + failed : 'ALL GREEN'); process.exit(failed ? 1 : 0);
