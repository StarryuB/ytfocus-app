# DNS edges on the proxy's own origin connections

How the proxy resolves the names it connects to (MITM origins, CONNECT tunnels, the plain-HTTP fallback), what the browser sees when resolution fails, and where a user can get stuck. The DNS the *browser* gets over the tun is a different surface; it is audited in docs/DNS_IPV6_EDGES.md and docs/SECURE_DNS.md.

## Resolution path

Every origin connect resolves through BoundedDns (OriginPool.kt:280): a deadline of DNS_TIMEOUT_MS (OriginPool.kt:19), at most 4 lookups at once on daemon threads, a 5th fails at once with "resolver busy", and a lookup past its deadline is cancelled and its thread interrupted (OriginPool.kt:286-300). Nothing resolves inside InetSocketAddress(host, port), where a stalled system resolver would hold the relay thread with no deadline (OriginPool.kt:302). All three connect paths use it: the MITM pool (OriginPool.kt:199), the CONNECT tunnel and the plain-HTTP fallback (ProxyServer.kt:257, :262 via boundedAddress, OriginPool.kt:304).

Pinned by OriginDnsTest.aNameLookupThatNeverReturnsIsCutAtItsTimeoutAndItsThreadIsInterrupted, BoundedAddressTest (timeout cut, literal fast path, failing lookup, 5th concurrent lookup fails at once).

## What the browser sees on failure

| Failure | Browser sees | Retry | Pinned by |
| --- | --- | --- | --- |
| NXDOMAIN / any lookup error | clean 502 page | a GET is retried once on a fresh connection (re-resolves, same failure), a POST is not replayed | OriginDnsTest.aFailingNameLookupIsA502NotAHang |
| lookup hangs (mất mạng, resolver dead) | clean 502 after the deadline, thread interrupted | same | OriginDnsTest:147 |
| resolver pool busy (5th concurrent) | fails at once as UnknownHost, then a clean 502 | same | BoundedAddressTest.aFifthConcurrentLookupFailsAtOnceInsteadOfQueueing |
| network changed mid-flight | old sockets are never reused (a socket belongs to the network it connected on); the next connect resolves on the new network | the pool clears on change | OriginPoolStaleTest.socketUsedAcrossANetworkChangeIsNotPooledAgain |

## Named edges

- **IPv4/IPv6 literal in CONNECT**: no lookup at all, the literal parses on the fast path (BoundedAddressTest.fastLiteralAndFailingLookups_regression).
- **Several A/AAAA records**: the MITM pool tries them in resolver order, up to ORIGIN_ADDRESS_TRIES = 3 inside ONE ORIGIN_CONNECT_TIMEOUT_MS budget (OriginPool.connectAny, OriginPool.kt:238; BoundedDns.resolveAll, OriginPool.kt:286). A dead first record — a stale A, or an IPv6 address the network advertises and does not route — no longer fails the page while a later one answers, and a fallback is logged (`origin <host>: address 2 of 3 answered after 1 failed`). Pinned by OriginAddressFallbackTest. There is still no Happy Eyeballs (addresses are tried one after another, not in parallel), and the CONNECT tunnel and the plain-HTTP fallback still resolve ONE address (boundedAddress, OriginPool.kt:304), which BoundedAddressTest.onlyTheFirstResolvedAddressIsTried pins.
- **Caching**: no app-level DNS cache; each new connect resolves fresh (the system resolver/netd caches), and a pooled keep-alive socket skips re-resolution entirely for its lifetime.

## Where a user can get stuck

- **v6-only host (AAAA only) on a network with no v6 route**: the single resolved v6 address cannot be reached, the connect fails, the retry re-resolves the same address, and the answer is a 502 every time. A direct browser is equally stuck here (it, too, has no v6), so this one is not a regression through the proxy.
- **dual-stack host whose first record is v6 on a network without working v6** (or first record v4 and that address dead): the first-address-only policy means the working second address is never tried, while a direct browser would fall over to it. This is the real gap; fixing it means iterating the address list on connect failure inside BoundedDns/OriginPool, which no measurement has justified yet.
