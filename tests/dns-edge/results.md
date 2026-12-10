# DNS relay and UDP NAT edge model

Model: `dns-edge-model.mjs` (run: `node dns-edge-model.mjs`, exit 0).

Question: hostile or unusual DNS traffic through the tun (UDP 53 relay, DoH
blocking, DNS over TCP framing) and the UDP NAT table - does every edge
resolve deterministically, and are memory, fds and parser loops always
bounded?

## Bounds taken from the code

- DNS worker pool: `DNS_THREADS` 8 + `DNS_QUEUE` 32; a full queue makes
  execute() throw and the tun loop answers SERVFAIL at once
- a queued query older than `DNS_MAX_AGE_MS` 5 s is dropped when picked up
  (`dnsFresh`)
- upstream: `resolveTimed` gives each server at most `perServerMs` 1000 ms and
  the whole lookup `totalMs` 3000 ms; one protect()-ed socket per query
- a reply is accepted only with the same transaction ID, QR=1 and the echoed
  first question (case-insensitive, RFC 1035 0x20 randomisation); bogus
  datagrams cost one bounded receive each, the deadline ends the loop
- oversized answers: `fitReply` cuts after the question and sets TC when the
  reply exceeds min(`clientPayload` (EDNS, else 512), `TUN_MAX_PAYLOAD` 1472);
  a TC answer makes the TCP path re-ask over TCP (`dnsQueryForTcp`)
- parser: `questionEnd`/`qname` refuse pointers in a question and names over
  255 bytes; `aRecords` caps name hops at 128 and records at 64, and any
  out-of-range read throws into the tolerant catch
- NAT: `MAX_UDP_FLOWS` 64 flows, at most 16 per source port
  (`max(8, maxFlows/4)`), idle 30 s swept every 5 s, failed-open memo capped
  at 256 with a 1 s backoff; every eviction and the final closeAll() close
  the fd
- DNS over TCP: `DnsTcpFramer` treats a length under 12 as framing abuse
  (bad, buffer dropped) and holds at most 2 + 65535 bytes;
  `DNS_QUERY_MAX` 4096 for client queries at the bridge

## Results

| edge | outcome |
|---|---|
| datagram under 12 bytes | no local answer, forwarded upstream verbatim; upstream null -> SERVFAIL needs a header, so silence (client retries) |
| question cut mid-label | `questionEnd` -1; upstream null -> header-only SERVFAIL (QDCOUNT 0, no broken question promised) |
| compression pointer in a question | malformed, never followed |
| encoded name 255 B accepted, 256+ refused | parser bound |
| fake QDCOUNT=1000 | local answers need exactly 1; the first question still parses; `aRecords` stays bounded |
| answer 673 B, no EDNS | TC, cut after the question, counts zeroed |
| answer 2113 B, EDNS 4096 | TC (tun 1472 dominates) |
| answer 1457 B, EDNS 4096 | forwarded whole |
| oversized answer with a broken question | 12-byte TC header, no counts promised |
| upstream sets TC | retried over TCP, full answer delivered |
| name pointing at itself | hop cap 128, partial result, no loop |
| ANCOUNT=65535 with 2 real records | capped at 64 iterations, ends at the wire end |
| reflected query (QR=0), wrong txid, different question | not an answer |
| 0x20 case-randomised echo | accepted |
| 5000 bogus datagrams before the real one | answer found; one bounded receive each |
| bogus-only flood | the 1000 ms/server deadline ends the loop |
| duplicate txid on concurrent queries | separate sockets, no cross-over |
| HTTPS(65)/SVCB(64) | local NODATA, upstream never asked |
| DoH host name | local NXDOMAIN; strict Private DNS host exempt |
| 1000 q/s x 5 s (capacity 160/s) | 832 relayed, 4168 immediate SERVFAIL, queue never over 32, no fd spent on refusals |
| 1000 tuples from one source port | per-source cap 16 |
| 100 tuples from distinct ports | table never over 64, LRU evicted with close() |
| idle 30 s | sweep expires and closes every flow |
| failed open | not retried for 1 s; fail memo capped at 256 |
| TCP message dribbled in 3 B chunks | reassembles exactly once |
| TCP length < 12 | framing abuse, buffer dropped |
| TCP length 65535 | accepted, held bytes bounded |

## Conclusion

Every edge resolves deterministically - a local answer, a relayed answer,
TC, SERVFAIL, or silence for a datagram too short to answer - and every
parser loop, table, pool and buffer sits inside a coded bound. No infinite
loop, no unbounded growth, no fd leak found; no code change came out of this
model.
