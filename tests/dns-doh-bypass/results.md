# DNS / DoH / DoT bypass model

Question: can the browser's DNS path (Private DNS / DoT, Chrome Secure DNS / DoH) bypass the
filter? Feared hole: with DoH, YtIpSet is never loaded, so youtube.com goes to an unknown IP and
is tunnelled unfiltered. Answer from the code: that hole does not exist. Model: 31 checks, exit 0.

## How the target choice actually works

MITM vs tunnel is decided by the TLS SNI only, never by an IP set:

1. TcpBridge collects the first flight, parses the ClientHello SNI.
2. `FlowRoute.of(sni, isMitmHost(sni))` - PROXY only when the SNI name is a target
   (`tcpBridge.isMitmHost = { FilterConfig.isTarget(h) }`, YtVpnService).
3. The flow goes to the local proxy as `CONNECT <sni>:<port>` (TcpUtil.proxyConnect, by NAME);
   the proxy resolves the origin itself. What the browser used to resolve the name (system DNS,
   DoH, /etc/hosts) never matters.
4. No SNI: direct connect to the original IP:port via protect() - blind tunnel.

YtIpSet is consulted only for UDP/QUIC (ICMP-unreachable decisions) and ECH statistics. It is
loaded from relay DNS answers AND from observed SNIs (`learnFromSni` on every TCP flow), so even
under a full DoH bypass the first TCP connection loads it.

## Path table

| DNS setup | what happens at the tun | does the relay see youtube.com? | filtered? | doc |
|---|---|---|---|---|
| Private DNS Automatic (DoT probe) | SYN to 853 gets RST at once; Android falls back to plain DNS | yes | yes | code (TcpBridge) |
| Private DNS strict (hostname) | 853 carried as a normal TLS flow; the provider host is exempt from NXDOMAIN (fail-open) | no | yes, by SNI; but HTTPS/SVCB records arrive unblanked, so ECH keys can reach the browser | KNOWN_LIMITS "Private DNS in strict mode" |
| Chrome Secure DNS, automatic/well-known provider | the provider name gets NXDOMAIN from the relay (34 names, subdomains included, dot-boundary); TCP 443 to the 11 known addresses gets RST (8.8.8.8, 8.8.4.4, 1.1.1.1, 1.0.0.1, Quad9, OpenDNS included) | yes, after Chrome falls back to system DNS | yes | DohBlock + KNOWN_LIMITS |
| Chrome Secure DNS, custom provider (unlisted) | the DoH connection passes as a blind tunnel (not a target host); youtube.com resolves out of sight; YtIpSet initially empty | no | **yes, still filtered**: SNI decides MITM; QUIC 443 to the unseen IP gets ICMP (unknown-443 rule) so the browser falls back to TCP; first TCP flow loads YtIpSet via learnFromSni | KNOWN_LIMITS "Other DNS-over-HTTPS servers" |

## The only real gap: ECH

A custom DoH (or strict DoT) server answers HTTPS/SVCB queries that the relay cannot blank. If
those records carry ECH keys AND the browser speaks ECH (Chrome default: off; EchWatch counts such
handshakes), the SNI is encrypted, FlowRoute sees no usable name and the flow is tunnelled
unfiltered. This is the documented ECH limit, not a new hole; it needs both an unlisted encrypted
DNS and ECH on.

## Why the docs still say to turn Secure DNS off

Blocked well-known DoH (NXDOMAIN / RST churn) can surface as ERR_NAME_NOT_RESOLVED in Chrome
before it falls back, which is why README setup step 5 and the in-app hint say to turn Secure DNS
off. That is a reliability note, not a filtering hole.

## Not verified on a device

Chrome's exact fallback timing after a refused DoH, Android's DoT probe behaviour on each version,
and the ECH counts on real browsers. Everything above is read from the code and the model's ports
of the decision functions.
