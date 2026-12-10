# Home and Status: effects, keys, cadence, stop conditions

Read from `HomeScreen.kt` (and `MainActivity.kt` for the navigation). Nothing was compiled or run and nothing was measured on a device: this is a model from the code. Two holes found in this model are fixed and pinned in `HomeEffectsLifecycleTest` (NOT COMPILED, NOT RUN: the pins and the fix are checked as source text only).

## How the screens live

`MainActivity` draws one screen at a time with `when (screen)`. Opening a page removes Home from the composition and coming back builds it again from nothing: every `remember` starts over, every effect restarts. The composition itself lives as long as the activity, also while the app is in the background (stopped). A Compose effect is tied to the composition, not to the lifecycle, so nothing stops an effect when the app goes to the background unless the code says so.

## Effects

| Effect | Where | Key | Period | Stops when |
| --- | --- | --- | --- | --- |
| Focus the row that opened the page | Home | `Unit` | once | done |
| `isRunning`, `lastError` collected | Home, Status | none (a `StateFlow`) | on every change | Home or Status leaves the composition |
| `configFlow`, `rawKeywordsFlow`, `topicsFlow` collected | Home | `remember(ctx)` on the flow, so one collection | on every DataStore write | leaves the composition |
| Resume read (system state, certificate scan) | Home, Status | `DisposableEffect(lifecycleOwner)`, ON_RESUME | once per resume, a generation number drops a slow older answer | observer removed on dispose |
| Evidence, pause state, proxy and ECH counts | Home | `isRunning` | 5 s | `isRunning` turns false, or Home leaves the composition. Paused while the app is stopped (`repeatOnLifecycle(STARTED)`); on return it reads once at once, then waits 5 s |
| Same, plus filter-list state | Status | `running` | 5 s | same, with the same lifecycle gate |
| "N minutes ago" clock | Home note (while pages are filtered) | `ev.lastPageAt` | 30 s | the note leaves the composition, or a new page restarts it. Same lifecycle gate: it reads the clock first when the app returns |
| Start request from a notification tap | Home | `NotifTargets.startRequested.value` | on a change | done |
| First filter-list read | Status | `Unit` | once, on IO | done |
| Speak "filters updated" | Status | `filtersBad` | on a change | done |
| Re-check the filter list after "Try again" | Status | `filtersBad` | 2 s, at most 15 tries (30 s) | a good list, 15 tries, or leaves the composition |
| Save keywords after typing | Keywords page | `kwCommitted` | one 300 ms debounce | done. The page also saves on ON_STOP |

## Questions

- Is a coroutine recreated on every recomposition? No. Every key is a stable value (`isRunning`, `running`, `Unit`, `filtersBad`, `ev.lastPageAt`, `startRequested.value`), and the Settings flows are remembered, so a recomposition does not restart anything.
- Does Home recompose every 5 s? Not by the tick. The tick writes new state only when a value differs (the evidence `Snapshot` is a data class, an equal one does not invalidate). It recomposes when a count changes, for example a page was filtered or a YouTube connection was made.
- Is preference or file IO done on the main thread? No blocking read was found. The system reads, the certificate scan and the filter-list check run on `Dispatchers.IO` or `Default`. The first frame starts from `HomeReads.last`. One thing does run on Main: the Settings flows have no `flowOn`, so the parsing (`toConfig`, keyword lines up to 256 KiB, topic JSON up to 100 topics) runs in the collector, which is the main thread, on every DataStore emission. Small, not measured.
- Does anything leak in the background? The 5 s loops, the 30 s clock and the 2 s retry keep running while the app is stopped (ON_STOP), as long as the activity is alive. That is the normal state of this app: the filter runs for hours with the screen off or another app in front. That was about 17,000 wake-ups a day for nothing. Fixed: the three loops run inside `repeatOnLifecycle(STARTED)`. The 2 s filter-list retry is bounded (15 tries) and is not gated.

## Flicker model (first frame of a new composition)

Each return to Home builds a new composition. These start from a default and are corrected by an effect:

1. `isRunning` and `lastError` start from `false` and `null` although the real value is known at once (`StateFlow.value`). With the filter on, the first frame could show the "start" button and the off status line before it flipped. Fixed: both screens use `collectAsState()` with no initial value, which reads `.value`.
2. `config`, `rawKw`, `topics` start from `Config()`, an empty list and an empty list until the first DataStore emission: the Blocks, Keywords and Topics values can show the defaults (21, 0, 0) first. No cache like `HomeReads.last` exists for them. Not pinned: it needs a design choice (a last-known cache).
3. `certInstalled` starts from `null`, so the status line shows "Checking" and the certificate row "…" until the scan answers, although `CertScanState.known` already holds the last answer. Not pinned: seeding it risks showing "installed" for a certificate that was just removed, for the length of one scan. A design choice.
4. `evidence`, `pausedNow`, `proxyHits`, `echHits` and the system state start from live values or `HomeReads.last`: no flicker.

How long each lasts is not measured (a Compose frame or more).

## Open decisions (not changed)

- Seed `certInstalled` from `CertScanState.known`, and a last-known cache for the three Settings flows (items 2 and 3 above). Risk: one scan of a wrong "installed".
- `flowOn(Dispatchers.Default)` for the three UI flows only (the service uses its own flows).
