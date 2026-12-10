# UDP policy: what the tun loop does with each UDP packet

Source of truth: `UdpPolicy.classify` and `YtIpSet` (app/src/main/java/com/ytfocus/app/vpn/YtIpSet.kt), called from the tun loop in `YtVpnService`. Pinned by JVM tests: `YtIpSetTest`, `YtIpSet24hTest`, `UdpPathTest`, `YtfQuicCountTest`, `YtIpRenewTest`, `UdpNatTest`.

## Decision table

| UDP packet | Action |
|---|---|
| port 53 | DNS relay |
| to 0.x / 127.x / 224+ (this host, loopback, multicast, broadcast) | ICMP port-unreachable |
| any port to a learned YouTube address | ICMP port-unreachable; the entry is renewed (still in use) |
| port 443 to an address never resolved for a non-YouTube name, or whose entry expired | ICMP port-unreachable (could be YouTube: fail closed so the browser falls back to TCP, where the filter works) |
| port 443 to an address learned for a non-YouTube name | FORWARD; the entry is touched (a live QUIC flow keeps it known) |
| anything else | FORWARD |

## Learning (YtIpSet)

- YouTube names are the suffixes youtube.com, googlevideo.com, ytimg.com, ggpht.com, youtube-nocookie.com, youtu.be (`YtIpSet.isYtName`).
- From DNS answers the relay sees: a YouTube name teaches every A record of the answer as YouTube; any other name teaches them as "other".
- From TLS SNI the TCP bridge sees: a YouTube SNI teaches the address as YouTube.
- YouTube entries: the DNS TTL is clamped to a 24 h floor and cap (a QUIC flow outlives a DNS answer); a blocked packet renews an entry to now + 24 h, at most once per 60 s per address; the set holds at most 8192 entries and drops the least recently learned or renewed address first.
- Other entries: 300 s TTL, refreshed by fresh DNS answers and by live QUIC flows.

## Shared Google frontends

An address learned for BOTH a YouTube name and a non-YouTube name is treated as YouTube, whichever order the relay saw them in (the YouTube check runs first in `UdpPolicy.classify`; pinned by the sharedIp tests in YtIpSetTest). A non-YouTube site on a shared frontend loses QUIC and falls back to TCP; it is not blocked or intercepted, because the TCP path decides per SNI and only YouTube SNIs are MITM'd.

## History and audit notes

- v1.17 (b88c960, cc5ca91) introduced the set with a 6 h TTL; 2ed3b4b9 raised the floor to 24 h. CHANGELOG.md's "6 hours" entries describe v1.17 and are kept as history, as is the TESTED-LOG.md entry for v1.14; BUGS_FIXED.md item 20 already names the 24 h floor.
- Audit 2026-12-08 (this change): TESTING.md still said QUIC is blocked "only" for YouTube IPs, and the BUGS_FIXED.md note "the tun loop returns ICMP for non-DNS UDP" described the pre-v1.17 policy - both fixed. The README UDP/QUIC lines already matched the code; the "Other UDP is forwarded" line gained one sentence covering non-443 UDP to a YouTube address.
- Not measured on a real phone; JVM tests only in this tree.
