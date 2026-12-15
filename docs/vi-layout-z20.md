# VI/EN layout at 320 dp x font scale 2.0, after z20 (the premerge work)

Base: the premerge work.39-r12-premerge-z20 53e443c1. Everything here is a MODEL (Pillow with the app's Inter font, greedy wrap, heights from the Compose code read as text). Nothing was rendered, gradle is closed, LinesAtLargeFontTest and the new test are not compiled or run. A text at its cap can tip over by one line in Compose.

## README after z20
docs/GUIDE.md and docs/GUIDE.vi.md were compared line by line (kind, numbers, code spans) with docs/RELEASE_NOTES_1.0.md, RC_CHECKLIST and KNOWN_LIMITS: all match except KNOWN_LIMITS.vi.md, which lagged the EN edits made after the premerge work (DocParityTest was red there).
Fixed in KNOWN_LIMITS.vi.md: the new bullet "A fresh connection can die just as it is set up (very rare)" (15 s handshake deadline, Http1.kt:1018 and :1261), "feature branches" in the fixture-history line, and the hidePlaylist section (new heading, the EN line verbatim, the VI line from the EN file).
Crash restart back-off (code: RebuildGate.CrashRestart.delayMs, RESTART_MS = 3000, WatchdogBackoff 1, 2, 4, 8, 10 min, 60 s under lockdown; docs/RISKS.md line 55): the README said "a few seconds when the service ends itself" with no limit. Now, in step 4 EN and VI: a few seconds only the first time; while restarts keep failing or the service keeps ending itself, the gaps grow up to 10 minutes (60 s with "Block connections without VPN"). Pinned in DocParityTest.crashRestartIsTheFirstTimeOnly.
Numbers in README line 32 are unchanged (5 min RUNNING_MS, 1 min, 10 min MAX_MS, 20 s BOOT_RESTART_MS, 3 s RESTART_MS is not written as a number there).

## Strings over 3 lines (policy cap) at 2.0, real geometry (tools/vi-largefont-measure.py, 360 and 320 dp)
Unchanged from docs/largefont-real.md, 10 rows, all in LinesAtLargeFontTest.knownOver, none cut (every Label is lines = Int.MAX_VALUE):
| text | lang | lines on 320 dp |
|---|---|---|
| setup_b4 | EN | 4 (cap 3) |
| home_canary | EN, VI | 6 (cap 5) |
| home_no_pages_warn | EN (6), VI (7) | cap 5 |
| home_private_dns_strict | EN, VI | 6 (cap 5) |
attn_data_saver (EN "Data Saver may block YTFocus.", VI "Trình tiết kiệm dữ liệu có thể chặn YTFocus." 37 characters in the Attention note column 226 dp): inside its cap of 4 lines at 2.0. The Entry values stay at 2 of 2 lines in 140 dp (VI "Chỉ hiện: 99 ›", "Đang bật ›", "Đang tắt ›", "thêm N ›", "Tiếng Việt ›"); a longer value would be cut.

## Does a main button leave the first screen? (tools/vi-layout-model.py)
Assumed viewport: 568 dp tall, minus 24 dp status bar and 48 dp navigation bar = 496 dp usable. Pages scroll, so the button is always reachable; the question is only whether it is in view without scrolling.
Font scale 2.0, bottom edge of the main button, in dp (EN / VI):
| screen | EN | VI |
|---|---|---|
| Setup 1 allow | 294 | 294 |
| Setup 2 open settings | 294 | 294 |
| Setup 3 turn on | 294 | 280 |
| Setup 4 battery (body 4 lines EN, 3 VI) | 416 | 334 |
| Setup 5 finish | 240 | 280 |
| Home start / stop (status 1 line) | 182 | 182 |
| Home "needs certificate" / "on, idle" (status 2 lines) | 220 | 220 |
At 1.0 and 1.3 every button is inside too. Worst case: EN Setup 4 at 416 dp, 80 dp under the limit. It would leave the first screen on a viewport shorter than about 420 dp (a phone in landscape, split screen), which is not modelled. The skip button under it (48 dp) is below the fold on EN Setup 4 only if the viewport is under 464 dp.
Not covered: the Home notes and Attention card under the main button (below it by construction), the Settings, Topics, Keywords and Status pages, the system dialogs, the keyboard.

## Changes made because of a measure
Only the README and KNOWN_LIMITS text above (a source or parity gap, not a layout one). No string and no layout was changed for size: nothing in the model needs it.
