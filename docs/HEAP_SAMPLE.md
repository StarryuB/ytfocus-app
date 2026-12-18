# Heap sampler under load (rig)

Goal: replace the estimate in `docs/MEMORY.md` (about 133 MiB, 52% of 256 MiB, every row at its peak, not measured) with a peak read from a device. `tools/heap-sample.sh` is written, NOT RUN on a device. The dry run below used a fake adb with canned text only.

## What already exists
- `tools/heap-probe.sh` (see `docs/HEAP_PROBE.md`) samples after 5, 10 and 20 browser tabs. It reads `dumpsys meminfo`, `/proc/<pid>/status` and `/proc/<pid>/fd`, and can take an hprof. It does not hold a heavy load and takes a few samples per step, so it can miss a short peak.
- No `androidTest` folder, and no code in the app calls `Debug.getNativeHeapAllocatedSize` or `Runtime.totalMemory`. The only heap numbers in the repo are the estimates in `docs/MEMORY.md` and the probe above. Adding an in-app logger was not done.

## What the sampler adds
`tools/heap-sample.sh` samples every INTERVAL seconds (default 2) for DURATION seconds (default 120) and keeps the peak of: Java heap allocated (the Dalvik Heap row, Heap Alloc), Java heap size, native heap, PSS, VmHWM and VmRSS, threads, fds. It also looks in logcat for OutOfMemoryError, `pthread_create` and "Too many open files". The report has PASS / FAIL / UNKNOWN lines: Java heap peak at most 40% of the device heap limit, threads at most 1000, fds at most 1008 (the same targets as the probe). UNKNOWN means the number could not be read, never a guess. If the app process changes or dies, it stops, says so, and exits 3.

dumpsys meminfo takes about 1 s per call, so a peak shorter than 2 to 3 s can still be missed. VmHWM is the kernel's own peak RSS and does not depend on the sampling rate (RSS, not Java heap).

## Run (rig agent, filter on, app running)
1. `adb shell pm list packages | grep ytfocus` to confirm the id (set `PKG=` if it differs). Rig: `ADB="adb -s 127.0.0.1:5555"`, run under the rig lock, restore the VPN afterwards.
2. `node tools/heap-probe-test.js` (must print ok).
3. Start the load (below), then in another shell: `DURATION=180 LABEL="64 hosts + 16 MiB upload" tools/heap-sample.sh`. Or pass `LOAD_CMD='node my-load.js'` and the sampler starts and stops it.
4. Read `heap-sample-out/<time>/report.md`. Keep `samples.jsonl` and `meminfo-*.txt`. For an hprof at the peak, run `tools/heap-probe.sh` with `DUMP=1` while the same load is still running.

## The load
The proxy only accepts connections that carry a per-process random token, so a script on the host cannot talk to it directly. The load has to go through the VPN like real traffic: from the rig browser, driven by `tools/rig-cdp.js` (it already opens a tab through the browser's DevTools port 9333).
- 64 MITM sessions at once: one MITM session is one browser connection to a YouTube host through the filter. A browser opens at most 6 per host, so open about 12 or more different YouTube hosts in parallel (for example the m, www, i, i9, yt3, rr-style video hosts that a page really uses) from several tabs, and hold the connections open (long responses or a paused video). Count them from the app side: `dumpsys meminfo` prints "OpenSSL Sockets" and the sampler records threads, which grow with each session. If the count stays under 64, say so in the report: the measured peak then belongs to that count.
- Two upload probes, from a tab on https://www.youtube.com, through `Runtime.evaluate`, with `fetch` and `method:"POST"` to a path under /youtubei/v1/. (a) Content-Length: a body of `new Blob([new Uint8Array(1024*1024)])` (1 MiB, the most that is held; STREAM_REQ_MIN, Http1.kt:240 (STREAM_REQ_MIN), :982). It is charged 1x while it is read, so two at once should show about 2 MiB on the body budget. A bigger Content-Length body (16 MiB too) is streamed to the origin and never charged, so it does not move the budget. (b) Chunked: a `ReadableStream` body with `duplex:"half"` (Chrome 105 or newer) that writes 16 pieces of 1 MiB. It is charged 2x per 64 KiB block while it is buffered (Http1.kt:522 (hold)), up to 16 MiB of body (MAX_CHUNKED, Http1.kt:498); past that, or when the budget has no room, the rest spills and streams on. By the code, on a 128 MiB heap the budget (about 25.6 MiB) runs out near 12.8 MiB of one chunked body, and a second one at the same time spills sooner. Run each twice at the same time. Since 0561a247 a chunked upload is never refused 413, neither for its size nor for a busy budget.
- These snippets are not in the repo as a script and were not run. The rig agent should say exactly what load it really produced (tabs, hosts, uploads, duration) in the report.

## Not covered
- A test origin that serves a 6 MiB HTML page or six 4 MiB JSON answers at once (the rewrite ceiling). YouTube does not serve those on demand.
- The dry run did not check how real `dumpsys meminfo` prints on the rig build. `docs/HEAP_PROBE.md` says the parser matched a real one.
