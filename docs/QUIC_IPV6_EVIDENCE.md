# QUIC and IPv6: is there a way around the filter?

Question, in the owner's words: with the filter on, does a youtube.com page that uses QUIC (HTTP/3) still get filtered,
and does the same hold over IPv6? If something leaks, fix it without blocking QUIC for everything.

This file holds the evidence in two halves.

- **JVM half (measured, in this tree).** The app's own decision code is run with realistic inputs and the result is
  printed as the table below. It is a measurement of the code that decides, not a device run: it cannot see what Chrome
  does with an ICMP error.
- **Device half (to measure).** `tools/rig-quic-ipv6.sh` drives a real browser on a device and records the UI tree,
  the UDP :443 sockets and Chrome's netlog. Its rows go to tests/quic-ipv6/results.md. No device row exists yet.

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
on 2026-12-15 (sixteen cases, sixteen pass). None of them is a device measurement: the device half has no row yet, so
no row in this file claims what Chrome does with an ICMP error or what a real IPv6 network does. The device rows are
owed by `tools/rig-quic-ipv6.sh`; the emulator this was tried on never brought up a tun (tun0 count 0, empty logcat,
prefs/appops/`am start-foreground-service` all tried independently by the browser-coverage lane too), so the device
half stays empty until a real rig runs it.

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

## Device half: how to measure, and what each field means

The device row has to answer four things about one page, and the harness writes all four into
`tests/quic-ipv6/results.md`:

1. **Did the VPN hold?** `tun after` counts `tun[0-9]` interfaces once the page has loaded. A run that starts with a
   tun and ends without one is a row about a broken tunnel, not about QUIC.
2. **Was the page filtered?** `keyword visible` comes from `uiautomator dump`: the page as the accessibility tree sees
   it. `yes` means the keyword is still on screen.
3. **How long did the page take?** `load` is the seconds from `am start` to the moment the marker text
   (`--marker`, default `YouTube`) is in that tree. A timeout is written as `timeout>N`, never as a number, so it
   cannot be mistaken for a fast load.
4. **How many connections fell back to TCP?** the netlog line counts `"protocol":"QUIC"` and `"protocol":"HTTP/1.1"`
   entries for the page; the HTTP/1.1 count is the number of connections that did not use QUIC.

The before/after pair is two runs of the same page, one with the filter off and one with it on:

```
sh tools/rig-quic-ipv6.sh --scenario quic --expect-filter off --marker YouTube --keyword "<blocked keyword>" --url "<page>"
sh tools/rig-quic-ipv6.sh --scenario quic --expect-filter on  --marker YouTube --keyword "<blocked keyword>" --url "<page>"
```

`--expect-filter off` refuses to run while a tun is up and `--expect-filter on` refuses to run without one, so neither
number can be taken in the wrong state. Then the shared-address case, which is the one still open:

```
sh tools/rig-quic-ipv6.sh --scenario shared --keyword "<blocked keyword>" --url "<page>"
sh tools/rig-quic-ipv6.sh --scenario shared --keyword "<blocked keyword>" --url "<page>" --expect-filter off
```

- `--scenario quic` writes `/data/local/tmp/chrome-command-line` with `--enable-quic` and
  `--origin-to-force-quic-on=www.youtube.com:443` (needs `adb root`), opens the page and reads it back. If Chrome
  ignores that file the row's `forced_flag=0` says so, and the run then only proves what the browser did on its own.
- `--scenario shared` first resolves both names on the device (`ping -c 1`) and writes `NOT APPLICABLE` with both
  addresses when they differ, so a row can never claim to have exercised the shared-address case without one shared
  address. When they do share one, it opens google.com first so that address is learned as another site, then the page.
- `--scenario ipv6` first counts global IPv6 addresses on the device. With none it writes
  `NOT MEASURED: the emulator has no IPv6`, which is a result, not a pass.

Per row: `keyword visible` from `uiautomator dump`, `udp443` counts UDP sockets to port 443 before and after (a QUIC
attempt), and the netlog counts `"protocol":"QUIC"` and `"protocol":"HTTP/1.1"` entries and whether the force-QUIC flag
reached Chrome. A page that is still there while the netlog shows QUIC is a leak; a page that is gone while QUIC was
refused is the filter working.

## Limits

- The JVM half proves the decision, not the browser: it cannot show that Chrome honours an ICMP error on a QUIC socket.
  Only the device half can.
- An emulator has no IPv6 by default, so the IPv6 row will read "not measured" there; a real network with IPv6 is
  needed for it.
- QUIC to addresses learned for another site is forwarded on purpose. If the `shared` device row comes back as a leak,
  the cheap fix is to stop trusting "other" addresses that were also seen in a YouTube DNS answer, or to widen the
  YouTube name set, not to block QUIC for everything.
