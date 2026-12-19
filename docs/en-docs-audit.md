# EN docs vs code (base z12 8247200b)

Read from the code and values/strings.xml, not run (no gradle). Quoted UI strings were extracted from docs/GUIDE.md, RELEASE_NOTES_1.0.md and docs/*.md and matched against values/strings.xml, then against the sources.

## Fixed (certain: wrong name, file name or behaviour)
- docs/GUIDE.md:15: "Hide \"More from YouTube\" on the desktop site" is not the label (t_hideMoreFromYouTube = "Hide More from YouTube"); "Hide channel and Subscribe button" is "Hide channel and Subscribe" (t_hideChannelBar). All 29 names now match.
- docs/GUIDE.md:24-26: the certificate file is YTFocus-CA-<hash>.pem (CaInstall.fileName), not YTFocus-CA.pem (that is only the fallback when the CA cannot be read).
- docs/RC_CHECKLIST.md:75: "Deleted: <name>" is "Deleted <name>" (topic_deleted = "Deleted %1$s").
- docs/device-checks.md: delete-topic lines (two) described a two-tap "Tap again to delete" and a 6 s timer; the code deletes at once and shows Undo for 5 s (TopicsUi.WINDOW_MS). The keywords line quoted "too many lines"; the note is kw_truncated.
- docs/HEX-DESIGN.md:45: "Open Subscriptions instead of Home" is "Open Subscriptions as Home" (t_redirectHomeToSubs).
- "Step N of 4" (RC_CHECKLIST.md:73, device-checks.md:273): nothing speaks it; same fix as the Vietnamese checklist sync (identical text, so the two merge). SetupScreen.kt:234 comment corrected.

## Checked and correct
30 toggles / 22 default-on / 5 section names; MAX_TUNNELS 128, MITM 64, handler threads 256, DNS 8 workers + queue 32 + 5 s, HTML 6 MiB / JSON 4 MiB, memory factors 8 / 12, chunked 16 MiB, UDP flows 64, topics 100, lines 2000 x 200, compiled 20,000 / 256 KiB, JSON walk depth 200, watchdog 60 s / 5 min / back-off 1,2,4,8,10 min, boot restart 20 s, task-removed 5 s, filter list 24 h, stale 14 d, alert channel names, permissions, allowBackup, the OS-picked proxy port, AGP 8.11.1, compileSdk 36, minSdk 30 (Android 11), filters.json version 13, versionCode 49 / 1.39, every timeout in docs/TIMEOUTS.md, thread table and ceiling 980 in docs/THREADS.md.

## Not checked
- Gradle 8.14.3 (no wrapper in the repo, cannot read the version from it).
- Order of the Home notes (docs/GUIDE.md:41), the "1 hour after a failed try" retry, docs/MEMORY.md, SELECTOR-AUDIT, BUGS_FIXED, TESTED-LOG (history files).
- Chrome flag names in docs/BROWSERS.md (external).
