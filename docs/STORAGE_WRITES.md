# Every file the app writes: how, atomic or not, and what a failure does

Read from the code, not run, not compiled. A full disk, a read-only disk and a missing directory all show up as an `IOException` (or a `false` from `commit()` and `renameTo`). Confidence: high on the reads, medium on the effect of each failure.

| File or store | Written by | How | Atomic? | When the write fails |
|---|---|---|---|---|
| `filesDir/ca/key.der`, `cert.der` | `generateCa` (`Certs.kt`) | write `key.tmp` and `cert.tmp`, then `renameTo` the key, then the cert | Each rename is atomic. The pair is not: a crash between the two renames leaves a new key with the old cert | A failed write deletes both tmp files and throws. A failed key rename throws and leaves the old files. A failed cert rename deletes the new key. The next start sees a missing or mismatched pair and makes a new CA again |
| A damaged CA pair (0 byte key, cut cert, one file missing) | `loadOrGenerateCaReport` | the pair does not parse or does not match: a new CA is made | n/a | `replacedExisting` is true whenever either file existed: `reopenSetup` reopens the wizard and notice id 8 ("CA replaced") is posted. Nothing on disk at all (first run, or the whole `ca` directory gone while the settings stayed) is a first run and posts no id 8; Home still shows the certificate note while the filter runs |
| `filesDir/selector-health/<group>-<hash>.html` | `SelectorHealth.record` (`SelectorHealth.kt`) | one file per page the page script reported, written once, with the evidence line as an HTML comment on its first line; the newest 8 are kept, the oldest deleted | Not atomic: a torn sample is a diagnosis aid, nothing reads it back | The write is dropped and the report still reaches the Home line. Nothing else is written: no log, no history, no keyword text |
| `filesDir/filters/filters.json`, `filters.sig` | `FilterStore.save` | write `filters.json.tmp` and `filters.sig.tmp`, copy the current pair to `.prev`, then `renameTo` json, then sig | Renames are atomic. A crash between the two leaves a pair that does not verify, and `loadList` uses `.prev` | `save` catches `IOException` and `SecurityException`, deletes the tmp files and keeps the cache as it was. A torn `.prev` fails its own check and is ignored |
| `filters.json` content accepted | `FilterUpdater` | signature check (`accepts`), then `parse`, then a version above the highest ever accepted, then `save` | n/a | A cut body fails the signature. A signed body with a blank `css` or an empty required selector array fails `parse`. A higher version with no rules is therefore never saved over a good list. A signed `disabled` list is the maintainer's switch and is accepted on purpose |
| `filters/etag` | `FilterStore.save` | `atomicWrite` (tmp in the same folder, then `renameTo`) | Yes | A failure is logged by `save`, the temp is deleted and the old value stays. The value is only used as a conditional-GET header after `validEtag` (printable ASCII) |
| `filters/checked`, `filters/success` | `markChecked`, `markSuccess` | `atomicWrite` (tmp in the same folder, then `renameTo`) | Yes | A failure is logged and ignored, the temp is deleted and the old value stays, so the next page load checks again at worst |
| `cacheDir/filters-undo/` (the whole filter cache copied) | `FilterStore.copyTo`, `restoreFrom` | `deleteRecursively` then `copyRecursively` | No | Returns false. A half-restored cache holds files that fail their signature check, so the bundled list applies. The system may empty the cache directory at any time: the Undo row then finds no copy |
| `datastore/ytfocus_prefs.preferences_pb` (settings, keywords, topics) | `SettingsStore` (11 `ds.edit` calls, all inside `guarded`) | DataStore: temp file then rename | Yes (library) | `guarded` swallows and logs the failure; the old value stays. A file that cannot be parsed is replaced by the good copy `ytfocus_prefs.bak` (the last file that read and was not empty, copied at open: temp file then rename; edits since the last start are not in it) or, when there is none, by defaults; the old bytes are kept as `ytfocus_prefs.corrupt-<ms>` (newest 3) |
| SharedPreferences `ytf_watchdog`, `ytf_setup`, `always_on`, `ytfocus_lang` | `Watchdog`, `SetupFlow`, `SetupScreen`, `AlwaysOn`, `L10n`, `reopenSetup` | `commit()` (Watchdog, `markVpnRan`, `AlwaysOn`, `L10n`, `reopenSetup`) or `apply()` (`SetupScreen`, `SetupFlow`: the consent and the notification-asked flags) | Yes (library) | The return value of `commit()` is not read anywhere. The process keeps the new value in memory, so only a restart after the failed write loses it: for example an armed watchdog flag would read as not armed after a reboot. A disk that full is a limit the app cannot fix; no alert exists for it (a new string would be needed) |
| `Downloads/YTFocus-CA-<hash>.pem` | `writeExport` (MediaStore) | insert an entry, write the bytes | No | A failed or empty write deletes the half-made entry and returns false |
| `Downloads/YTFocus-settings-<stamp>.json`, `Downloads/YTFocus-settings-before-import-<stamp>.json` (these hold every keyword and topic, in plain text) | `SettingsBackupIo.writeToDownloads` (MediaStore, through `writeExport`) | insert an entry, write the bytes, then drop all but the newest 6 of the app's own files | No | A failed or empty write deletes the half-made entry and the export reports that it could not save the file. The before-import copy is best effort: it never stops a restore |
| The tun | `FileOutputStream` on the VPN descriptor in `YtVpnService` | packets, not a file | n/a | Not storage |

Not written anywhere: logs go to logcat only, no database, and no external storage except the CA export and the two settings backup files above. The only cache directory use is `cacheDir/filters-undo` (the Reset-then-Undo copy of the filter cache); nothing else is written under `cacheDir`.

## Who calls the filter cache, and on which thread

| Call | Caller | Thread |
|---|---|---|
| `save`, `markChecked` | `FilterUpdater.update` | Updater thread (`Filters.refresh`, one at a time: an in-flight flag) |
| `markSuccess`, `clear` after a Reset | `Filters.refresh` | Updater thread |
| `clear` | `Filters.reset` | Caller of Reset (UI) |
| `copyTo` | `Filters.resetKeepingCopy` | Caller of Reset (UI) |
| `restoreFrom` | `Filters.undoReset` | Caller of Undo (UI) |

Two updater runs never overlap, but the UI calls can run in the middle of an updater write. Every writer in `FilterStore` (`save`, `markChecked`, `markSuccess`, `copyTo`, `restoreFrom`, `clear`) therefore runs under one private lock, taken only inside the store and never around a download.

Reset, then a download already in flight, then Undo: when that download ends it sees that a Reset ran and would clear the cache again. `ResetGuard` records the restore (`restored()` after `restoreFrom` succeeded), and the late clear only runs when a Reset after the job started was not undone (`clearsStale`). A second Reset after the Undo clears again.

## What a lost preference write costs

The write is lost when `commit()` returns false (disk full, folder gone) or `apply()` fails in the background. In both cases the process keeps the value in memory for the rest of its life, so the loss shows only after the process dies or the phone restarts. This is how the platform preferences class behaves (not read from this repo): medium confidence. Nothing in the app reads the `commit()` result and no alert exists for it.

| File and key | Written by | What an old value does after a restart |
|---|---|---|
| `ytf_watchdog` `armed` | `Watchdog.arm`, `Watchdog.disarm` | A lost arm: the filter was left on but reads as not armed, so a reboot or a kill is not followed by a restart and every restart gate (`isArmed`) says no. A lost disarm: the filter comes back after the user pressed Stop, until the next Stop. This is the costly key |
| `ytf_watchdog` `user_on` | `Watchdog.setUserOn`, called only where the user makes the choice: the Stop branch of `onStartCommand` and the arm site when `ArmPolicy.userStart` is true | A lost `true`: the user left the filter on, a reboot or an update reads it as off; the `armed` flag still starts it unless a disarm that was not the user's cleared it. A lost `false`: a reboot brings the filter back after the user pressed Stop, until the next Stop |
| `ytf_watchdog` `down` | `bumpDown`, `resetDown`, `arm` | A lost increase restarts the back-off at 1 minute again; a lost reset keeps a longer delay and may show the "stuck" notice early. Self-heals on the next tick |
| `ytf_watchdog` `nobrowser`, `nobrowser_at` | `bumpNoBrowser`, `arm` | The count of starts without a browser stays low or high; the give-up point moves by a few tries |
| `ytf_watchdog` `cafail` | `bumpCaFail`, `arm` | Same: the number of CA failures in a row is off by the lost writes |
| `ytf_watchdog` `alerted`, `cafailed_alerted`, `lockdown_alerted`, `ipv6_alerted`, `noalarm_alerted` | the episode flags (all five set through `flagWrite`, which commits only when the value changes: a healthy 5 min tick writes nothing), `arm`, `disarm` | A lost "shown" write posts the same notice again in the next episode check; a lost "cleared" write hides the next notice of that kind |
| `ytf_watchdog` `noalarm` | `schedule` | A diagnostic count only |
| `ytf_setup` `done` | `markSetupDone`, `isSetupDone`, `reopenSetup` | A lost done: the wizard opens again after a restart (the CA scan may mark it done again). A lost reopen after a replaced CA: Home shows the CA note but the wizard does not reopen; notice id 8 was already posted |
| `ytf_setup` `ran` | `SetupFlow.markVpnRan` | The upgrade check `hasRun` reads false, so the migration of an old install to done is skipped until the watchdog is armed |
| `always_on` `enabled`, `lockdown`, `at` | `AlwaysOn.record` | Written at each service start. A stale or missing record makes the always-on line read as unknown until the next start |
| `ytfocus_lang` `lang` | `L10n.set` | The language falls back to the device language after a restart |

`armed` is written with `commit()` in both `Watchdog.arm` and `Watchdog.disarm` (never `apply()`), so a kill right after the call cannot lose it unless the disk itself refused the write. The callers are the service callbacks `onStartCommand`, `failStart` and `onRevoke`, which run on the main thread: one small synchronous write of a few keys, in the same order of cost as the other `commit()` calls there.

Reboot with a full disk: the system restarts the app with the values that reached the disk. Only `armed` and `user_on` change what the app does without the user (a reboot or an update starts the filter on either); every other row is a count, a notice or a setting the user can set again.
