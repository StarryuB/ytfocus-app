# keyword index heap (V8 in jsdom stand-in, NOT Chrome, NOT a phone)

Tree 8d7741cb. `NODE_PATH=<jsdom> node --expose-gc tools/keyword-index-heap-bench.js 8d7741cb <lines> 200`
One configuration per process, double gc before every reading, 3 runs each (identical to 0.01 MB). Lines: plain terms, =exact, accent text with !exclusion, long phrases. Search page, 200 cards scanned once.

| lines | base jsdom MB | after script eval MB | after first scan of 200 cards MB | eval delta | scan delta | total delta |
|---|---|---|---|---|---|---|
| 0 | 29.52 | 30.42 | 31.85 | 0.90 | 1.44 | 2.33 |
| 200 | 29.54 | 30.95 | 35.28 | 1.41 | 4.33 | 5.74 |
| 2000 | 29.76 | 34.70 | 39.03 | 4.95 | 4.32 | 9.27 |

2000 lines against 0 lines: +4.05 MB after the script eval (about 2 KB per line), +6.94 MB after the first scan.
200 lines: +0.51 MB after eval, +3.41 MB after the first scan.
The scan delta is the same at 200 and 2000 lines (4.3 MB) and larger than at 0 lines (1.4 MB): part of the first-scan cost appears as soon as there is any keyword, and does not grow with the line count. What it holds was not looked at (no heap snapshot).
Reading: the index and parsed lines for 2000 lines cost about 7 MB of V8 heap in this setup. The index is built lazily on the first match call, and the scan delta at 2000 lines holds that build plus the memo (capped at 4096 entries / 1 MB of text).
Not checked: Chrome or WebView heap, a phone, lines with very long text, keywords added at runtime.
