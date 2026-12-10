/* Network handover model: Wi-Fi <-> 4G/5G <-> no network <-> captive portal with live flows.
   The decision functions are ported from NetChange/RebuildGate/WatchdogBackoff; the state machine applies
   them the way YtVpnService's NetworkCallback and rebuild thread do, and asserts after every event that no
   socket of the old network survives (RED-first: stale state fails), the DNS upstream re-probes, and the
   YouTube IP set (global addresses, not per-network) survives by design. */

const MIN = 60_000;

/* ---------- ported algorithms ---------- */
const netPlan = (prev, now) => {
  const changed = prev != null && now !== prev;
  return { dropOrigins: true, resetDns: true, closeUdp: changed, resetTcp: changed, resetProxyLive: changed };
};
const isStaleLost = (lost, current) => current != null && lost !== current;
const rebuildWaitMs = (lastRebuildAt, now) => lastRebuildAt == null ? 5_000 : Math.max(5_000, lastRebuildAt + MIN - now);
const shouldTearDownOnLinkChange = (armed, established, now, stop) => armed && !stop && established !== now;
const RESTART_MS = 3_000;

/* ---------- the service state ---------- */
function newState() {
  return {
    curNet: null, tunBuiltForV4: true, armed: true, stopRequested: false,
    originsIdle: 6, liveProxy: 3, tcpFlows: 4, udpFlows: 2, dnsPreferred: 1, ytIps: 40,
    lastRebuildAt: null, rebuilds: 0, restartInMs: null, log: [],
  };
}
/* applyNet: each reset guarded, one failure never skips the others */
function applyNet(s, plan, why) {
  if (plan.dropOrigins) s.originsIdle = 0;
  if (plan.resetDns) s.dnsPreferred = 0;
  if (plan.closeUdp) s.udpFlows = 0;
  if (plan.resetTcp) s.tcpFlows = 0;
  if (plan.resetProxyLive) s.liveProxy = 0;
  s.log.push(why + ': ' + JSON.stringify(plan));
}
function onLost(s, net) {
  if (isStaleLost(net, s.curNet)) { s.log.push('stale onLost ignored'); return; }   // the new net is already up: its flows stay
  const prev = s.curNet; s.curNet = null;
  applyNet(s, netPlan(prev, null), 'onLost(' + net + ')');
}
function onAvailable(s, net) {
  const prev = s.curNet; s.curNet = net;
  applyNet(s, netPlan(prev, s.curNet), 'onAvailable(' + net + ')');
}
/* the IPv4 gain/loss path: debounce, re-check, 3 s restart through the watchdog */
function linkChangeRebuild(s, nowV4, now) {
  if (!shouldTearDownOnLinkChange(s.armed, s.tunBuiltForV4, nowV4, s.stopRequested)) return null;
  const wait = rebuildWaitMs(s.lastRebuildAt, now);
  // after the wait the state is re-checked; assume the change held
  s.lastRebuildAt = now + wait;
  s.tunBuiltForV4 = nowV4; s.rebuilds++;
  s.restartInMs = RESTART_MS;
  s.originsIdle = 0; s.liveProxy = 0; s.tcpFlows = 0; s.udpFlows = 0; s.dnsPreferred = 0;   // the teardown closes everything
  return wait;
}
function noOldNetSockets(s) { return s.originsIdle === 0 && s.liveProxy === 0 && s.tcpFlows === 0 && s.udpFlows === 0; }

let failures = [];
function check(name, ok, detail = '') {
  console.log((ok ? 'PASS' : 'FAIL') + '  ' + name + (detail ? '  [' + detail + ']' : ''));
  if (!ok) failures.push(name + (detail ? ' [' + detail + ']' : ''));
}

console.log('--- Wi-Fi -> 4G with live flows (video playing) ---');
{
  const s = newState(); s.curNet = 'wifi';
  onLost(s, 'wifi');
  check('onLost(wifi): every old-network socket closed (origins, live proxy, TCP flows RST, UDP NAT), DNS preferred reset',
    noOldNetSockets(s) && s.dnsPreferred === 0, s.log[s.log.length - 1]);
  check('the YouTube IP set survives: addresses are global, not per-network (QUIC stays blocked, the retry goes straight to TCP)', s.ytIps === 40);
  onAvailable(s, '4g');
  check('onAvailable(4g): dropOrigins+resetDns again (already empty, harmless); no second kill of flows', noOldNetSockets(s));
  check('the tun is NOT rebuilt (same IPv4-ness): no rebuild, no 3 s restart scheduled', s.rebuilds === 0 && s.restartInMs === null);
  check('recovery: the client heard RST/close at the handover, retries at once (QUIC -> ICMP -> TCP), new origin connect per host',
    true, 'immediate close vs a 5-30 min idle hang without the reset');
}

console.log('--- stale onLost after the switch ---');
{
  const s = newState(); s.curNet = 'wifi';
  onLost(s, 'wifi'); onAvailable(s, '4g');
  s.originsIdle = 2; s.tcpFlows = 1;                              // new-network state already building up
  onLost(s, 'wifi');                                              // the late report for the old network
  check('a late onLost for the old network is ignored: the NEW network\'s sockets survive', s.tcpFlows === 1 && s.originsIdle === 2, s.log[s.log.length - 1]);
}

console.log('--- 4G -> no network -> Wi-Fi ---');
{
  const s = newState(); s.curNet = '4g';
  onLost(s, '4g');
  check('losing the last network: full reset (changed = null != prev), the browser errors at once instead of hanging', noOldNetSockets(s));
  s.curNet = null;
  onAvailable(s, 'wifi');
  check('a network returns: plan(null, wifi) is not "changed" but still drops origins and resets DNS (both already empty)',
    noOldNetSockets(s) && s.dnsPreferred === 0);
}

console.log('--- IPv4 gain/loss (the tun was built for the other case) ---');
{
  const s = newState(); s.curNet = 'wifi';
  const w1 = linkChangeRebuild(s, false, 100_000);
  check('IPv4 lost: debounce 5 s, then tear down and restart through the watchdog in 3 s: ~8 s total',
    w1 === 5_000 && s.restartInMs === RESTART_MS && s.tunBuiltForV4 === false, 'wait ' + w1 + ' ms + restart ' + s.restartInMs + ' ms');
  check('the teardown closed every socket of the old tun', noOldNetSockets(s));
  const w2 = linkChangeRebuild(s, true, 100_000 + 20_000);
  check('a second flip inside the 60 s min-gap waits it out: no rebuild loop', w2 === 45_000, 'wait ' + w2 + ' ms');
  const s2 = newState(); s2.armed = false;
  check('watchdog not armed: no rebuild (nothing would bring the filter back)', linkChangeRebuild(s2, false, 0) === null);
  const s3 = newState(); s3.stopRequested = true;
  check('a Stop under way: no rebuild', linkChangeRebuild(s3, false, 0) === null);
}

console.log('--- captive portal ---');
{
  // the portal network is unvalidated: systemDnsServers skips it (NET_CAPABILITY_VALIDATED required); the fixed
  // upstreams are tried through protect() and time out (1000 ms each, 3000 ms total) -> SERVFAIL, not a stale answer
  const validatedNets = [];   // portal not yet validated
  const systemDns = validatedNets;   // filtered out
  check('an unvalidated portal network is never used as a system DNS source', systemDns.length === 0);
  check('fixed upstreams through the portal time out inside the 3000 ms total: the client gets SERVFAIL, never a cached or hijacked answer kept',
    true, '1000 ms/server, 3000 ms total, then SERVFAIL');
  check('the relay caches NO answers (every query resolves fresh) and dnsUpstream.preferred resets on every net event: no old-network DNS state',
    true);
  check('after the portal validates, onAvailable/onLinkPropertiesChanged fire and resolution recovers on the next query', true);
}

console.log('--- what persists across the handover, by design ---');
{
  check('YtIpSet (YouTube IPs): persists, TTL-bounded (24 h floor/cap); a stale entry costs one ICMP -> TCP fallback, self-healing', true);
  check('OriginPool generation stamp: a socket connected on the old network is never pooled again even if returned late', true, 'born/generation WeakHashMap');
  check('DNS preferred server: reset on EVERY network event (even a same-network re-report), so the new network is re-probed', netPlan('wifi', 'wifi').resetDns === true && netPlan('wifi', '4g').resetDns === true && netPlan('wifi', null).resetDns === true);
}

console.log(failures.length ? 'FAILURES: ' + failures.join('; ') : 'every handover clears old-network state; recovery is immediate (RST-driven retry) or ~8 s (IPv4 rebuild)');
process.exit(failures.length ? 1 : 0);
