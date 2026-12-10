# Rotation, process death and language change: what state survives

The manifest has no android:configChanges, so rotating the phone, changing the
language in the app (it ends in recreate()) and changing the system font or
display size all destroy and recreate the activity. Two mechanisms carry state
across: rememberSaveable (the saved-instance Bundle) and writes to the DataStore
(typed text is flushed when the app stops, and on every committed keystroke
after a short debounce). A source check guards both.

## Per screen

| Screen | User-typed or chosen state | Survives? | How |
| --- | --- | --- | --- |
| Setup | current step | yes | derived from device state (notifications, certificate, VPN, battery) plus saveable skip flags (skippedNotif, skippedCert, skippedBattery, certFallback, certFailed, exportFailed, vpnDenied, vpnDeniedCount, vpnFailed) |
| Certificate | install failure flags | yes | rememberSaveable (failed, exportFailed) |
| Topics editor | name, keywords, channels being typed | yes | rememberSaveable with bounded savers, plus an ON_STOP flush writes the latest text to the store; the debounce's pending write is re-derived after recreation |
| Topics editor | delete + Undo offer | yes for rotation | the delete runs in NonCancellable; the Undo offer lives in an in-memory singleton (documented: process death ends the Undo offer) |
| Keywords | the keyword text being typed | yes | rememberSaveable field value and text vars, plus an ON_STOP flush writes the latest text to the store |
| Status, Home | live readings (running state, counts, DNS, battery) | yes | re-read on resume; nothing to save |
| Language/reset | Undo window after a filter reset | yes | the window is an absolute deadline in rememberSaveable state; after recreation the timer resumes with the remaining time |
| Navigation | which page is open, which topic is edited | yes | rememberSaveable (screen, editing, certFrom) |

Ephemeral state that is intentionally not saved (a plain remember): poll ticks,
focus and hold flags, one-tap-ago UI flags, and the live readings above. None of
it is user-typed data.

## Bounds

Text over 50,000 characters is not put in the Bundle (a binder transaction is
about 1 MB); those pages reload from the store, which the ON_STOP flush keeps
current. The undo offer for a deleted topic is in memory only, by design.

## Lost on recreate

No user-typed data is lost. The audit found no screen where typed text or a
made choice disappears on rotation, process death or a language change, so
there was nothing to fix; the source check keeps it that way.
