# scroll continuation (jsdom stand-in, NOT Chrome, NOT a phone)

Tree 8d7741cb. `NODE_PATH=<jsdom> node tools/scroll-continuation-bench.js 8d7741cb home,search,watch 200,2000 5 300`
A page with 20 judged cards gets 20 batches of 20 cards (every 5th matches keyword 1), one batch every 300 ms, 5 reps: 400 matching cards per cell.
Hide latency: from the insertAdjacentHTML call to the class change reaching a MutationObserver of the bench (a microtask after the change).
Visible at a frame: the bench runs a 60 Hz rAF loop in jsdom and checks from setTimeout(0) after each rAF callback (after all rAF callbacks of that frame, a stand-in for the paint). jsdom's rAF is a 16 ms timer, not a display.

| page | keywords | hide latency ms p50 / p95 / max | matching cards visible at a frame (of 400) | most frames one card was visible | not hidden at end | non-matching cards hidden |
|---|---|---|---|---|---|---|
| home | 200 | 12.3 / 18.8 / 29.4 | 8 (2%) | 1 | 0 | 0 |
| home | 2000 | 13.0 / 17.9 / 18.6 | 16 (4%) | 1 | 0 | 0 |
| search | 200 | 11.8 / 18.3 / 18.5 | 8 (2%) | 1 | 0 | 0 |
| search | 2000 | 12.1 / 17.9 / 18.8 | 8 (2%) | 1 | 0 | 0 |
| watch | 200 | 12.0 / 17.6 / 19.0 | 8 (2%) | 1 | 0 | 0 |
| watch | 2000 | 12.7 / 18.5 / 20.6 | 12 (3%) | 1 | 0 | 0 |

Reading: a new matching card is hidden about one rAF interval (16 ms) after it is added, in the next frame's flush; p95 under 21 ms in every cell, keyword count (200 vs 2000) changes it by under 1 ms at p50. 2-4% of matching cards were visible at one frame check (never at two). The counts come in groups of 4 (one batch's matching cards), so it is whole batches, 2-4 batches of 100. Why those batches were seen was not investigated.
Not checked: phone, Chrome, a real vsync, YouTube's own scroll and layout work, batches larger than 20, a different gap than 300 ms.
