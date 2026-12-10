# Network handover model

Model: `handover-model.mjs` (run: `node handover-model.mjs`, exit 0). The
decision functions are ported from NetChange, RebuildGate, WatchdogBackoff and
the NetworkCallback wiring in YtVpnService.

Question: Wi-Fi <-> 4G/5G <-> no network <-> captive portal with live flows -
are old sockets closed, does a playing YouTube stream reconnect, does the
upstream DNS follow the new network?

## Event | socket/DNS state | recovery

| event | state after | recovery |
|---|---|---|
| Wi-Fi -> 4G (same IPv4-ness) | onLost: origins cleared, live tunnels/MITM closed, TCP flows RST, UDP NAT closed, DNS preferred reset. onAvailable: origins+DNS reset again (already empty). Tun NOT rebuilt | immediate: the client heard RST/close and retries at once; QUIC -> ICMP -> TCP, new origin connect per host |
| late onLost for the old network after the switch | ignored (isStaleLost): the NEW network's sockets survive | - |
| 4G -> no network | full reset (null != prev counts as changed); the browser errors at once instead of hanging 5-30 min to the idle limit | on return: onAvailable resets origins+DNS, the next retry runs on the new network |
| IPv4 gained/lost | debounce 5 s (min-gap 60 s), re-check, watchdog restart in 3 s; teardown closes everything; the new tun is built for the new network | ~8 s typical, up to ~63 s under the min-gap |
| captive portal (unvalidated) | never used as a system DNS source (VALIDATED required); fixed upstreams via protect() time out in 3000 ms total -> SERVFAIL, no hijacked or cached answer kept | after validation the callbacks fire and the next query resolves normally |
| watchdog not armed / Stop under way | no tun rebuild (nothing would bring the filter back) | - |

## What persists across a handover, by design

- YtIpSet (learned YouTube IPs): global addresses, not per-network state; TTL
  24 h floor/cap. A stale entry costs one ICMP -> TCP fallback, self-healing.
- OriginPool generation stamp: a socket connected on the old network is never
  pooled again, even if returned late.
- dnsUpstream.preferred: reset on EVERY network event, so the new network is
  re-probed; the network's own resolvers are re-read per lookup.
- The relay caches no DNS answers at all: every query resolves fresh, so no
  old-network DNS answer can be served.

## Conclusion

No stale state found after any handover (20 checks green; a surviving
old-network socket would fail the model). A playing YouTube stream does not
break permanently: the reset closes its connection at once and the player's
own retry lands on TCP (QUIC stays blocked) on the new network. No defect, no
code change.
