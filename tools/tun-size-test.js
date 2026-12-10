'use strict';
/* Pins docs/TUN_PACKET_CASES.md: the tun is left at the system default MTU (1500) and every size the code uses fits it. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..'), APP = path.join(ROOT, 'app/src/main/java/com/ytfocus/app');
function walk(d, out) { for (const f of fs.readdirSync(d)) { const p = path.join(d, f); if (fs.statSync(p).isDirectory()) walk(p, out); else if (p.endsWith('.kt')) out.push(p); } return out; }
const strip = s => s.replace(/\/\*[\s\S]*?\*\//g, '').replace(/\/\/.*$/gm, '');
const MTU = 1500;
function check(files, doc) {
  const e = [];
  const all = Object.values(files).join('\n');
  if (/setMtu\(/.test(all)) e.push('an MTU is set: the doc and the size limits assume the default of ' + MTU);
  const svc = files['YtVpnService.kt'] || '', dns = files['DnsUtil.kt'] || '', tcp = files['TcpBridge.kt'] || '', tu = files['TcpUtil.kt'] || '';
  const lim = (svc.match(/\b1472\b/g) || []).length;
  if (lim !== 2) e.push('UDP payload limit 1472 used ' + lim + ' times in YtVpnService.kt, expected 2 (forward and reply)');
  const tm = /const val TUN_MAX_PAYLOAD = (\d+)/.exec(dns);
  if (!tm || +tm[1] !== MTU - 20 - 8) e.push('TUN_MAX_PAYLOAD is not MTU - 28');
  const mm = /private const val MSS = (\d+)/.exec(tcp);
  if (!mm || +mm[1] + 40 > MTU) e.push('TCP MSS + 40 does not fit the MTU');
  if (!/fun sendMss\(client: Int\?, ours: Int\): Int = minOf\(ours, maxOf\(client \?: 536, 128\)\)/.test(tu)) e.push('sendMss changed (default 536, floor 128, cap ours)');
  if (!/val buf = ByteArray\(32767\)/.test(svc)) e.push('tun read buffer changed from 32767');
  for (const k of ['1472', '1400', '536', '128', '32767', 'fragment', 'extension header', 'checksum', 'ICMP', 'MTU']) if (!doc.includes(k)) e.push('doc misses ' + k);
  return e;
}
const files = {}; for (const f of walk(APP, [])) files[path.basename(f)] = strip(fs.readFileSync(f, 'utf8'));
const doc = fs.readFileSync(path.join(ROOT, 'docs/TUN_PACKET_CASES.md'), 'utf8');
const mut = fn => { const c = Object.assign({}, files); fn(c); return c; };
let failed = 0; const T = (n, f) => { try { f(); } catch (x) { failed++; console.log('FAIL ' + n + ' - ' + x.message); } };
T('real tree matches the doc', () => assert.deepStrictEqual(check(files, doc), []));
T('mutation: setMtu is caught', () => assert.ok(check(mut(c => { c['Other.kt'] = 'builder.setMtu(1280)'; }), doc).length > 0));
T('mutation: a third 1472 is caught', () => assert.ok(check(mut(c => { c['YtVpnService.kt'] += '\nval x = 1472'; }), doc).length > 0));
T('mutation: a bigger TUN_MAX_PAYLOAD is caught', () => assert.ok(check(mut(c => { c['DnsUtil.kt'] = c['DnsUtil.kt'].replace('TUN_MAX_PAYLOAD = 1472', 'TUN_MAX_PAYLOAD = 4096'); }), doc).length > 0));
T('mutation: a bigger MSS is caught', () => assert.ok(check(mut(c => { c['TcpBridge.kt'] = c['TcpBridge.kt'].replace('MSS = 1400', 'MSS = 1500'); }), doc).length > 0));
T('mutation: a changed sendMss floor is caught', () => assert.ok(check(mut(c => { c['TcpUtil.kt'] = c['TcpUtil.kt'].replace('maxOf(client ?: 536, 128)', 'maxOf(client ?: 536, 1)'); }), doc).length > 0));
T('mutation: a doc without the cases is caught', () => assert.ok(check(files, 'x').length > 0));
console.log(failed ? 'FAIL ' + failed : 'ALL GREEN'); process.exit(failed ? 1 : 0);
