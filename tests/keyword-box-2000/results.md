# keyword box, 2000 lines (STAND-IN in node, NOT the JVM, NOT a phone)

No java or kotlinc on dev, so no Kotlin was compiled or run. Tree 8d7741cb. `NODE_PATH=<jsdom> node tools/keyword-box-2000-bench.js 8d7741cb`
2000 lines: plain, =exact, ^starts, `!exclusion`, Vietnamese accents, full-width text with a trademark sign, long phrases. 500 titles, none match (worst case: every title scans all 2000 keywords).

Part A is a hand port to JS of JsonFilter.kt norm(), the Kw constructor and Kw.matches (the Kotlin keeps a plain list and scans it; it has no Aho-Corasick index, only injection.js has one).
Part B runs the real injection.js in jsdom with the same lines.

| what | first run ms | p50 ms | p95 ms |
|---|---|---|---|
| A: compile 2000 Kw (norm + parse) | 5.5 | 3.1 | 5.5 (15 reps) |
| A: norm 500 titles + linear match against 2000 Kw | 17.8 | 15.4 | 23.8 |
| B: injection.js script eval with 2000 lines (norm + index build) | 29.7 | 14.5 | 29.7 (10 reps) |
| B: sweep of 500 cards, cold | | 23.4 | 39.0 |
| B: sweep of 500 cards, warm | | 9.6 | 13.8 |

Reading: in V8 the compile is milliseconds and the matching of 500 titles against 2000 lines is about 15 ms. JsonFilter.kt's own comment records the Java indexOf pass at 0.07 s for 2000 keywords x 500 titles ("Java copy, measured"), which is the same order as part A's match line; that number was not re-measured here.
What this does not tell: java.text.Normalizer and kotlin Regex speed on the JVM, JIT warm-up on a phone, the real time of Kw() on an Android CPU. The first-run column is V8 cold, not JVM cold.
Needs a JVM or a device run to answer: compile time of 2000 Kw on Android, time to first filtered response after a settings change.
