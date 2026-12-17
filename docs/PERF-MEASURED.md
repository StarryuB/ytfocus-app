# What the page script costs the user, and how to measure it

The budget gates count work: how many `querySelectorAll` calls a pass makes, how many nodes it walks. Those
numbers are deterministic and they keep a regression from landing silently, but they are not what a person
feels. This file records the measurement that answers the other question — how long the page script actually
takes on a real capture — and the harness that produces it (`docs/perf-harness/`).

Measured on 2026-12-17 while deciding whether PR #80 helped. Read the "how many reps" section before reusing
any number here.

## What is measured

1. **Time to the first card correctly hidden.** From navigation start to the moment the first element gains
   `ytf-keyword-hidden` whose text contains the configured keyword. The probe installs a MutationObserver in
   the head, before the injected payload, so the first hide is caught as it happens.
2. **The script's own first pass.** The gap between a `DOMContentLoaded` listener registered before the payload
   and one registered after it. This isolates the script from page parse, which dominates 1.
3. **Memory.** JS heap and DOM node count with the payload and without it, on a 500-card page, after a forced
   GC.
4. **The scroll path.** Cards appended in batches (as a scrolling feed does), `yt-page-data-updated` dispatched
   per batch, and the time the script spends per batch. `requestAnimationFrame` is wrapped before the payload
   runs so the filter's own flush is timed and frame waiting is not.

## How many reps

**25 reps per tree per page, and report the median with the full min-max range.** Eight to twelve is not
enough on a shared 1-vCPU box for differences of a few milliseconds, and this is not a theory: on 2026-12-17
the same harness gave two opposite answers about PR #80 at 8-12 reps and then dissolved both at 25 reps.

- At 8 reps the scroll path said #80 was 6% faster (132.5 ms -> 124.5 ms). At 25 reps it said 123.9 vs 124.2,
  no difference: the 8-rep result came from one slow run in the older tree's tail.
- At 12 reps the first pass on a 500-card page said #80 was 17% slower (12.3 ms -> 14.4 ms). At 25 reps it
  said 13.8 vs 14.1, +2%.

A single-machine, single-process measurement with overlapping ranges is a direction, not a result. Say which
one you have.

## Baseline, 25 reps, Chrome 159 headless, 1 vCPU

Time to the first keyword hide and the script's own first pass, on committed captures from
`tests/dom-regression/fixtures` (defaults from `FilterConfig.kt`, one keyword per page that matches a real card
in it):

| capture | first hide, median (min-max) ms | script's first pass, median (min-max) ms |
|---|---|---|
| home-desktop | 105.0 (97.2-293.7) | 7.6 (6.1-9.5) |
| search-ads-desktop | 147.7 (130.3-171.5) | 11.1 (9.5-12.8) |
| m-search | 231.2 (193.0-387.1) | 16.5 (12.2-21.1) |
| watch-mix-real-desktop | 110.6 (91.1-136.7) | 9.4 (5.4-16.3) |
| 500 synthetic cards | - | 14.1 (11.9-18.4) |

Memory on the 500-card page: JS heap 0.50 MB without the payload, 0.90 MB with it; DOM nodes 3007 -> 3008 (the
injected `<style>`; the injected `<script>` removes itself); 71 cards hidden by class, still in the DOM. The
script also holds one NodeList of every scanned container (`passCards`) until the next full scan.

Scroll path, 34 real cards cut from the home capture and replayed as 50 initial + 20 batches of 25 (550 cards):
124.2 ms total (120.3-189.6), median 6.1 ms per batch, growing from 1.5 ms at the first batch to 10.4 ms at
the last — each batch re-scans the whole document, which is the shape to watch.

## Limits of these numbers

- Headless Chrome on a 1-vCPU server, not a phone. There is no calibrated host-to-device factor for these
  primitives, so do not convert them into device milliseconds; report them as host numbers.
- The 500-card page is synthetic and cheap per card (about 400 bytes). Real cards are about 7 KB and cost an
  order of magnitude more per scan, which is why the scroll test uses real card markup.
- A capture is a static page: the script's first pass runs at `DOMContentLoaded`, the same point it runs for a
  fully buffered response. The streamed path is measured elsewhere.

## Running it

Both harnesses need a worktree per tree under `/tmp/<name>` (they read `app/src/main/assets/injection.js` and
`filters/filters.json` from it) and a local Chrome.

    node docs/perf-harness/run.mjs <tree> time 25          # four captures, first hide + first pass
    PAGES=home,search node docs/perf-harness/run.mjs <tree> time 25   # a subset, when a full run is too long
    node docs/perf-harness/run.mjs <tree> mem 25           # 500-card page, heap and nodes, with/without payload
    node docs/perf-harness/extract.mjs                     # cut real cards out of a capture into cards.json
    REAL=1 node docs/perf-harness/scroll.mjs <tree> 25 20 25          # scroll path, real cards

Each run prints one JSON line per page. Compare trees by running the same command with the other worktree; the
harnesses never touch the repo they measure.
