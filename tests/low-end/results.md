# Low-end device model

Model: `lowend-model.mjs` (run: `node lowend-model.mjs`, exit 0). Question:
what does one YouTube page through the MITM proxy cost on a weak phone (1-2 GB
RAM, 4 slow cores, Android 8-9 Go)? The manifest has no largeHeap, so the
heap-scaled caps (HeapCap.cap) are what such a device gets.

## Step | peak memory | copies

540 KiB page (QA range 430-540 KiB), split assumed head 200 KiB / tail 340 KiB:

| step | peak memory | full copies |
|---|---|---|
| TLS MITM handshake | ~0 (forged cert cached, LRU 64, prewarmed hosts) | 0 |
| gzip decode | 32 KiB tmp, streamed | 0 |
| head scan | raw tee + decoded buffer, 2 x head, each <= 1 MiB | 2 (head only) |
| prefix emit | 1 x head | 1 (head only) |
| tail hold | 1 x tail in parts; chunks before the JSON script go out and free | 1 (tail) |
| flushSafe cut scans | transient String per scan, freed each scan | 0 held (GC churn) |
| tail rewrite instant | tb + UTF-8 String + rewritten String + splice + out: 8 x tail | 5 held at once (tail) |
| embedded JSON filter | org.json tree ~4x the ~300 KiB ytInitialData text | inside the rewrite window |
| chunked write-out | from the same arrays | 0 |

Peak one page: ~4.6 MiB transient (charged: 2 MiB head reserve + 2x tail to
TailBudget). Five tabs at once: ~23 MiB before the shared budgets clamp;
BodyBudget (25.6 MiB at a 128 MiB heap, 19.2 at 96) and TailBudget (8 MiB at
128, 6 at 96) cap the totals - what does not fit is streamed unrewritten,
never queued. The heap-scaled rewrite cap still admits the 540 KiB page down
to a 96 MiB heap (cap ~1.8 MiB there). RewriteGate runs at most 6 rewrites;
top-level pages force-enter but are counted.

## Time per page (ESTIMATE, no device run)

gzip ~36 ms + UTF-8 passes ~11 ms + flushSafe scan churn ~20 ms + embedded
JSON parse/filter ~48 ms + splice ~10 ms + TLS ~20 ms per new connection ~
**135 ms added on a slow 4-core**. Estimates from the operations on the code
path at conservative low-end ARM throughputs, not measurements.

## Copy hotspots (>2 whole-body copies)

1. Buffered fallback (non-stream path and /youtubei JSON): raw + decoded +
   String (+ org.json tree) + rewritten + bytes - 5-6 whole-body copies, but
   capped by rewriteCapHtml/Json and BodyBudget, and it is the fallback, not
   the page path. No sure safe fix - recorded only.
2. flushSafe converts the held tail to String once per tag-bearing 32 KiB
   chunk (cut-point scan): O(n) churn per chunk, bounded by TAIL_CAP. Recorded
   only.

## Conclusion

Stream-first design: the page path never buffers a whole body; every step's
copies stay inside the documented factor 8, and shared budgets clamp 5
parallel tabs to under a third of a 96 MiB heap. 22 checks green. RED-first:
no copy site with a sure safe fix found; the two hotspots above are recorded,
not changed. No code change.
