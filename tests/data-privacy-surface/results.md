# data-and-privacy-surface-audit

Base: z20 (53e443c1eff268281dde1a11434ef99a5c7f0ab8). Pin: `tools/data-privacy-surface-test.js` (40 PASS, 7 mutation), on top of privacy-sweep-test.js and gap-privacy-test.js (host, Dbg, export, analytics and backup are already covered there). No Kotlin changed: NOT COMPILED, NOT RUN.
Result: no definite code defect (no URL or keyword in a log, no extra permission). One gap in the README was filled: see "Decisions applied".

## Where the app goes on the network (outside the forwarding proxy)

| Path | Server | What it sends | Source |
|---|---|---|---|
| Filter list and signature download | raw.githubusercontent.com, cdn.jsdelivr.net | GET, no query string; the only header the app sets is If-None-Match (an ETag the server itself issued) | FilterList.kt |
| Fallback | api.github.com (latest commit), then jsdelivr by SHA | GET, no query, no token | FilterSources.kt |
| DNS | 8.8.8.8, 1.1.1.1, then the network's own DNS | host names, unencrypted (the README says so) | YtVpnService.kt |
| Browser forwarding | whatever site the browser calls | browser content, not stored | proxy |
| DoH | no client; DohBlock only blocks | | DohBlock.kt |
| Opening a browser or Play | play.google.com only through an ACTION_VIEW intent | no socket of the app's own | HomeScreen/SetupScreen |

No analytics, no crash report, no Authorization, Cookie or hand-set User-Agent (pinned).

## Logs and notifications

| Item | Result |
|---|---|
| Log lines naming a host/SNI/IP:port/browser package | through Dbg only (debug builds only), pinned in gap-privacy-test.js |
| Raw log (Log.x) with a Throwable | only in YtVpnService.kt (service lifecycle, notifications, alarms), none in proxy/ and inject/ (where an exception can hold a host) |
| Raw log in proxy/ and inject/ | only 2 lines in Certs.kt: counts and class names |
| Keywords, topics, channels in a log | none (pinned in gap-privacy-test.js) |
| Notifications (title/text/bigText) | only from getString(a string resource); no SubText, Ticker or Toast |

## Files on the device

| Location | Content | Keywords or history? |
|---|---|---|
| filesDir/datastore/ytfocus_prefs.preferences_pb | settings, keywords, topics | YES (the right place, private, excluded from backup) |
| filesDir/datastore/ytfocus_prefs.corrupt-<ms> (at most 3) | copy of a damaged file | YES, if the damaged file held keywords (see below) |
| filesDir/ca (key.der, cert.der) | the device's own CA | no |
| filesDir/filters/* | the signed filter list, etag, timestamps | no |
| cacheDir/filters-undo | the previous filter list | no |
| SharedPreferences: watchdog, always-on, language, setup flags | flags, counts, language | no (pinned: those files never name a keyword, topic or channel) |
| Watch history, URLs, video titles | no file holds them | no |

Files are written only in FilterList.kt, Certs.kt and Settings.kt (pinned). Backup: allowBackup=false and data_extraction_rules exclude every domain from cloud backup and device transfer.

## Permissions declared and used (9, each with a place in the code that uses it)

INTERNET (FilterList, ServerSocket), ACCESS_NETWORK_STATE (ConnectivityManager), FOREGROUND_SERVICE + 2 types (systemExempted, specialUse), POST_NOTIFICATIONS (Notification.Builder), USE_EXACT_ALARM + SCHEDULE_EXACT_ALARM (maxSdk 32, canScheduleExactAlarms), RECEIVE_BOOT_COMPLETED. No extra permission.

## Against the README Privacy section

Matches: filter list, DNS, backup, logging, no crash report, permissions. Newly pinned: "the requests carry no keyword, setting or id" holds (only If-None-Match, a server-issued ETag, the same for every user on the same list version).

## Decisions applied

1. The corrupt copy: README Privacy says so: when the settings file is damaged, the app keeps up to 3 copies that can hold keywords. No code changed. A real RED-first: the README pin in tools/data-privacy-surface-test.js ran before the README change, FAIL 3 (2 README checks and the doc file), PASS 40 after. The README line count did not change (DocParityTest compares line by line; the Kotlin tests were not run, only the doc checks: gap-docs, gap-docs-final, gap-docs-final2, gap-privacy, doc_consistency, all green).
2. USE_EXACT_ALARM and Google Play: see docs/EXACT_ALARM_PLAY_POLICY.md (with source links). In short: Play grants this permission only to alarm clock, timer and calendar apps that post event notifications; a VPN watchdog is neither of those examples, so on Play it is a rejection risk (read from the policy text, not a Google decision). The current release is a directly signed APK (RELEASING.md has no Play upload step), so the Play policy does not apply and the permission is granted at install time on Android 13+. On Play: drop USE_EXACT_ALARM, keep SCHEDULE_EXACT_ALARM without the API 32 cap (the code already has canScheduleExactAlarms, listens for the permission change and falls back to an inexact alarm). That change is not made.

## Not checked

A real run; the logcat of a release build on a real phone; the headers Android adds by itself (a default User-Agent); whether any corrupt copy exists on a user's device.
