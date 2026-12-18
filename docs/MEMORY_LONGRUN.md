# Memory over days without a restart (audit 2026-12-08, one defect found and fixed)

Every structure that could grow while the app runs for days, and its ceiling. Read from the
source, not run. Per-request ceilings (flows, threads, body budgets) are MEMORY.md; this file is
about growth with TIME, not with one request.

| Structure | Ceiling | Evidence |
|---|---|---|
| TtfbLog / ProxyLog | No buffer at all: `sink` is a test seam (null in the app), lines go to logcat only, and only in debuggable builds (Dbg.kt:10 (init)). The logcat ring belongs to the OS and is bounded by the platform | TtfbLog.kt:4 (TtfbLog), ProxyLog.kt:4 (ProxyLog) |
| InjectEvidence.Tracker | Counters clamp at Int.MAX_VALUE (InjectEvidence.kt:79 (inc)); the QUIC set is capped at 512 addresses (InjectEvidence.kt:21 (QUIC_IP_CAP), InjectEvidence.kt:90 (quicDropped)); the canary is one timestamp, forgotten after 10 min (InjectEvidence.kt:11 (CANARY_TTL_MS)). Whole tracker is O(1) | InjectEvidence.kt |
| DohBlock | Fixed name and IP sets plus one atomic counter | DohBlock.kt:46 (refused) |
| OriginPool (keep-alive connections) | At most 8 idle per host, 32 idle in total, 4 warm-ups in flight (OriginPool.kt:234-237); an idle socket dies after 30 s (OriginPool.kt:27); a warm-up that finishes with no taker is closed (OriginPool.kt:100-101); clear() drops all on a network change, shutdown() on stop. A hung origin cannot hold a socket: read 30 s, connect 15 s, handshake 15 s, DNS 5 s (OriginPool.kt:11-17). Host keys are bounded by the target host list | OriginPool.kt |
| DNS cache | There is none: DnsUpstream keeps one preferred-server index and nothing else (DnsUpstream.kt:14 (preferred)); answer TTLs are used per answer, never stored | DnsUpstream.kt |
| Topic draft / saved state | SAVED_TEXT_MAX_CHARS 50_000 per saved copy (SavedText.kt:12 (SAVED_TEXT_MAX_CHARS)); a longer draft is not put in the Bundle at all (it is already flushed to DataStore). Pinned by SavedStateSizeBoundPinTest | SavedText.kt |
| Page heap: match memo | At most 4096 entries or 1 M characters, then cleared and rebuilt (injection.js:480) | injection.js |
| Page heap: observer batch | At most 3000 mutation records judged per callback, a bigger dump marks the page once (injection.js:2200-2201); the trailing checks batch at 120 ms (injection.js:2265); dirty[] drains per animation frame with a 400 ms backstop for a hidden tab (injection.js:1122 (markDirty)) | injection.js |

## The defect this audit found (fixed on the same branch)

flushDirty judges at most 300 distinct nodes per round and re-queues the rest for the next
round. The re-queue block had been pasted twice (a bad merge), so each round queued the
remainder twice: while a feed keeps mutating, dirty[] held the same nodes several times over
and grew without a ceiling, and each spare entry pinned a DOM node. This is exactly the
"grows with runtime" class. RED pin: DirtyRequeueOncePinTest (one carry-over per round, no
sweep after the loop). Fix: the first copy, including its leftover ancestor sweep, is removed;
the single remaining carry-over is injection.js:1003. The node storm bench
(tools/mutation-storm-test.js) is the behavioral anchor; it was not run here.

## Nit, not a defect

Tracker.blindFallback (InjectEvidence.kt:111) increments without the clamp its neighbours use:
a 4-byte counter either way, unreachable in practice (2^31 blind fallbacks). Noted for the next
touch of that file.
