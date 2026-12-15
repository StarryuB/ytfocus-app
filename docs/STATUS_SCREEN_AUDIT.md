# Status screen: where every row comes from

Read from the code. Nothing was compiled or run, and nothing was checked on a device. The facts below are pinned by `tools/status-audit-test.js` (source-text checks). Two holes found in the audit are fixed and pinned by `tools/status-stale-when-stopped-test.js` and the Kotlin source pin `StatusStaleRowsTest` (not compiled, not run).

## Rows, in the order the page draws them

The page lists every active item: tier 1, then tier 2, then tier 3, and inside a tier the order of `enum Attn`. An expired certificate moves up to tier 1. Home shows at most 2 rows of tier 1 and 2 and a "Status, N more" entry; tier 3 never shows on Home and never counts toward "N more".

| # | Row (EN) | Tier | Source | Counts | Read |
| --- | --- | --- | --- | --- | --- |
| 1 | Certificate missing / not trusted | 1 | certificate store scan, pause state | state, no number | on resume, pause state every 5 s |
| 2 | Network blocked while the filter is off | 1 | Always-on and lockdown read | state | on resume |
| 3 | No page filtered yet | 2 | tracker: no page and no filtered JSON, and either 3 YouTube connections over 5 min or 3 blind fallbacks | state | every 5 s while running |
| 4 | Layout may have changed | 2 | page script beacon, forgotten after 10 min | state | every 5 s |
| 5 | Certificate expires in N days | 2 | certificate end date | days, floored at 0 | on resume |
| 6 | Battery limit, Data Saver | 2 | system state | state | on resume |
| 7 | Private DNS hostname | 2 | system state | state | on resume |
| 8 | Notifications off | 2 | notification state | state | on resume |
| 9 | Wi-Fi proxy detected | 2 | `ProxyWatch.count` (a CONNECT to a YouTube name seen by the bridge) | shown when above 0, no number | every 5 s |
| 10 | N connections used ECH | 3 | `EchWatch.count` (ECH hello, non-YouTube outer name, known YouTube address) | connections | every 5 s |
| 11 | Filter list not updated | 3 | last download rejected, empty list, or no good refresh for 14 days | state | on resume, then every 2 s up to 30 s after "Try again" |
| 12 | Filtered N pages since start, last one M minutes ago | 3 | tracker `pages` and `lastPageAt` (shown only while row 3 is not) | pages | every 5 s, the clock part every 30 s |
| 13 | Pages shown without filtering: N | 3 | tracker `pageSkips` | pages | every 5 s |
| 14 | Secure DNS blocked: N | 3 | `DohBlock.refusedCount` | refused connection attempts | every 5 s |
| 15 | Filtering skipped: N responses | 3 | tracker `skips` | JSON answers and embedded page data | every 5 s |

While the filter is off, the evidence rows (3, 4, 12 to 15) are empty by rule (`InjectEvidence.notes`). The tracker, the ECH count, the proxy count and the Secure DNS count are zeroed when the service starts, not when it stops.

## Does the label say what the count counts

- Pages skipped. Counted for a top-level HTML page that went through unchanged: unsupported encoding, a damaged body, over 6 MiB (the HTML limit), tail over its cap, memory budget used up, rewrite gate full, or the page processor left it as it was. Yes, a page over 6 MiB raises it. Only when the browser sent `Sec-Fetch-Dest: document`: a browser that sends no header never raises it (it does count toward "Filtered pages"). This asymmetry is on purpose in the code and is the reason the count can be 0 on an old browser while pages are in fact unfiltered.
- Responses skipped. Counts a JSON answer over 4 MiB, over budget, not parsed, too deep, or with an unsupported encoding, and also an embedded page JSON that could not be filtered. The last one belongs to a page that may still count as filtered, so one page can add to "Filtered pages" and to "responses skipped". The word "responses" is a little loose for that case. A JSON answer without "Renderer" in it, and a search-suggest answer, are counted in neither row.
- Secure DNS blocked. Counts refused TCP 443 connection attempts to the listed DoH addresses. A DoH host name that gets the NXDOMAIN answer from the DNS relay is not counted, so a browser that finds the provider by name adds 0 here even though it was blocked. The number is "attempts", not "blocked requests".
- ECH. The label says the connections were "not filtered". The code only knows that an ECH hello went to an address the YouTube set contains with a non-YouTube outer name (a suspected hidden flow). Hellos to unknown addresses are counted in `unknownCount` and have no row.
- Filtered pages. Counts a top-level document that received the payload, also when the browser sent no header.

## Numbers that never show, never change or can overflow

- The QUIC count (`quicDropped`) is in the Snapshot and in `InjectEvidence.notes` (a `QUIC` note) but `HomeNotice` and `Attn` have no item for it: it never shows. A row needs a new string (a decision for the owner, not added here).
- `jsons` (filtered JSON answers) never shows. It only switches the no-pages warning off.
- The tracker counters saturate at `Int.MAX_VALUE` (`inc`). The blind-fallback count and the three `AtomicInteger` counters (Secure DNS, ECH, proxy) wrap after 2^31 events, and a negative count would hide its row. That is not reachable in practice (billions of events in one run), so nothing is changed.
- `pages` and the skip counters are per run (zeroed at start). Nothing persists across runs.

## Holes found, now fixed

1. The ECH and Wi-Fi proxy rows outlive the run. Their counts are read from `EchWatch` and `ProxyWatch` even when the filter is off and are zeroed only at the next start, while `InjectEvidence.notes` says "nothing at all while the filter is off". After Stop the proxy row stays on the Home Attention card (tier 2, so it counts toward the "Status, N more" entry too) and the ECH row stays on the Status page. Fix: both attentionSet calls now get the proxy and ECH flags only while running, as the evidence rows are.
2. "Last one N minutes ago" uses the wall clock with no floor. If the clock moves back while the filter runs, the line reads a negative number of minutes. Fix: both places that compute it are floored at 0. This is separate from the backwards-clock limit for signed rules.

The red test failed on the old source on 5 checks and passes on the fixed source.

## Open decisions for the owner (no string added, also listed in docs/vi-proposals.md section P)

- Show the QUIC count as a row, or leave it internal.
- Say "attempts" in the Secure DNS row, or count the refused DoH names too.
- Soften the ECH row to "may not be filtered".
