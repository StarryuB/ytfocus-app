# injection.js cold start (jsdom stand-in, NOT Chrome, NOT a phone)

Tree 8d7741cb. `NODE_PATH=<jsdom> node tools/startup-cold-bench.js 8d7741cb 20,500 10`
Fresh jsdom window per rep, 10 reps (V8 is warm after rep 1). Cards arrive by innerHTML right after the script; every 5th card matches keyword 1. Times start at the beginning of the script eval.
They include building the cards in jsdom (innerHTML) and the rAF wait, so "first hidden" is an upper bound on the injection's own work. cpu = whole process cpu from eval to quiet (includes the bench's 5 ms polling).
0 keywords hides nothing, so there is no first-hidden time.

| page | keywords | cards | eval ms p50 | first hidden ms p50 / p95 | all matching hidden ms p50 | cpu ms p50 / p95 |
|---|---|---|---|---|---|---|
| home | 0 | 20 | 2.3 | - | - | 9.7 / 31.2 |
| home | 200 | 20 | 1.8 | 22.0 / 28.8 | 22.0 | 11.8 / 25.7 |
| home | 2000 | 20 | 3.5 | 24.0 / 28.7 | 24.0 | 13.3 / 30.4 |
| home | 0 | 500 | 1.4 | - | - | 40.7 / 78.6 |
| home | 200 | 500 | 1.9 | 56.0 / 66.9 | 56.2 | 65.0 / 204.1 |
| home | 2000 | 500 | 3.6 | 63.4 / 66.5 | 63.5 | 70.4 / 82.5 |
| search | 0 | 20 | 1.2 | - | - | 3.8 / 58.8 |
| search | 200 | 20 | 1.8 | 21.5 / 22.8 | 21.5 | 10.3 / 20.0 |
| search | 2000 | 20 | 4.3 | 23.3 / 27.3 | 23.3 | 17.5 / 27.9 |
| search | 0 | 500 | 1.2 | - | - | 24.9 / 43.3 |
| search | 200 | 500 | 1.9 | 53.7 / 57.3 | 53.8 | 52.8 / 102.0 |
| search | 2000 | 500 | 4.5 | 52.1 / 57.7 | 52.3 | 62.7 / 96.2 |
| watch | 0 | 20 | 1.0 | - | - | 2.2 / 51.8 |
| watch | 200 | 20 | 3.1 | 25.2 / 31.4 | 25.2 | 9.3 / 23.1 |
| watch | 2000 | 20 | 5.2 | 30.4 / 33.7 | 30.4 | 15.9 / 28.9 |
| watch | 0 | 500 | 1.3 | - | - | 24.3 / 67.6 |
| watch | 200 | 500 | 2.3 | 71.9 / 102.0 | 72.1 | 61.3 / 117.4 |
| watch | 2000 | 500 | 4.3 | 65.0 / 91.1 | 65.1 | 69.1 / 128.5 |

Every run hid exactly the expected cards (4 of 20, 100 of 500).
Against a 100 ms budget (the figure main gave; not read from a file): 20 cards: first hidden 21-30 ms p50, cpu p50 2-18 ms, all under 100 at p95. 500 cards: cpu p50 41-70 ms; p95 is above 100 in 4 of the 6 cells with 500 cards that hide cards (home 200 kw 204 ms, search 200 kw 102 ms, watch 200 kw 117 ms, watch 2000 kw 128 ms; p95 of 10 reps, jsdom GC spikes likely, not shown). Keyword count has a small effect: script eval grows from 1-2 ms (0 kw) to 3.5-5.2 ms (2000 kw); first hidden at 20 cards moves by 2-5 ms between 200 and 2000 keywords.
Not checked: phone, Chrome, a page where cards exist before the script (document_start injection), network. jsdom timings do not transfer to a phone.
