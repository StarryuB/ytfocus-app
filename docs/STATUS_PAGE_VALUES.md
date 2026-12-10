# Status page values

Where each Status page value comes from, when it refreshes while the page sits open, and
what a rotation or process death does to it.

| row | source | while the page sits open | rotation | process death |
|---|---|---|---|---|
| start-error line | service StateFlows (isRunning, lastError) | instant, collectAsState | kept (same process) | cleared, re-derived from service state |
| pages filtered / skipped / DoH blocked / ECH / proxy | InjectEvidence.tracker snapshot | re-snapshotted at open, on resume and every 5 s while the filter runs | re-snapshotted on the recreated page | counters are per-process "since start": zero and hidden until the filter runs |
| "N min ago" | produceState clock on lastPageAt | ticks every 30 s | re-created from lastPageAt | lastPageAt dies with the process, row hidden while off |
| Always-on/lockdown, armed state, down count, notifications | HomeReads.light | re-read every 5 s, plus every resume | resume re-read | cache defaults, then the resume read |
| certificate state and days | isCaInstalledOrNull/caDaysLeft on resume | on resume (a system-settings trip ends in one) | rememberSaveable, re-scanned | null until the scan answers; the row says "checking" |
| filter-list state | HomeReads.filtersNow on IO | awaited at open; after "Try again" re-checked every 2 s until it lands | re-read on resume | cache first, then the awaited read; "nothing to report" waits for it |
| Private DNS, battery, background limits | HomeReads full read | on resume (changing them backgrounds the app) | resume re-read | cache first, then resume |

Stale-wrong protections pinned by the check:

- No evidence line shows while the filter is off (notes() returns nothing), so a frozen
  snapshot from the last run is never visible.
- Resume reads are generation-guarded: a slower older read is dropped and cannot flip a
  row back to an older value.
- The first frame initializes from the HomeReads cache, so nothing reads on the main
  thread and nothing flickers; the awaited first read gates "nothing to report".

Check rows (tools/status-page-values.js):

- GREEN V1: the start-error line comes from the service StateFlows (isRunning, lastError) via collectAsState, so it updates the moment the service reports, while the page sits open
- GREEN V2: the counts are re-snapshotted at page open, on every ON_RESUME, and every 5 s while the filter runs: a sitting page sees the pages-filtered count move
- GREEN V3: "N min ago" is a produceState clock ticking every 30 s (keyed on lastPageAt), so the minute count advances on a sitting page and never freezes mid-compose
- GREEN V4: Always-on/lockdown, the armed state, the down count and the notification switch are re-read every 5 s while the page is open, plus on every resume
- GREEN V5: the certificate row re-scans on every resume (installing in system settings backgrounds the app, so returning catches it), the row is rememberSaveable across a rotation, and until the scan answers the row says "checking", never a guessed state
- GREEN V6: the filter-list state is re-read on IO at page open and "nothing to report" waits for that first read (filtersKnown); after "Try again" the row re-checks every 2 s until the refresh lands or gives up, so the row never shows a stale failure
- GREEN V7: when the filter stops, the evidence lines hide (notes() returns nothing while off) instead of freezing on the last run's counts; the frozen snapshot behind them is never visible
- GREEN V8: resume reads are generation-guarded: a slower older read is dropped, so a row cannot flip back to an older value
- GREEN V9: Private DNS, battery and background state initialize from the HomeReads cache (no main-thread read, no flicker) and refresh on ON_RESUME; changing them needs system settings, which backgrounds the app, so the resume read always catches them
- GREEN V10: the counters are in-memory per process ("since start" semantics) with an explicit reset; after a process death they start at zero and stay hidden until the filter runs again, so no resurrected stale count can appear
