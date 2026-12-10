# DNS and IPv6 edges: behavior and its pins

The hostile edges of the DNS path and the IPv6 sink, what the code does with each, and the tests that pin it. Values live in docs/TIMEOUTS.md and docs/THREADS.md; this file maps edge to behavior to pin.

| Edge | Behavior | Code | Pinned by |
| --- | --- | --- | --- |
| IPv6 literal as authority | `[::1]` and `[::1]:port` parse, default port 80; an authority that does not parse is not guessed at | PlainRelay.plainTarget | PlainTargetTest |
| IPv6 literal SNI | no SNI from an IP literal: the CONNECT host's leaf is served | MitmSession + Certs | TlsEdgeOracleTest |
| AAAA for a YouTube name | NODATA: the tun and the bridge are IPv4 only, so the browser stays on IPv4; A queries untouched; other names pass through | DnsUtil.nodataFor | DnsAaaaYtTest |
| HTTPS/SVCB for any name | NODATA, cut right after the question so query EDNS bytes cannot trail a header with ARCOUNT=0 | DnsUtil.nodataFor | DnsAaaaYtTest, DnsTcpAnswerTest |
| Happy Eyeballs on an IPv4 network | the tun is dual-stack (ULA address, ::/0 route): v6 traffic enters the tun and gets ICMPv6 unreachable, the fast fallback to the filtered v4 path; nothing leaves around the VPN | VpnPlan, PacketBuild, PacketGuard | Ipv6SinkTest |
| IPv6-only network | no v6 address or route is added: the browser keeps its working network | VpnPlan.dualStackFor | Ipv6SinkTest |
| network unknown (boot, switch, read error) | the dual-stack tun is built: a v4-only tun would let v6 bypass the filter | VpnPlan.dualStackFor | Ipv6SinkTest |
| ICMPv6 answers | only for a plain TCP or UDP packet between unicast addresses; multicast, router solicitation, neighbour discovery, `::` and ICMPv6 itself are dropped silently; extension headers are not walked; one answer per (port, destination) per gap, table bounded | PacketGuard, IcmpLimiter | Ipv6SinkTest |
| DNS over TCP framing | 2-byte length, reassembly across arbitrary chunks; an announced length under a header or over the cap is framing abuse: the flow is reset, nothing more is read, at most cap + 2 bytes held | DnsTcpFramer, DNS_QUERY_MAX | DnsTcpTest, DnsTcpCapTest |
| zero-length TCP frame | under a header: malformed, reset | DnsTcpFramer | DnsTcpTest |
| UDP reply too big | cut to header + question with TC set so the client retries over TCP; the limit is the smaller of the client's EDNS payload and the tun payload; an upstream TC bit is kept | DnsUtil.fitReply, clientPayload, TUN_MAX_PAYLOAD | DnsEdgeTest |
| long names | a label is at most 63 bytes (0x40.. and 0xC0.. label types in a question are malformed, RFC 1035 4.1.4); the encoded name is at most 255 bytes: 255 passes, 256 is refused; the SERVFAIL for a broken question carries no question | DnsUtil.questionEnd, qname | DnsHostileFuzzTest |
| look-alike names | exact or dot-suffix match after case and trailing-dot normalization: `notyoutube.com` and `youtube.com.evil.org` are not YouTube names | YtIpSet.isYtName | YtIpSetTest, DnsAaaaYtTest, DnsTcpUdpOracleTest |
| reply matching | same transaction ID, QR set, first question echoed (0x20 case ignored); a QDCOUNT=0 reply counts only with an error rcode; a reflected query is not an answer | DnsUtil.isReplyTo | DnsReplyMatchTest, DnsEdgeTest |
| upstream fallback | the server that last answered goes first; SERVFAIL/REFUSED falls through to the next fixed server and then the network's own resolvers; each server gets a bounded wait and the whole lookup a bounded total; a queued query older than its freshness window is not answered | DnsUpstream, DnsGate | DnsUpstreamTest, ytf-DnsSystemFallbackTest, ytf-DnsBoundTest |
| answer parsing | A records only (class IN, length 4); name compression hops capped; counts that promise more than the bytes hold are harmless; nothing throws | DnsUtil.aRecords | DnsHostileFuzzTest, DnsParserSeedFuzzTest |
| UDP flow table | LRU with per-source cap, failed opens back off instead of costing a live flow, idle flows swept | UdpNat | UdpNatTest, UdpNatFloodTest |

## Audit result

Every edge above is pinned by at least one JVM test and the fuzzers (DnsFuzzTest, DnsHostileFuzzTest, DnsParserSeedFuzzTest, DnsTcpUdpOracleTest, PacketBuildFuzzTest, TunPacketFuzzTest) throw random and seeded-hostile input at the same parsers. No untested path and no defect found among them.
