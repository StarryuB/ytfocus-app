# scanCard ancestors (jsdom stand-in, NOT phone/Chrome/JVM)
before = a58d22e2 (abf17af6~1), after = abf17af6. Bench: tools/scan-card-ancestors-bench.js <rev> [N] [secs]. 50 title mutations/s, 1 keyword, 4-core build box.
depth = containers per card (1 = video-with-context; 2 = rich-item > compact-video; 3 = rich-item > lockup > compact-video).

scanCard calls (deterministic, N=2000, 8 s): depth1 399/399, depth2 399 -> ~797, depth3 399 -> ~1195 (x1, x2, x3).
scanCard per-call p95 ms: flat or lower (0.10-0.18 before and after).
flush p95 ms, N=2000 (4 runs of 8 s, 2 before + 2 after, sequential): before d2 5.1/8.2, d3 4.9/6.1; after d2 6.3/6.7, d3 5.2/7.3. Same rev varies 5.1 vs 8.2, so +-30% is noise; no clean +20% signal.
First run (15 s, both revs in parallel, N=500/2000): flush p95 d2 N2000 4.66 -> 5.78 (+24%), d2 N500 1.45 -> 1.66 (+14%), d3 N2000 6.28 -> 6.10, d3 N500 1.61 -> 1.30. Parallel run, noisy.
Not measured: phone, real Chrome, flush with big bursts (dirty list near the 3000 cap).
