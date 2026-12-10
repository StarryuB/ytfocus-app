# injection.js memory growth (jsdom stand-in, NOT phone/Chrome). Tree abf17af6.
Bench: tools/memory-growth-bench.js <rev> [total]. Env: MODE=recycle|grow, NOINJ=1, OBS=1, KWN=<n kw>, QS=1, PATCH. One config per process, gc x2 before each reading.
Endless scroll, 50 unique-title cards per 30 ms, 1 in 10 matches, 2000 keyword lines (mixed styles), heap every 1000 cards.

recycle (YouTube drops old cards, ~300 live), 10000 cards, 2000 kw:
  with injection: 31.1 -> 43.9 (warm-up, 1000 cards) -> 39.9 MB at 10000; slope 0.04 MB/1000 cards (2nd half). FLAT. 30 of 300 live cards hidden.
  without injection (control): 29.5 -> 31.7 MB, slope 0.01.
=> no leak: nothing keyed by removed cards survives (no WeakMap/Set/per-card cache in injection.js; the only cache is the matcher memo, capped at 4096 and cleared).
grow (nothing removed, N live cards), 10000 cards:
  with injection 31.1 MB/1000 cards (345 MB total); control without injection 4.5 MB/1000 (jsdom DOM itself); empty MutationObserver on the document 4.5.
  Same 31 with 1 keyword and with 2000 (not the keyword list). Keywords=0 -> 4.5 (scanCard returns before touching the card).
  Not the matcher: PATCH cardBlocked->false 33.7; PATCH title->"" 26.2. Plain querySelector/closest/getAttribute/classList on each new card with no injection: 11.5.
  So the extra cost is per LIVE card, tied to selector calls on the card; part of it reproduces without injection.js (jsdom selector engine), the rest (~20 MB/1000) is not isolated.
Not measured: Chrome/phone heap; whether the remaining per-live-card cost exists in real Chrome (jsdom-only is NOT proven). No RED, no fix: no linear growth with recycled cards.

## Bisect of the grow-mode cost (abf17af6, 5000 cards, 1 kw, MB per 1000 live cards, jsdom)
control no injection 4.5 | control + setAttribute+classList.add per card 5.95 (attr/class is NOT the cause)
injection, scanCard and scanNode both no-op (observer, flushDirty, rest still run) 6.6 (= control + attr: observer callback and the rest cost ~0)
injection, scanCard no-op (scanNode still runs querySelectorAll over every container selector per added node) 22.6
injection, scanNode no-op (scanCard still runs via flushDirty closest/querySelector) 16.35
injection whole 31
control NO injection, only querySelectorAll(each container selector) on each new card + attr: 17.9; plus querySelector(title)+closest(containers): 23.85
=> the growth appears with plain DOM selector calls and no injection.js code; it is jsdom's selector engine retaining per-element state. Residual 31 vs 23.9 is the other selector calls (channel, link title, scanEmptied) not replayed in the control; not isolated further.
Conclusion: jsdom artifact on live cards; no leak in injection.js; recycle mode (what YouTube does) is flat. No fix. Not proven for Chrome (not measured).
