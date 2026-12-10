# Log and memory budget model

Model: `mem-budget-model.mjs` (run: `node mem-budget-model.mjs`, exit 0).

Question: does every buffer, table, pool and cache the VPN service and the
proxy hold have a size cap, and what is the worst-case total against the app
heap of a weak device (1000 flows and 5000 domains asked for)?

## Structure | cap | where enforced

| structure | cap | where |
|---|---|---|
| ProxyLog / TtfbLog / SwallowLog / Dbg | no buffer at all: logcat in debug builds, nothing in release; one counter | proxy/ProxyLog.kt, proxy/TtfbLog.kt, proxy/SwallowLog.kt, Dbg.kt |
| tun read buffer | 32,767 B, one for the whole loop | YtVpnService.kt |
| UdpNat table | 64 flows (16 per source), fail memo 256; 2 KiB reader buffer per flow | UdpNat.kt, YtVpnService MAX_UDP_FLOWS |
| DNS pool | 8 threads + 32 queued queries; a full queue gets an immediate SERVFAIL | DnsGate.kt boundedDnsPool(8, 32) |
| YtIpSet | 2 x 8192 IPs, eldest dropped | YtIpSet.kt maxEntries |
| EchWatch / ProxyWatch / DohBlock / InjectEvidence | counters + one string + one 512-IP set + ~45 static entries | EchWatch.kt, DohBlock.kt, InjectEvidence QUIC_IP_CAP |
| TcpBridge flow table | flowLimit(heap): 256 at 256 MiB, 64 at 128 MiB, 32 at 96 MiB; the next SYN gets RST | TcpBridge.kt |
| TcpBridge per-flow buffers | upWindow + firstFlight + readBuffer, heap-scaled; the client queue is window-bounded | TcpBridge.kt |
| proxy handler pool | 256 threads (128 tunnels + 64 MITM + 64) | SlowGuards.kt MAX_HANDLER_THREADS |
| tunnels / MITM sessions | 128 / 64 | SlowGuards.kt (TunnelLimiter) |
| request / response heads | 64 KiB x 100 headers / 256 KiB x 512, per head | Http1.kt MAX_HEAD_BYTES, MAX_RESP_HEAD_BYTES |
| OriginPool idle | 8 per host, 32 total, oldest of any host drops first | OriginPool.kt |
| forged-leaf cert cache | 64 hosts, LRU; a replaced CA drops every context | Certs.kt MAX_LEAF_CONTEXTS |
| BoundedDns | 4 lookups at once | OriginPool.kt BoundedDns |
| Watch stall guards | one per active guarded writer (bounded by flows + sessions) | SlowGuards.kt |
| filter list | file 1,000,000 B; 50 presets; 5000 keywords total; depth 16 | FilterList.kt MAX_BYTES and friends |
| injector payload cache | one built payload per filter version | PageInjector.kt VersionedCache |
| bodies being rewritten (all flows shared) | BodyBudget min(40 MiB, max(8 MiB, heap/5)); one lone flow may pass it (never two); a refused flow streams untouched | Http1.kt BodyBudget, BodyHold.takeOrAlone |
| streamed-page tails | TailBudget min(16 MiB, max(4 MiB, heap/16)) | Http1.kt TailBudget |
| rewrite of one body | (factor + 1) x size; caps 6 MiB HTML / 4 MiB JSON at 256 MiB+, scaled below (about 3.9 / 2.7 MiB at 128 MiB) | Http1.kt HeapCap.cap |
| request bodies | over 1 MiB Content-Length: streamed, not buffered; buffered chunked: 16 MiB then 413 | Http1.kt STREAM_REQ_MIN, MAX_CHUNKED |

## Worst case (1000 flows, 5000 domains)

1000 flows never exist: the table admits 256 (64 at a 128 MiB heap), the rest
get RST at once. 5000 domains hit only LRU- or count-bounded stores (64 cert
contexts, 32 idle origin sockets, 2 x 8192 IPs).

| app heap | envelope (every cap maxed at once) | realistic (heads ~8 KB each) |
|---|---|---|
| 512 MiB | 144.5 MiB (28%) | 105.5 MiB (21%) |
| 256 MiB | 144.5 MiB (56%) | 105.5 MiB (41%) |
| 192 MiB | 127.5 MiB (66%) | 88.5 MiB (46%) |
| 128 MiB | 94.6 MiB (74%) | 55.6 MiB (43%) |

The envelope is dominated by the shared rewrite budget (70 MiB at 256 MiB+,
scaled below) and the pathological case of every head-parsing relay sitting at
its head cap at the same moment (40 MiB); both are capped transients.

## Conclusion

No uncapped structure found (81 checks green, RED-first: a structure without a
finite cap would fail the model). The all-caps envelope fits even a 128 MiB
heap, and the realistic worst case stays under half of it. No defect, no code
change.
