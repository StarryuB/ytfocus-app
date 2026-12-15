# QUIC and IPv6: is there a way around the filter?

Question, in the owner's words: with the filter on, does a youtube.com page that uses QUIC (HTTP/3) still get filtered,
and does the same hold over IPv6? If something leaks, fix it without blocking QUIC for everything.

This file holds the evidence in two halves.

- **JVM half (measured, in this tree).** The app's own decision code is run with realistic inputs and the result is
  printed as the table below. It is a measurement of the code that decides, not a device run: it cannot see what Chrome
  does with an ICMP error.
- **Device half (measured on a device, 2026-12-15 21:14-21:26 +07).** Measured on a clean Android container
  (`ytf-five-clean`, ADB 5562) by counting UDP/443 packets with `tcpdump` on `eth0` and `tun0` while the same page was
  loaded with the filter off and on. Result: with the filter on, no UDP/443 packet left on either interface in 3 of 3
  runs and the document came back over HTTP/1.1 through the app's proxy; with the filter off, one run loaded the same
  page over h3 with 400 UDP/443 packets in 103 ms. The block is per-uid, not global: a raw UDP/443 probe from the shell
  uid left 5 of 5 packets on eth0, from the browser's uid 5 of 5 went into tun0 and none left. Two things are still not
  measured: the shared-Google-frontend case, and a real QUIC handshake (see the caveats in that section).

## How the two routes are closed

QUIC (UDP 443). Two independent lines, and either one is enough:

1. No h3 advertisement reaches the browser: every answer the MITM rewrites drops `alt-svc` and adds
   `Alt-Svc: clear` (`Http1.clientResponseHeaders`), so an alternative learned before the filter was on is forgotten
   too; HTTPS/SVCB DNS records (type 65/64), which also carry `alpn=h3` and the ECH config, are answered NODATA
   (`DnsUtil.nodataFor`).
2. Even a QUIC attempt learned out of band fails on the tun: UDP 443 to an address learned for a YouTube name, and to
   any address never resolved here, is answered with ICMP port-unreachable (`UdpPolicy.classify`), so Chrome falls back
   to TCP, where the SNI decides and YouTube is filtered.

IPv6. The tun is dual-stack (`::/0` route) whenever the network has IPv4 or its state cannot be read yet
(`VpnPlan.routes`, `VpnPlan.dualStackFor`), so the browser's IPv6 does not go around the VPN; the tun loop's IPv6 branch
parses the header, answers at most one ICMPv6 unreachable and ends in `continue`, so no IPv6 packet is ever forwarded.
On top of that, AAAA for a YouTube name is answered NODATA so the browser has no IPv6 address for it in the first place.

## JVM half: measured

Run: `gradle :app:testDebugUnitTest --tests "*QuicIpv6BypassEvidenceTest*"` (or the whole suite). The test prints one
row per case and fails if a case stops behaving as its row says.

**Where each row was measured.** All sixteen rows below are JVM measurements of the decision code, taken in this tree
on 2026-12-15 (sixteen cases, sixteen pass). None of them is a device measurement. The device measurements are in the
next section: packet counts on a real Android container, not a replay of the decision code. The emulator this was first
tried on never brought up a tun (tun0 count 0, empty logcat, prefs/appops/`am start-foreground-service` all tried
independently by the browser-coverage lane too), which is why the device half was measured on a clean container rig
instead.

| Case | Verdict | Evidence |
| --- | --- | --- |
| IPv6 packet, any address | no leak | tun loop branch: parse6 + ICMPv6 + continue, one write (the ICMPv6 answer), the packet itself never written back |
| IPv6 route | no leak while the network has IPv4 (or is unread) | VpnPlan.routes: 0.0.0.0/0 and ::/0; dual-stack also when the link is unknown |
| QUIC over IPv6 to a YouTube address | no leak | parse6 ok, icmp6Allowed true: ICMPv6 unreachable, the browser falls back to IPv4, where the filter runs |
| QUIC over IPv6 to a non-YouTube address | no leak (and no IPv6 at all) | the tun is an IPv6 sink: ICMPv6 for plain TCP/UDP, silent drop for extension headers, never forwarded |
| QUIC over IPv4 to a learned YouTube address | no leak | UdpPolicy.classify -> ICMP_UNREACHABLE (counted as YouTube QUIC): TCP fallback, where the MITM filters |
| QUIC over IPv4 to an address never resolved here | no leak | UdpPolicy.classify -> ICMP_UNREACHABLE: an address we never saw resolved could be YouTube, so it fails closed |
| QUIC over IPv4 to an address learned for another site | no leak once any YouTube name was seen on it; forwarded before that (by design, for speed) | learnOther -> FORWARD; then learn(same ip) -> ICMP_UNREACHABLE (the YouTube check runs first) |
| QUIC to an address learned for another site, flow alive | the 300 s window never closes | UdpPolicy.classify line 82 touchOther on each forwarded packet: FORWARD at 0, 4, 8, 12, 16 and 20 min; the same address idle expires at 301 s |
| QUIC to a YouTube address the relay only saw for another name | leak until a YouTube name is seen on that address | UdpPolicy.classify line 81: an "other" entry wins over an unknown address -> FORWARD, and isYoutubeQuic is false, so the app's own counter cannot show it; one YouTube SNI on that address (learnFromSni) flips it to ICMP |
| YouTube DNS answer, an address another site shares | no leak; that other site loses QUIC (falls back to TCP) | YtIpSet.learnFromDns line 58: every A record of a YouTube answer is learned, shared frontends included |
| lifetime of a learned YouTube address | no leak | learn: the DNS TTL is clamped to the 24 h floor; renew extends only a live entry and never adds one |
| AAAA for a YouTube name | no leak | DnsUtil.nodataFor -> NODATA, so the browser has no IPv6 address for YouTube; other names keep their AAAA |
| HTTPS/SVCB DNS record (carries alpn=h3 and ECH) | no leak | DnsUtil.nodataFor -> NODATA for type 65 and 64 on every name: no h3 hint and no ECH config reaches the browser over DNS |
| IPv6-only network, any IPv6 packet | not seen by the filter at all | VpnPlan.routes/addresses(hasV4 = false): 0.0.0.0/0 only, so the tun loop's ICMPv6 branch cannot run and 0 IPv6 packets are refused |
| IPv6-only network, YouTube | filtered at DNS only; QUIC over IPv6 is never inspected | DnsUtil.nodataFor(type 28) -> NODATA; no IPv6 in the tun; the tun still advertises an IPv4 resolver (addDnsServer "8.8.8.8") |
| IPv6-only network, what the user sees | announced once | WatchdogRestart.ipv6Notice: show once per episode, clear when the tun is dual-stack again |

Four rows deserve their own reading, because they are the ones a device run could still contradict.

- **An address learned for another site.** A shared Google frontend can be resolved for google.com before youtube.com.
  Until a YouTube name is seen on that address, its QUIC is forwarded: that is the tradeoff the owner chose for speed,
  and it is the one case where a YouTube page *could* ride QUIC if Chrome already had a QUIC route to that address and
  no YouTube name had ever been resolved through the tunnel. The device scenario `shared` measures exactly that.
- **That window never closes while the flow lives.** The 300 s entry is refreshed by every forwarded packet
  (`UdpPolicy.classify` -> `touchOther`), so a page that keeps talking over QUIC keeps the address trusted; measured
  as six of six packets forwarded across 20 minutes, against an idle address that expires at 301 s. And because such a
  packet is not a YouTube address, `isYoutubeQuic` is false: the app's counter cannot show this case, so a device run
  has to read the netlog, not the counter.
- **A YouTube answer marks every address in it.** `learnFromDns` learns every A record of a YouTube answer, including
  frontends other Google properties also use, so that other site loses QUIC and falls back to TCP through the filter.
  That costs speed on that site, never a leak; it is the cheap direction of the tradeoff.
- **A network with no IPv4 at all.** `VpnPlan.dualStackFor(known = true, hasV4 = false)` builds a v4-only tun, so on such
  a network there is no `::/0` route and IPv6 leaves the phone outside the VPN: measured, the ICMPv6 sink cannot run at
  all there. The app answers AAAA for YouTube names with NODATA, so YouTube has no IPv6 address to use there, and Home
  shows the IPv6-only notice once per episode; but this is the one configuration where the "no IPv6 route" argument does
  not hold, and it is why the IPv6 row must be measured on a device that really has IPv6, not assumed.

## Device half: measured

Measured 2026-12-15, 21:14-21:26 +07, on the clean Android container `ytf-five-clean` (ADB 5562), same page every run:
`https://m.youtube.com/results?search_query=neovim+setup`. Method: `tcpdump -p -n -q -i eth0` (and `tun0` with the VPN
on), filter `udp port 443`, 14 s or `-c 5000`; CDP navigated the page again with the cache off and the service worker
bypassed; the same page, the same budget.

| run | filter | tun0 | document protocol | UDP/443 on eth0 | UDP/443 on tun0 | css#ytf-css |
| --- | --- | --- | --- | --- | --- | --- |
| off-1 | off | absent | h3 | 400 (`-c 400` cap) | - | 0 |
| off-2 | off | absent | h2 | 0 | - | 0 |
| off-3 | off | absent | h2 | 0 | - | 0 |
| off-4 | off | absent | h2 | 0 | - | 0 |
| on-1 | on | UP | http/1.1 | 0 | 0 | 1 |
| on-2 | on | UP | http/1.1 | 0 | 0 | 1 |
| on-3 | on | UP | http/1.1 | 0 | 0 | 1 |

off-1: 400 packets in 103 ms (14:18:45.280 to 14:18:45.383), 43 out and 357 in, destination 142.251.110.139:443.
on-*: tun0 UP, the uid 10088 rule sends the browser into table tun0; the document still answered 200 but over
http/1.1, and not one UDP/443 packet appeared on either interface in the same 14 s.

What the rows mean. With the filter off Chrome really did try QUIC and loaded the page over h3 (one run measured it),
so UDP/443 is live on this path. With the filter on no UDP/443 left the device and the page always came back over
http/1.1: Chrome was pushed through the app's proxy, the same result the original rig 5555 gave, and no QUIC attempt
appeared in 3 of 3 runs. One run showing 0 packets with the filter off proves nothing on its own, because QUIC is
optional and Chrome went back to h2; the evidence is the triple (filter, protocol, packet count), not a single zero.

### UDP/443 from a process that is not the browser (filter on), 21:24-21:26

While the filter was on and tun0 UP, 5 UDP/443 datagrams were sent to 142.251.110.139:443 with `toybox nc` and counted
on eth0 and tun0.

| sender uid | pushed into the VPN? | packets into tun0 | packets out on eth0 |
| --- | --- | --- | --- |
| 2000 (shell) | no (only 10088/20088/0 are routed into tun0) | 0 | 5/5 |
| 10088 (Cromite's uid) | yes | 5/5 | 0 |

- uid 2000: all 5 packets went out on eth0, for example 172.17.0.3.45212 > 142.251.110.139.443. So with the filter on
  the app does **not** block QUIC globally; other apps keep sending QUIC out.
- uid 10088: all 5 packets went into tun0 (10.10.0.2.60694/45990/46938/44569/48587 > 142.251.110.139.443) and none
  left on eth0; attempt 4 got "Connection refused" from the tun0 peer (10.10.0.2). For a routed uid the QUIC packet is
  swallowed inside tun0, which is why Chrome falls back to http/1.1 through the proxy, not because the app blocks QUIC
  globally.

Commands: `docker exec --user 10088:10088 ytf-five-clean /system/bin/sh -c "printf ... | toybox nc -u -n -w 1 -q 1
142.251.110.139 443"` and `tcpdump -p -n -q -i eth0` / `-i tun0 'udp port 443'`. `nc` does not exit after sending, so
each run was wrapped in `timeout 3`; each run still created exactly one datagram. Files: `udp-uid4-*.txt`,
`udp-shell-*.txt`, `udp-uid4-sender.log`.

### Caveats, as measured

1. **No real QUIC client on the device.** There is no curl, python3 or openssl on it, so the probe sends raw UDP/443
   datagrams through `toybox nc`: it proves the path a QUIC packet takes, not a complete QUIC handshake.
2. **Chrome's DNS in the clean container is broken.** Every name gives `net::ERR_NAME_NOT_RESOLVED`, with the VPN off
   too (off-1..off-4 show it before pinning). The Android shell resolves fine and the container can ping 8.8.8.8:53, so
   this is a fault of the clean container, not of YTFocus. To measure at all, the names were pinned with
   `--host-resolver-rules=MAP m.youtube.com/www.youtube.com/consent.youtube.com 142.251.110.139` in
   `/data/local/tmp/chrome-command-line`: DNS only, hostname, TLS and path unchanged. The second
   `net::ERR_NAME_NOT_RESOLVED` in each run is a subresource name that was not in the pinned list.
3. **The shared Google frontend case did not run.** `m.youtube.com` and `www.youtube.com` resolved to different
   addresses (142.251.14.138 and 142.251.157.119), so there was no single shared address to test. Recorded and
   skipped: that case is still open, and it is the one the JVM table flags as the possible leak.
4. **Scope of the conclusion.** It holds for this page on this container: filter on means no UDP/443 and http/1.1
   through the proxy. It is not a "QUIC is blocked globally for every app" conclusion, and the uid-2000 row shows the
   opposite.

### What the harness adds when a rig is available

`tools/rig-quic-ipv6.sh` drives a real browser on a device and writes one row per run to `tests/quic-ipv6/results.md`
(no row yet). Each row answers four things: did the VPN hold (`tun after`), was the page filtered (`keyword visible`
from `uiautomator dump`), how long the page took (seconds to the `--marker` text, a timeout written as `timeout>N`), and
how many connections fell back to TCP (netlog `HTTP/1.1` entries).

```
sh tools/rig-quic-ipv6.sh --scenario quic --expect-filter off --marker YouTube --keyword "<blocked keyword>" --url "<page>"
sh tools/rig-quic-ipv6.sh --scenario quic --expect-filter on  --marker YouTube --keyword "<blocked keyword>" --url "<page>"
sh tools/rig-quic-ipv6.sh --scenario shared --keyword "<blocked keyword>" --url "<page>"
sh tools/rig-quic-ipv6.sh --scenario shared --keyword "<blocked keyword>" --url "<page>" --expect-filter off
```

`--expect-filter off` refuses to run while a tun is up and `--expect-filter on` refuses to run without one, so the
before/after pair cannot be taken twice in the same state. `--scenario shared` resolves both names on the device first
and writes `NOT APPLICABLE` with both addresses when they differ, so a row can never claim to have exercised the
shared-address case without one shared address.

## Limits

- The JVM half proves the decision, not the browser: it cannot show that Chrome honours an ICMP error on a QUIC socket.
  The device half shows it for one page on one container: the page fell to http/1.1 with the filter on, and one
  unfiltered run loaded it over h3.
- An emulator has no IPv6 by default, so the IPv6 row will read "not measured" there; a real network with IPv6 is
  needed for it. The container rig above was IPv4 only, so the device half says nothing about IPv6 yet.
- QUIC to addresses learned for another site is forwarded on purpose, and the shared-address case did not run on the
  device (the two names resolved to different addresses). If it comes back as a leak, the cheap fix is to stop trusting
  "other" addresses that were also seen in a YouTube DNS answer, or to widen the YouTube name set, not to block QUIC for
  everything.
