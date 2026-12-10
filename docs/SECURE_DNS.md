# Browser Secure DNS (DoH): when it runs and what it changes for the filter

Read from `app/src/main/java/com/ytfocus/app/vpn` (PrivateDns.kt, TcpBridge.kt, DohBlock.kt, EchWatch.kt), `proxy/ProxyServer.kt` and the docs at the branch tip. Two questions, answered from the code; the per-browser statements live in docs/BROWSERS.md and carry their own sources.

## Is Secure DNS automatic or only when the user turns it on?

Both exist; which one runs depends on the browser and the setting (docs/BROWSERS.md):

- Chrome stable: "Use secure DNS" is on in automatic mode by default: it upgrades to the provider's DoH when the system DNS provider is a known DoH provider, and falls back to the system DNS otherwise (Chromium blog, cited in BROWSERS.md). The user can also pick a custom provider, which is DoH always.
- Cromite: ships with DoH secure mode on by default (Cromite FEATURES.md, cited in BROWSERS.md). The rig Cromite runs with `--disable-features=DnsOverHttps`, so the rig sees the system-DNS path, not this one.

The filter treats the OS setting the same way: PrivateDns.parse reads private_dns_mode as off / opportunistic / strict (PrivateDns.kt:11-15; a value the code does not know becomes OPPORTUNISTIC, pinned by PrivateDnsBrowsersTest.unknownValueIsOpportunisticTodayAndThatRefuses853).

## When DoH runs, is YouTube still filtered?

Yes. The browser's DNS is not what decides where YouTube traffic goes:

- The VPN sets the system HTTP proxy, so the browser sends `CONNECT youtube.com:443` to the local proxy whatever its DNS mode is. The name is resolved inside the app: the tunnel connects `boundedAddress(host, port)` (ProxyServer.kt tunnelInner) and the MITM path opens its own origin connection by host name. A browser doing DoH for youtube.com changes nothing about which bytes reach the proxy.
- What DoH CAN leak is only the metadata that travels in DNS answers, not the connection: an HTTPS/SVCB record (echconfig, h3 hints). The h3 hint leads nowhere (QUIC gets ICMP port-unreachable on the tun and falls back to TCP, and decrypted answers replace Alt-Svc with `Alt-Svc: clear`). The echconfig is the one real leak: ECH encrypts the ClientHello SNI. That flow is counted by EchWatch (observe only, never blocked) and shown on the Status surface.
- The known-DoH providers themselves are refused when they are not the user's own strict Private DNS provider: 34 names and 11 addresses today (DohBlock.kt, the counts are pinned from the code into docs/KNOWN_LIMITS.md by tools/doc_consistency.py), subdomains of a provider included, the strict specifier exempt in any writing, read errors fail open (PrivateDnsBrowsersTest:41-63).

## Do the KNOWN_LIMITS statements match the code?

Checked line by line; all four hold:

- "Private DNS in strict mode ... cannot answer or blank HTTPS records for those names": strict Private DNS is DNS-over-TLS to the provider outside the filter's view; the code's own rule matches by carrying a port-853 flow only when strict mode has a provider host name, and refusing 853 at once otherwise (TcpBridge.kt:40-41,172).
- "Only 34 well-known DoH host names and 11 well-known addresses are blocked": the numbers come from DohBlock.kt and doc_consistency.py fails if they drift.
- "DNS-over-TLS on another port ... carried like normal traffic and is not seen": only 853 has a rule (TcpBridge.kt:172); nothing else inspects DoT.
- "ECH: blanks HTTPS and SVCB records ... observed, not checked against a real ECH-enabled site": the blanking is the NODATA answer in docs/ECH_DNS.md (pinned), and EchWatch is explicitly observe-only (EchWatch.kt:5-7).

No doc fix, no RED: the statements match the code.

## What would change the picture

Only a browser in enforcing DoH mode (custom provider or Cromite stock) PLUS Google publishing an echconfig for youtube.com would produce real ECH to the proxy; the handshake would then drop in a loop the fail policy does not count (docs/TLS_EDGE.md, docs/ECH_DNS.md). Everything else about DoH leaves filtering intact.
