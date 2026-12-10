# Proxy heap ceilings

> History, may be out of date (checked against the code on 2026-12-08). Still true now: BodyBudget.LIMIT 40 MiB, TailBudget.LIMIT 16 MiB, MAX_REWRITE 6 MiB, MAX_REWRITE_JSON 4 MiB, factors 8x / 12x, SMALL_BODY 32 KiB, MAX_FLOWS 256, MAX_TUNNELS 128, MAX_UDP_FLOWS 64, MAX_MITM_SESSIONS 64, MAX_HANDLER_THREADS 256, DNS 8 threads + queue 32, RewriteGate.LIMIT 6 / MIN_BYTES 256 KiB, thread ceiling 988, FD ceiling 1008, heap total about 133 MiB (sums re-added). Out of date: the tags "rc-1.39-r10/r11 only" and "proxy-slow2 only" below (both are in the code now), the old line numbers for RewriteGate (it is at Http1.kt:1402, entered near :1218), and the note about two parts to merge (they are merged).

Computed from constants, not measured. Heap limit assumed for the first tables: 256 MiB (an assumption; the AOSP reference for a 2 GB phone is a 192m heapgrowthlimit, see the last section, and the later tables run 64 to 512 MiB); target: ceiling <= 40% of 256 MiB = 102.4 MiB.
Pinned by `MemCeilingTest` (pure) and `JsonChargeTest`.

| Item | Constant | Where |
|---|---|---|
| Shared body budget | BodyBudget.LIMIT 40 MiB | Http1.kt BodyBudget |
| Tail budget (streamed HTML tails) | TailBudget.LIMIT 16 MiB | Http1.kt TailBudget |
| Largest held HTML body | MAX_REWRITE 6 MiB (mem5; was 8; real YouTube pages 1-2 MiB; bigger is streamed untouched, counted as skipped) | Http1.kt |
| Largest held JSON body | MAX_REWRITE_JSON 4 MiB (was 8, then 6; real YouTube JSON is about 1 MiB; bigger is streamed untouched and counted as skipped) | Http1.kt |
| Charge per held byte, HTML / JSON | 8x / 12x (+1x raw copy) | plainCharge |
| Request body (Content-Length) | a Content-Length over STREAM_REQ_MIN (1 MiB) is streamed and never held (Http1.kt:240, :972), so 1 MiB is the most held; up to 1 MiB it is charged 1 x the length via hold.take and read into one exact array, or streamed when the budget has no room; <= 32 KiB forced (SMALL_BODY) | Http1.kt |
| Request body (chunked) | MAX_CHUNKED 16 MiB, past it the rest is spilled and streamed (Http1.kt:498); charged 2 x each chunk (parts, then one joined copy); <= 32 KiB in total forced (64 KiB charged) | Http1.kt |
| Rewrite concurrency (was rc-1.39-r10/r11 only; now in the code) | RewriteGate.LIMIT 6, MIN_BYTES 256 KiB, top-level HTML forced | Http1.kt, `RewriteGate` |
| MITM sessions (was proxy-slow2 only; now in the code) | MAX_MITM_SESSIONS 64 | SlowGuards.kt |

## Ceiling

A flow that is the only holder is always admitted (takeOrAlone), so the ceiling is one lone body, not the 40 MiB budget:

| Case | Calculation | Total | % of 256 MiB |
|---|---|---|---|
| Lone HTML before mem5 | (8 + 1) x 8 + 16 tails | 88 MiB | 34% |
| Lone HTML after mem5 | (8 + 1) x 6 + 16 tails | 70 MiB | 27% (the lone ceiling; JSON 68 MiB is just under) |
| Lone JSON before mem3 | (12 + 1) x 8 + 16 | 120 MiB | 47% |
| Lone JSON after mem3 | (12 + 1) x 6 + 16 | 94 MiB | 37% |
| Lone JSON after mem4 | (12 + 1) x 4 + 16 | 68 MiB | 27% (the lone ceiling is HTML after mem5: 70 MiB, 27%) |
| Many flows | budget refuses growth (mem2) and decode growth (mem3): sum <= max(40 MiB, lone) + forced small bodies (<= 64 KiB each) | same as lone | |

## What RewriteGate changes (read from rc-1.39-r11 Http1.kt, not run)

The gate is entered AFTER the raw body is read (`rawBody = head`, then `needGate`/`enterGate` before the decode charge). So it limits how many rewrites (decode, String, parse) run at once (6, plus forced top-level HTML), which bounds CPU and the 8-12x copies. It does NOT bound the buffering phase: the raw read of every concurrent chunked body grew by `hold.force` before the gate. mem2 closes that (growth is charged). With both, the ceiling above holds; without mem2 the gate leaves N flows x up to 8 MiB of raw buffers.
The JSON object tree (about 4x the text, fuzz-json, not measured here) is covered only by the 12x factor.

## Open

- The thread ceiling counts the 6 name-lookup and warm-up threads (see docs/THREADS.md); the 12 misc threads are an estimate.
- Heap numbers are theory. A rig run with 6 parallel chunked 6 MiB JSON answers and a heap dump is not done.
- Small request bodies (<= 32 KiB since mem4) are force-charged per flow: 256 flows x 32 KiB = 8 MiB (MAX_FLOWS is 256 now; it was 512, which gave 16 MiB).

See "Heap of the whole app, one table" at the end of this file for the live heap of the whole app.

---

# Proxy heap, thread and file-descriptor ceilings

(This file has two parts: heap ceilings above, threads and file descriptors here.)

## Threads and file descriptors (theory from constants, not measured)

Constants: TcpBridge.MAX_FLOWS 256 (was 512), MAX_TUNNELS 128 (was 256), MAX_UDP_FLOWS 64 (was 128), MAX_MITM_SESSIONS 64, MAX_HANDLER_THREADS 256 (= 128 + 64 + 64 margin, was 448), DNS pool 8 threads + 32 queue (was 64). Pool structure unchanged.
The bridge and the proxy are in one process: a bridge flow connects to the proxy on loopback, so each proxied flow holds threads and fds on both sides.

| Constant | Before | Now | Reason (main, 22:36) |
|---|---|---|---|
| MAX_FLOWS | 512 | 256 | Chrome opens at most 6 connections per host; the 1876-thread ceiling was too high for a 32-bit phone (address space). Flow 257 gets a RST at once. |
| MAX_TUNNELS | 256 | 128 | long-lived blind tunnels; 128 is plenty for one person |
| MAX_UDP_FLOWS | 128 | 64 | QUIC and DNS of a normal phone |

| What | Count | Basis |
|---|---|---|
| Bridge flows | 256 x 2 threads (worker + upload pump) = 512 | TcpBridge pool unbounded by the pool, bounded by MAX_FLOWS |
| Proxy handlers | 256 | ThreadPoolExecutor(0, 256, SynchronousQueue): the 257th is closed at the door |
| Blind-tunnel "tunnel-up" threads | <= 128 | TunnelLimiter(128), daemon threads outside the pool |
| UDP flow readers | 64 | udpPool, bounded by MAX_UDP_FLOWS |
| DNS pool | 8 | boundedDnsPool |
| Name lookups and warm-ups | 8 (4 `ytf-dns-N`, 4 `ytf-warm-HOST`) | OriginPool, see docs/THREADS.md |
| Misc | about 12 (estimate) | tun, proxy, recover, watch, sweep, prewarm, ... |
| **Thread ceiling** | **988** (was 1876) | target of main: about 1000 |
| Address space reserved by stacks | about 988 MiB at 1 MiB per Java thread | ART default (assumption); touched memory is much less (not measured) |
| FDs, bridge flows 3 each (loopback pair + origin) | 768 | |
| FDs, direct proxy connections 2 each x (256 - 256) | 0 (handlers = flows; a direct connection takes a handler a bridge flow would use) | |
| UDP 64 + DNS 8 + 32 queued + misc 100 (estimate) | 204 | |
| FDs, idle pooled origin sockets 32 + warm-up connects in flight 4 | 36 | OriginPool MAX_IDLE_TOTAL, MAX_WARMING |
| **FD ceiling** | **1008** (was 1644) | target of main: 900 |

Targets: threads 988 vs about 1000 (reached); FDs 1008 vs 900 (not reached, 108 over). MAX_FLOWS stays 256 (main: Chrome opens many connections). FD 900 would need DNS_QUEUE 0 or fewer UDP flows; misc counts are estimates, so the rig decides. thread3 applied: handler margin 128 -> 64, DNS_QUEUE 64 -> 32.

Flow 257: the SYN is answered with RST|ACK at once, no flow, no thread (test theSynAfterTheLastFreeSlotIsAnsweredWithARstAtOnce).

Failure handling (read from code):
- EMFILE on accept: acceptLoop retries after 100 ms, the loop does not end (existing, AcceptLoopTest).
- EMFILE on an upstream connect: `Socket().openOrClose` closes the socket and rethrows IOException, so the one connection ends; DNS and UDP open paths catch Exception and return null/drop that flow.
- Thread start failure (pthread_create, reported by ART as OutOfMemoryError) was NOT handled: it escaped acceptLoop (catch Exception does not catch an Error), the SYN path in TcpBridge (tun thread) and openUdpFlow (tun thread), so the proxy thread or the tun loop died and the whole VPN went down through recoverAfterCrash. ytf-thread: `isThreadStartFailure` (pthread_create / native thread messages only; heap OOM is rethrown) refuses just that connection (close; RST for a TCP SYN; null for a UDP flow); the upload-pump start fails the one flow with an IOException.

Open:
- Real thread count and RSS per thread on the rig (`ls /proc/<pid>/task | wc -l` under 20 tabs) and `ulimit -n` of the app process.
- The 1 MiB stack, the 12 misc threads and the 100 misc fds are assumptions.

---

# Heap of the whole app, one table

This is the only whole-app heap table; the older ones (about 95, about 127, 105 to 107 and 112 MiB) were checked row by row against the code and replaced. They differed because each left out rows the others had, and two used a 64 KiB small-body size that is now 32 KiB.

Theory from constants, NOT measured. "(e)" is an estimate, not counted from a heap dump. Assumed heap limit: 256 MiB (a 6 GB phone by the AOSP table in the last section; a 2 GB phone gets 192 MiB). Each row is an upper bound; the total assumes every row peaks at the same time, which is unlikely. The Android runtime, Compose and images are not in the table.

| Item | Bound from constants | MiB |
|---|---|---|
| One lone HTML body being rewritten | (8 + 1) x 6 MiB (a flow that is alone is always admitted; JSON is 13 x 4 = 52) | 54 |
| Many flows at once | shared body budget 40 MiB refuses growth, so the sum is max(40, lone), never more than the row above | in the 54 |
| Tails of streamed pages | tail budget 16 MiB | 16 |
| Small request bodies charged by force | up to 256 handlers x 32 KiB (only the 64 MITM sessions normally hold one: 2 MiB) | 8 |
| MITM session buffers outside the budgets | 64 x about 230 KiB (e): client and origin buffered streams 8 KiB each, read buffers of 64 + 64 + 64 + 16 KiB; not all live at once | 14.4 |
| Blind tunnels | 128 x 2 directions x 32 KiB | 8 |
| Bridge upload queue | 256 flows x at most one 65535-byte window | 16 |
| Bridge read buffer | 256 x 16 KiB | 4 |
| Leaf certificate contexts | 64 x about 50 KiB (e) | 3.1 |
| Idle origin TLS sockets | 32 x about 64 KiB (e) | 2 |
| UDP NAT 64 flows, failed memo 256, ICMP limiter 512 keys | about 8 KiB per flow, 100 B per key (e) | 0.6 |
| Address set of YouTube hosts | 2 maps x 8192 entries x about 100 B (e) | 1.6 |
| DNS | no cache; 8 workers x 64 KiB buffer, 32 queued queries; tun read buffer 32 KiB | 0.6 |
| Filter list, topics, injected config | list up to 1 MB, about 4 copies (e), at most 20 000 compiled keywords | 5 |
| **Total if every row peaks together** | | **about 133** |

About 133 MiB is 52% of 256 MiB: over the 40% target (102 MiB) by about 31 MiB, and 104% of a 128 MiB heap. The two big rows are the lone page with its tails (70) and the bridge upload queue (16); the upload queue fills only while an origin is slower than the browser. The earlier 112 and 95 omitted the MITM session buffers, the tunnels and the upload queue. Differences kept on purpose: leaf contexts and idle sockets use the larger per-item estimate (50 and 64 KiB) of the tables they replace, so the total is not understated.

Open: a heap dump on a rig with 20 tabs and 6 large JSON answers at once.

## Low heap: the rewrite cap

A heap under about 175 MiB lowers the largest body that is rewritten: a page is rewritten only while (factor + 1) x size + the 16 MiB tail budget stays within 40% of the heap (factor 8 for HTML, 12 for JSON). At 128 MiB that is 3.9 MiB of HTML (9 x 3.9 + 16 = 51 MiB) and 2.7 MiB of JSON; a bigger page is streamed untouched and counted as skipped. Below 128 MiB the rewrite share tightens from 40% to a third of the heap: at 96 MiB the caps are about 1.8 MiB of HTML and 1.2 MiB of JSON. At 256 MiB and above the caps stay 6 MiB and 4 MiB, so the table above is unchanged. On 128 MiB the first row becomes 35 MiB (9 x 3.9). That row alone is not the total: with the budgets and per-flow rows that follow the heap, the whole-app worst case at 128 MiB is 124.5 MiB (97%) in "Worst case after the heap-scaled budgets", and 94.0 MiB (73.4%) once the flow limit and upload window scale too ("Worst case by heap size"). Two different limits scale with the heap: this per-body cap is 40% of the heap minus the tail budget (HeapCap.cap, Http1.kt:1325-1329); the shared body budget is a separate total, a fifth of the heap, at least 8 MiB, at most 40 MiB (BodyBudget.limit, Http1.kt:1349), so 25.6 MiB at 128 MiB and 19.2 MiB at 96 MiB.

Rows that could shrink without a behaviour change, largest first: the bridge upload queue (16 MiB, a per-flow queue that can hold the whole 65535-byte window) and the MITM session buffers (14.4 MiB, the sum of read buffers that are not all live at once). Not done here.

## Worst case after the heap-scaled budgets and the DNS length cap

Theory from constants, NOT measured. Adds the rows the whole-app table above did not have (first flight of a bridge flow, the DNS-over-TCP framer) and uses the budgets that follow the heap: the shared body budget is min(40 MiB, max(8 MiB, heap / 5)) and the tail budget min(16 MiB, max(4 MiB, heap / 16)) (Http1.kt:1349, :1315). The rewrite cap (HeapCap) still reserves the full 16 MiB of tails, the safe side.

A DNS query taken over TCP from an app is at most 4096 bytes (a longer announced length resets the flow at once); the framer buffer can double once: 256 flows x (2 + 4096) x 2 = 2 MiB. Before that cap the framer could hold 2 + 65535 bytes and double to 128 KiB per flow: 256 x 128 KiB = 32 MiB.

| Item | 256 MiB heap | 128 MiB heap |
|---|---|---|
| Shared body budget | 40 MiB | 25.6 MiB |
| One lone HTML body being rewritten ((8 + 1) x cap; cap 6 MiB at 256 MiB, 3.9 MiB at 128 MiB) | 54 | 35.2 |
| Body ceiling = max(budget, lone body) | 54 | 35.2 |
| Tails (budget enforced) | 16 | 8 |
| Small request bodies charged by force, MITM buffers, tunnels | 30.4 | 30.4 |
| Bridge upload queue, 256 x 65535 B | 16 | 16 |
| Bridge read buffer, 256 x 16 KiB | 4 | 4 |
| First flight of a bridge flow, 256 x 64 KiB (e): up to 32 KiB read plus one copy | 16 | 16 |
| DNS over TCP framer (after the cap) | 2 | 2 |
| Certificates, idle origin sockets, UDP, address set, DNS, filter list | 12.9 | 12.9 |
| **Total if every row peaks together** | **about 151** | **about 124.5** |
| Share of the heap | 59% | 97% |
| Same total before the budgets followed the heap and before the DNS cap | about 181 (151 + 30 framer) | about 162.5 (127% of the heap) |

How the rows add: 54 + 16 + 30.4 + 16 + 4 + 16 + 2 + 12.9 = 151.3 and 35.2 + 8 + 30.4 + 16 + 4 + 16 + 2 + 12.9 = 124.5. The row "small request bodies, MITM buffers, tunnels" is 8 + 14.4 + 8 from the whole-app table; the last row is 3.1 + 2 + 0.6 + 1.6 + 0.6 + 5.

What this says:
- The sum assumes every row peaks at the same moment, which no run has shown. The upload queue, first flight and framer rows are per-flow windows that fill only while an origin is slower than the client.
- On a 256 MiB heap the sum is 59%: above the 40% target (102 MiB) mostly because of the first-flight row and the lone page. On a 128 MiB heap the sum is almost the whole heap, so a phone with that heap and every pool full would run out of memory. The rows that stay fixed there are the per-flow ones (upload queue, first flight, read buffer: 36 MiB) and the MITM buffers (14.4 MiB).
- Not done: scaling MAX_FLOWS, the upload window or the first-flight copy with the heap.


## Worst case by heap size

The same model as the section above, run for app heaps from 64 to 512 MiB. Theory from constants, NOT measured. The flow limit is clamp(256 - 1.5 x (256 - heap MiB), 32, 256) flows and the upload window min(65535, max(16384, heap bytes / 4096)); at 256 MiB and above both are back at 256 flows and 65535 bytes. The scaling the previous section listed as not done is now in. Below 128 MiB four more rows tighten: the first flight is capped at the upload window instead of 32 KiB, the read buffer is heap / 8192 (8 to 16 KiB), the tail budget floor of 4 MiB applies (heap / 16 is under 8 MiB) and a lone page rewrite may use a third of the heap instead of 40%.

| App heap (MiB) | Flows | Upload window (bytes) | Worst-case total (MiB) | Share of the heap |
|---|---|---|---|---|
| 64 | 32 | 16384 | 62.1 | 97.0% |
| 80 | 32 | 20480 | 66.7 | 83.4% |
| 96 | 32 | 24576 | 71.4 | 74.3% |
| 112 | 40 | 28672 | 76.8 | 68.6% |
| 128 | 64 | 32768 | 94.0 | 73.4% |
| 160 | 112 | 40960 | 115.3 | 72.1% |
| 192 | 160 | 49152 | 130.6 | 68.0% |
| 224 | 208 | 57344 | 140.6 | 62.7% |
| 256 | 256 | 65535 | 151.3 | 59.1% |
| 512 | 256 | 65535 | 151.3 | 29.6% |

Each row charges the largest body the budgets allow, the tunnel tails, the small fixed items (43.3 MiB together) and, per flow, the upload window, the first flight with one copy (an estimate), the read buffer and the DNS-over-TCP framer (2 x 4098 B).

This table supersedes the 128 MiB column of the previous section: scaling the flow limit and the upload window with the heap brings the 128 MiB worst case from 124.5 MiB (97% of the heap) down to 94.0 MiB (73.4%).

At 64 MiB the worst case is still almost the whole heap (97%), so that heap stays outside the envelope this design covers, and at 80 MiB it is 84%. From 96 MiB up the worst case stays under three quarters of the heap.

## Worst case at 96 MiB, item by item

The whole-app model of the table above, run at a 96 MiB heap (a 1 GB phone) and locked at 90% of the heap by a model test. Theory from constants, NOT measured. "(e)" is an estimate, not counted from a heap dump. The OriginPool row is the idle origin TLS sockets of the whole-app table, named on its own here.

| Item | Bound from constants at 96 MiB | MiB |
|---|---|---|
| Body budget (covers a lone rewrite: cap about 1.86 MiB x 9 = 16.0) | min(40, max(8, 96 / 5)) | 19.2 |
| Tails of streamed pages | min(16, max(4, 96 / 16)) | 6.0 |
| Bridge flows: 32 x (upload window 24576 + 2 x first flight 24576 + read buffer 12288 + DNS framer 2 x 4098 B) | flow limit 32, the scaled per-flow rows | 2.9 |
| Small request bodies charged by force | 256 handlers x 32 KiB | 8.0 |
| MITM session buffers outside the budgets (e) | 64 x about 230 KiB | 14.4 |
| Blind tunnels | 128 x 2 directions x 32 KiB | 8.0 |
| Leaf certificate contexts (e) | 64 x about 50 KiB | 3.1 |
| OriginPool: idle origin TLS sockets (e) | 32 x about 64 KiB | 2.0 |
| UDP NAT flows, failed memo, ICMP limiter keys (e) | about 8 KiB per flow, 100 B per key | 0.6 |
| Address set of YouTube hosts (e) | 2 maps x 8192 entries x about 100 B | 1.6 |
| DNS workers (e) | 8 x 64 KiB buffer, 32 queued queries, tun read buffer | 0.6 |
| Filter list, topics, injected config (e) | list up to 1 MB, about 4 copies | 5.0 |
| **Total if every row peaks together** | | **71.4** |

71.4 MiB is 74.3% of the 96 MiB heap: under the heap itself and under the 90% lock (86.4 MiB), so no constant had to change for this heap. The fixed rows (small bodies, MITM buffers, tunnels, the (e) rows) are 43.3 MiB of the total and do not shrink with the heap; they are what keeps 64 and 80 MiB outside the envelope.

The trade-off at 128 MiB: only 64 TCP flows run at once, and a 65th connection is reset until a slot frees; uploads use a 32 KiB window. At 96 MiB it is 32 flows (the 33rd is reset), a 24 KiB upload window and first-flight cap, and a lone-page rewrite cap of about 1.8 MiB of HTML. At 256 MiB and above nothing changes.

## How much heap a phone gives an app

An app that does not declare android:largeHeap gets Runtime.maxMemory() equal to the vendor property dalvik.vm.heapgrowthlimit. This app does not declare largeHeap, so its heap is heapgrowthlimit.

AOSP reference values from frameworks/native/build (branch main, read December 2026):

| Device class | heapgrowthlimit | heapsize (with largeHeap) | Source |
|---|---|---|---|
| Low-memory phone, 512 MB RAM (hdpi) | 48m | 128m | [phone-hdpi-512-dalvik-heap.mk](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/build/phone-hdpi-512-dalvik-heap.mk) |
| xhdpi phone, 1 GB RAM | 96m | 256m | [phone-xhdpi-1024-dalvik-heap.mk](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/build/phone-xhdpi-1024-dalvik-heap.mk) |
| xhdpi phone, 2 GB RAM | 192m | 512m | [phone-xhdpi-2048-dalvik-heap.mk](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/build/phone-xhdpi-2048-dalvik-heap.mk) |
| xhdpi phone, 4 GB RAM | 192m | 512m | [phone-xhdpi-4096-dalvik-heap.mk](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/build/phone-xhdpi-4096-dalvik-heap.mk) |
| xhdpi phone, 6 GB RAM | 256m | 512m | [phone-xhdpi-6144-dalvik-heap.mk](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/build/phone-xhdpi-6144-dalvik-heap.mk) |
| Standard tablet | 48m | 256m | [tablet-dalvik-heap.mk](https://android.googlesource.com/platform/frameworks/native/+/refs/heads/main/build/tablet-dalvik-heap.mk) |

The Android 5.1 Compatibility Definition Document, section 3.7, sets a floor by screen density: a phone-sized screen must give an app at least 80 MB at xhdpi, 128 MB at xxhdpi and 256 MB at xxxhdpi (https://source.android.com/docs/compatibility/5.1/android-5.1-cdd).

Verdict: 128 MiB is not an AOSP default for any current RAM class. The defaults step from 96 MiB at 1 GB RAM straight to 192 MiB at 2 GB RAM and above, so a current phone gives either less than 128 MiB or clearly more. A 128 MiB heap still appears on older phones (the CDD floor for a xxhdpi phone screen is 128 MB) and on vendor builds that pick a value between the AOSP steps. So it is possible but not the common case, and every value above is a default that the device maker can override. The worst case table in the previous section covers 64 to 512 MiB; the rows that matter most for entry-level phones are 96 MiB (1 GB RAM) and 64 MiB, which does not fit.

The app does not have to trust these tables: it reads its own heap at runtime with Runtime.maxMemory() and scales the budgets, the flow limit and the upload window from that value.
