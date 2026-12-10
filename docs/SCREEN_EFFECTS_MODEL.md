# Setup, Certificate, Keywords, Topics, Settings: effects, keys, cadence, stop conditions

Read from the code. Nothing was compiled or run, and nothing was checked on a device. The same model for Home and Status is in docs/HOME_EFFECTS_MODEL.md. Three holes found here are pinned in `ScreenEffectsTest` (NOT COMPILED, NOT RUN).

## How the screens live

`MainActivity` draws one screen with `when (screen)`: leaving a screen removes it from the composition, which cancels its effects and forgets its `remember` state. `rememberSaveable` state survives a rotation. A system Back goes through the `BackHandler` in `PageScaffold` first, so the page's own `leave` (save, then go back) runs. A Compose effect lives as long as the composition, which lives while the app is stopped, so an effect keeps running in the background unless it is gated by the lifecycle.

## Effects

| Screen | Effect | Key | Period | Stops when |
| --- | --- | --- | --- | --- |
| Setup | `isRunning`, `lastError` collected | none (`StateFlow`) | on every change | leaves the composition |
| Setup | ON_RESUME observer raises `tick` | `owner` | once per resume | observer removed on dispose |
| Setup | read notifications, certificate, battery on IO | `tick` | once per tick (a result of the notification, certificate or VPN dialog also raises `tick`, so a return can read twice) | done; a newer tick cancels the older read |
| Setup | create or load the CA to name the file | `Unit` (produceState) | once, on IO | done |
| Setup | focus the primary button after key use | `step` | once per step | done |
| Setup | countdown, poll | none exist | | |
| Certificate | certificate installed and days left | `tick` (produceState) | once per tick: on open, on every resume, when the installer returns | done; the old value stays until the new one arrives |
| Certificate | ON_RESUME observer raises `tick` | `owner` | once per resume | observer removed on dispose |
| Certificate | CA file name | `Unit` (produceState) | once, on IO | done |
| Keywords | debounced save | `kwCommitted` | one 300 ms delay | done. Cancelled when the page leaves, which is why `leave` saves first |
| Keywords | save on ON_STOP | `stopOwner` | on stop | observer removed on dispose |
| Topics | undo row countdown | `undo` | one delay of 5 s minus the time passed | done, or the page leaves (the undo entry then lapses by its own clock) |
| Topics | four focus effects | `undo != null`, `refocus`, `expired` | once per change | done |
| Topic editor | debounced text save | `pendingText` | one 300 ms delay | done. The page flushes on leave and on ON_STOP |
| Settings | Reset undo window | `undoOpen` (saved) | one delay of 5 s, then drop the copy | done. Cancelled when the page leaves |
| Settings | focus effects | `undoOpen`, `toReset`, `Unit` | once per change | done |

No screen here has an infinite poll. The only loops are on Home and Status. The only effects that wait are the 300 ms debounces and the two 5 s undo windows.

## Questions

- Which effect keeps running while the activity is stopped? None of these polls. The undo delays (5 s) and debounces (300 ms) run out in the background, which is harmless.
- Which effect does not stop when the screen is left? None: all are cancelled by the navigation. The opposite case matters: the Settings undo window is cancelled with the page, so `dropUndoCopy` does not run and the copy of the filter cache stays in `cacheDir/filters-undo` until the next reset or an Android cache cleanup. It is a disk leftover in the cache directory, not a behavior bug. A fix needs a choice (a timer that lives outside the page, or a drop on leave that must not fire on a rotation, which also leaves the page). Not changed.
- The Topics undo and the Settings undo use the wall clock: a clock set back stretches the window. Same limit as the other clock readings, documented only.

## Holes found (all three are fixed in the source; pinned by `ScreenEffectsTest`)

1. Certificate page never re-reads. The installed state and the days left are read once when the page opens. The installer result callback is empty and there is no ON_RESUME read. After the user installs the certificate (the system dialog, or the Security settings on Android 11 and later) and comes back, the page still says "missing" with the "Install" button until the page is closed and opened again. Home and Setup re-read on resume. Wanted: read again on resume and when the installer returns.
2. Topics page starts from an empty list. The first frame shows no topics, and every preset with "+" even when it is already added, then flips. The Keywords page and the topic editor already hold the frame until the first read (initial value null). Wanted: same on the Topics page.
3. Setup starts `running` from `false` and `serviceError` from `null`, although the real value is known at once. When the filter is already running, for example after a rotation, the step computed from `running` can show the VPN step first and then flip. Wanted: `collectAsState()` with no initial value, as on Home.

## Flicker model for the rest

- The Certificate page starts `installed` and `daysLeft` from null: the button reads "Install certificate" (then "Install again") and the expiry line appears late. Seeding from the last scan has the risk described for Home (one scan of a wrong "installed"). A decision, not changed.
- Keywords and the topic editor hold the frame, no flicker. Settings has no async read for its first frame.
- The Certificate page reads `CaTrustState.paused` (a clock read) in composition and has no tick: the paused line changes only when something else recomposes the page. The resume read added for hole 1 refreshes it on return. A ticker is not added.

## Decisions for the owner of the design

- Undo copy cleanup when the Settings page is left inside the window.
- Seed the Certificate page from `CertScanState.known`.
