# flash frame: why 2-4% of matching cards were "visible at a frame" (jsdom stand-in)

Result: a bench artifact, not an injection.js bug. injection.js is untouched. Tree 8d7741cb.

## Cause (measured)
The first bench (98eff4ba) checked the page from a setTimeout(0) queued by a rAF callback. When a frame ran just before a batch insert (1.1 ms before, 5 times in the diagnostic runs), that frame's check timer ran AFTER the insert and saw the new cards still unhidden. The check belongs to a frame that was already over before the cards existed, so no paint could show them.
Diagnostic run (batch time = 0; frame starts and the check results, number = matching cards unhidden at that check):
- rep 0 batch 1: frames at -17.4, -1.1, +15.2; checks at -16.3 (0), +8.0 (4 cards unhidden), +19.2 (0). Hide at +18.1. The check at +8.0 is the one of the frame at -1.1.
- rep 1 batch 5: frames -16.6, -1.1, +15.4; checks -15.5 (0), +5.2 (4), +17.5 (0). Hide at +17.4.
- rep 1 batch 6, rep 1 batch 7, rep 0 batch 1 (second run): same shape, check at +5.6 / +5.8 / +9.0 with 4 unhidden, next check 0, hide at +17.0 / +17.2 / +18.8.
Every flash had the pattern frame at about -1.1 ms, then insert, then late check. That also explains why the count came in groups of 4 (one batch).
Order inside the injection is as designed: the insert's MutationObserver microtask marks the cards dirty and requests a rAF, and the next frame's flush hides them (hide 12-19 ms after the insert, the next 16 ms frame). jsdom runs all rAF callbacks of a frame in one loop (Window.js runAnimationFrameCallbacks, a snapshot), so the injection's callback runs in the first frame that starts after the insert, as the bench's own callback does.

## RED then GREEN
RED: the bench of 98eff4ba reported 8-16 of 400 matching cards visible at a frame in every cell (see tests/scroll-continuation/results.md).
GREEN: tools/scroll-continuation-bench.js now counts a card only for frames that started after it was added, and exits 1 if any matching card is visible at a frame. Same scenario, 5 reps, 400 matching cards per cell:

| page | keywords | hide latency ms p50 / p95 / max | visible at a frame | not hidden at end |
|---|---|---|---|---|
| home | 200 | 13.4 / 30.9 / 49.1 | 0 | 0 |
| home | 2000 | 13.0 / 17.8 / 18.7 | 0 | 0 |
| search | 200 | 12.3 / 18.0 / 19.7 | 0 | 0 |
| search | 2000 | 11.8 / 17.7 / 19.4 | 0 | 0 |
| watch | 200 | 12.6 / 17.9 / 19.6 | 0 | 0 |
| watch | 2000 | 12.1 / 17.8 / 18.6 | 0 | 0 |

Exit code 0. The one slow cell (home 200 kw, p95 30.9, max 49.1) did not repeat in the earlier run (18.8 / 29.4) in the same way; not explained, load on dev was not recorded.
This is a statement about this bench and jsdom only. It does not show that a real device never paints a matching card: the hide waits for the next rAF (up to one frame), and on Chrome the insert and the rAF order follow the browser's own rendering update. Not checked: phone, Chrome, vsync, layout work by YouTube.
