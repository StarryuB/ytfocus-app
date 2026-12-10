# DNS and IPv6 edge model (the DNS path through the tunnel)

Model: `dns-ipv6-edge-model.mjs` (run: `node dns-ipv6-edge-model.mjs`, exit 0). The DNS
helpers are ported from the code (questionEnd, qname, nodataFor, servfail,
clientPayload, fitReply, isReplyTo, aRecords, resolveTimed), not stubbed.

Question: the DNS relay (UDP port 53 in the tun loop, DNS-over-TCP in the
bridge) against big or malformed queries, truncation, IPv6-less phones and
dead upstreams - is every query answered or refused inside a coded bound?

## Bounds taken from the code

- upstream: 1000 ms per server, 3000 ms total across 8.8.8.8, 1.1.1.1 and the
  network's own resolvers (the last one that answered goes first)
- a queued query older than 5000 ms (dnsFresh) is silently dropped; a full
  queue (8 threads + 32) is refused with an immediate SERVFAIL
- a reply is capped at min(the client's EDNS payload, the tun's 1472); bigger
  becomes header + question with TC
- aRecords scans at most 64 answers and 128 name hops, and keeps the partial
  list on a truncated record

## Results

| edge | outcome |
|---|---|
| plain query | payload 512 assumed |
| EDNS advertising 4096 / under 512 | honoured / floored at 512 |
| reply over the advertised size but under 1472 | relayed whole |
| reply over the tun cap (even EDNS 4096) | header + question with TC; the question stays so the client can match it |
| upstream answers TC on UDP | relayed; the client's TCP retry gets UDP-first then TCP upstream, the whole answer |
| TCP upstream also down | the truncated UDP answer stands, never a silent drop |
| AAAA for a YouTube name | NODATA locally; the browser stays on IPv4 (the tunnel is IPv4-only) |
| AAAA for another name | relayed; the IPv6 attempt gets ICMPv6 unreachable at once, the browser falls back to IPv4 |
| IPv6 multicast / ICMPv6 / extension headers | dropped silently, no error storm |
| 10-CNAME chain | relayed untouched; aRecords still finds the A record at the end |
| 100 claimed answers / truncated record | 64-record cap / partial list, no throw |
| name pointer in the question, label over 63 | malformed; local filters stay out, the query is relayed as-is; FORMERR comes back by id + QR |
| QDCOUNT=0 | relayed; the FORMERR (no question) is matched by id + rcode and relayed back |
| query under 12 bytes | no SERVFAIL possible; silently dropped, the client retries |
| reflected query (QR=0), wrong id, different question echo | never accepted as a reply (echo compared case-insensitively for 0x20 randomisation) |
| two queries sharing a transaction ID | per-query sockets and the question echo keep them apart; a true dup is the client's to drop |
| every upstream silent | null after at most 3000 ms, then SERVFAIL |
| first server SERVFAILs | the next is tried; its answer wins (measured 130 ms in the model) |
| all SERVFAIL fast | the first SERVFAIL is relayed (measured 100 ms) |
| pool saturated | immediate SERVFAIL (queue full) or a silent drop past 5000 ms (the client has retried) |

## Conclusion

Every edge is answered or refused inside a coded bound; the slowest answer a
client waits for is 3000 ms of upstream silence plus queue scheduling, and a
query that would wait longer is dropped instead of answered too late. No
defect found, no code change.
