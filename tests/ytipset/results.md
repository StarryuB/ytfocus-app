# YtIpSet edge model

Model: `ytipset-model.mjs` (run: `node ytipset-model.mjs`, exit 0).

Questions: is the learned-IP set bounded and correctly expired, how do TTL,
CNAME chains, shared and reassigned IPs behave - and the heavy one: can a
learned YouTube IP pull a NON-YouTube name into MITM?

## Bounds and rules taken from the code

- entries: at most 8192 YouTube IPs and 8192 "other" IPs; the least recently
  learned or renewed address is evicted first
- YouTube TTL: the DNS TTL is clamped into [24 h, 24 h] - always 24 h (a QUIC
  flow outlives a DNS answer); "other" IPs live 5 min
- renewal: a blocked QUIC packet pushes expiry to now + 24 h, at most once
  per 60 s per address; it never adds an entry and never revives an expired
  one; a renewed (live) address moves to the newest end
- learning: the query's FIRST question names the site; every A record of the
  answer (a CNAME chain ends in addresses) is learned for a YouTube name and
  as "other" for any other name; `learnFromSni` does the same by SNI
- the MITM decision never consults the set: `FlowRoute.of(sni, isTarget(sni))`
  in the TCP bridge and `FilterConfig.isTarget(authority)` on CONNECT in the
  proxy - both take the NAME only. `isYtIp` feeds UDP/QUIC policy and ECH
  telemetry, nothing else
- `isTarget`: exactly youtube.com or a subdomain; non-ASCII refused before
  lowercase (the Kelvin-sign trick dies there), syntax-checked, no ports

## Results

| edge | outcome |
|---|---|
| TTL 60 s / 0 / huge | clamped to the 24 h floor/cap; expiry removes the entry on read |
| renew: unknown, expired, throttled, due | adds nothing / revives nothing / 60 s throttle / expiry = now + 24 h |
| SNI youtube.com learns; youtube.com.evil.com does not | name gate |
| shared IP (google.com vs googlevideo) | the YouTube entry wins: QUIC blocked, fail-safe to TCP |
| YouTube entry expired, IP now a known other site | QUIC forwarded |
| IP reassigned inside the 24 h floor | QUIC to the new owner blocked (fail-safe, TCP works) |
| 9000 learned IPs | set stays at 8192, least recently learned evicted, renewed live address last to go |
| others set at 9000 | capped at 8192; touchOther never adds |
| poisoned/shared-CDN IP learned as YouTube + SNI evil.com | DIRECT - never MITM; isYtIp only feeds UDP policy/ECH telemetry |
| no SNI | DIRECT even to a learned YouTube IP |
| SNI/CONNECT authority www.youtube.com | PROXY/MITM - filtering follows the NAME, as designed |
| isTarget table (13 names incl. Kelvin-sign, ports, look-alikes) | exact youtube.com + subdomains only |
| QUIC matrix | YT IP: ICMP; known other: FORWARD; never-resolved 443: ICMP; port 53: DNS; multicast/loopback: ICMP; other UDP: FORWARD |

## Conclusion

The set is bounded (2 x 8192), expiry and renewal behave, and every
fail-safe leans toward blocking QUIC (falling back to TCP), never toward
weakening the filter. The heavy case is clean: MITM is gated by the SNI /
CONNECT authority name through `isTarget` at both entry points, and the IP
set has no path into it - a shared or poisoned IP cannot get a non-YouTube
name decrypted. No defect found, no code change.
