# RC checklist: what to run once, in order, before the APK 1.0 goes out

Short run order. The long form with every reason is RELEASING.md; the phone checks are in TESTING.md (A1 to A7) and docs/device-checks.md. Tick a box only after the command printed the expected line, and write the line down. Never put a key, a password or a keystore path in this file, in a commit or in chat. "KHANG" marks a step only the owner can do or decide.

Roles: one person builds and signs the APK. The filter-list owner holds the filters key. APKs are not sent to the owner; he installs when he decides.

## 1. Freeze
- [ ] One commit on main is the release candidate. Record `git rev-parse HEAD`: that SHA is what every later step refers to.
- [ ] `git status --short` is empty on the build machine. No [bracket] is left in docs/GUIDE.md, docs/RELEASE_NOTES_1.0.md (`grep -n '\[' ` on each and read the hits).

## 2. Tests (one gradle at a time, at least 3.8 GB free RAM)
- [ ] `bash tools/run-full-tests.sh`. Expect `BUILD SUCCESSFUL`, then a `JVM <tests> 0 0` line, then `FULLDONE`. It uses `--rerun-tasks --no-build-cache` on purpose.
- [ ] `bash tools/run-parity.sh`. Expect `PARITY ALL PASS`. Copy the `PARITY TOTAL` line into STATUS.md.
- [ ] `bash tools/run-rc.sh`. It needs the real captured pages (`YTF_REAL_DIR`, default `/work/ytf`, a `real*` directory) and sets `YTF_REQUIRE_REAL=1`. Expect no `RC FAILED` and `PARITY ALL PASS`.
- [ ] Any test marked skipped has a reason in TESTING.md. A failing test is never skipped to get green.

## 3. Version
- [ ] `app/build.gradle.kts`: `versionName = "1.0"`, `versionCode` above every APK ever shipped (it is 78 at 1.0; check the current value first. Android refuses a lower code over a higher one).
- [ ] CHANGELOG.md: "Verified" only for what a test or rig run backs; the rest under "Not verified".
- [ ] Commit "release 1.0", tag `v1.0`, record the SHA. Run section 2 again on this commit if anything but version files changed.

## 4. Filter list: check now, publish later (RELEASING.md section 2; skip only if `filters/filters.json` equals the published list)
- [ ] `python3 tools/filters/precheck.py filters/filters.json --same-as ../ytfocus-filters/filters.json`: `PRECHECK OK`.
- [ ] `bash tools/filters/dry-run-release.sh ../ytfocus-filters`: `DRY RUN OK` (proves the scripts with a throwaway key; the real key is not used).
- [ ] Key match: the `PUBLIC_KEY_B64` in `FilterList.kt` equals `pubkey.pem` in ytfocus-filters (command in RELEASING.md section 2, step 3).
- [ ] The bundled `filters/filters.json` in the APK source is the same version. If it changed after step 3, go back to step 3.
- [ ] Do NOT sign or publish this list yet: the bundled list is not signature-checked, and the public list must not change before the 1.0 build has run on the rig. Signing and publishing is step 8, with a new version number if the list changed.

## 5. Build and sign the APK
- [ ] Clean checkout of tag `v1.0`. Export `YTF_KEYSTORE` and `YTF_KS_PASS` without echoing them. KHANG supplies or approves the keystore; it is never in the repo.
- [ ] `gradle assembleRelease` (the gradle under `/work/ytf/build`, under `flock /tmp/ytf-build.lock`). An unsigned result (no `YTF_KEYSTORE`) is a failed build.
- [ ] `apksigner verify --print-certs <apk>` shows the release certificate. Record the SHA-256 fingerprint and compare with the previous release: a different one means Android refuses the update. They are not on PATH; on rig-a they live in the SDK at `/work/ytf/build/android-sdk/build-tools/36.0.0/` (35.0.0 also there): `BT=/work/ytf/build/android-sdk/build-tools/36.0.0; $BT/apksigner verify --print-certs <apk>` (needs `java`, found at /usr/bin/java, 21). Tried 2026-12-08 on an old test release APK: prints the signer DN and SHA-256 digest, rc=0.
- [ ] `$BT/aapt dump badging <apk>` (tried on the same APK: first line shows package, versionCode, versionName): versionName 1.0 and the new versionCode.
- [ ] `sha256sum ytfocus-1.0.apk > ytfocus-1.0.apk.sha256`. Put the hash in RELEASE_NOTES_1.0.md, STATUS.md and the release page.
- [ ] Copy `app/build/outputs/mapping/release/mapping.txt` next to the APK and keep it with this RC (same folder as the `.sha256`). Release builds rename classes; without this file the class names in `lastFailure` and logs cannot be decoded back to source names. Do not discard it when the build folder is cleaned.

## 6. Install on a clean device and rig soak
- [ ] Rig only (emulator): install over the previous build with `adb install -r`, restore baseline, confirm Home shows running, the certificate row shows the tick ✓ (TalkBack says "Installed"), and a filtered page (RELEASING.md, "Build and sign the APK"). Record the result as an emulator result.
- [ ] First install on a physical phone is A1 below: not verified. the owner decides when anything is installed on his phone; APKs are not sent to him (RELEASING.md, "Roles").
- [ ] Update over an older install (an older release): Hide search shelves (`hideInaptShelves`, split from `hideInapt`) is OFF for users who had `hideInapt` on; they must switch it on to hide shelves again. Say so in the release notes. Not tested on a phone.
- [ ] 48 h soak with this APK (takes two days; start it as soon as the APK exists). Pass: crashes 0, unplanned restarts 0, open P1 bugs 0, with start and end times. This proves the emulator, not the phone. Do not publish before it has finished with those values. Owner (proposed): the rig owner runs it and reports the start and end times; the person who builds and signs the APK ticks the box.

## 7. Phone checks (KHANG's phone: only he decides when anything is installed on it)
Each box needs the date, device, app version and a screenshot or log name. What is not done stays listed as not verified in the release notes.

### A1 to A7
All seven: not verified (checked at most on the Android 14 emulator, redroid, Cromite 153, or with jsdom/JVM tests). Tick a box only with the date, the device, the app version, and a screenshot or log name.
- [ ] A1 Certificate install through Settings, incl. Honor / MagicOS path, and stock Chrome accepting it. Check: follow the setup wizard on the phone, open youtube.com in Chrome, expect no "Your connection is not private". Then close the browser completely (force-stop it) and open it again: the page opened right after the install loads without filtering (no `ytf-css`), and the same page is filtered after the reopen (measured on Cromite, css 0 then 1).
- [ ] A2 Filtering in stock Chrome (the emulator used Cromite). Check: load search, home, watch and channel pages 20 times; expect the filter applied on 19 or more and no blank page.
- [ ] A3 Android 15 and newer: foreground-service type, and restart after reboot. Check: start the filter, reboot, expect the VPN back within 120 s with no manual step.
- [ ] A4 Battery and Doze. Check: charge to 100%, run `adb shell dumpsys batterystats --reset`, leave the filter on for 8 hours overnight with the screen off, then read `adb shell dumpsys batterystats --charged com.ytfocus.app` or Settings > Battery > Battery usage > YTFocus, and the wake-up count of the app in `adb shell dumpsys alarm`. Pass (proposed, the owner decides): `adb shell pidof com.ytfocus.app` prints the same number before and after (no unplanned restart; a release APK writes nothing to logcat, so the log cannot show one) and the app has at most 96 wake-ups in the 8 hours (the running tick is every 5 minutes, 12 an hour, docs/RESTART_PATHS.md). No battery percent limit exists in the code or docs, and none was measured (docs/ALTERNATIVES.md), so the percent is only written down.
- [ ] A5 Signed-in home feed, Shorts player, blocked watch page (emulator is signed out and gets a bot check). Check: sign in on the phone and open each; expect Topics applied to Home, blocked Shorts skipped, a blocked video showing "Video unavailable".
- [ ] A6 Always-on VPN and "Block connections without VPN". Check: turn both on, kill the app process (`run-as com.ytfocus.app kill -9 <pid>`, which works only on a debuggable build (docs/RIG_TESTS.md); on the release APK it needs root, or mark this step not checkable; a force-stop from Settings clears the watchdog alarm, see device-checks.md), open Chrome; expect no network while it is down and the service back within 90 s (the app's own 60 s restart timer, which is the tick while "Block connections without VPN" is on; 90 s is a test allowance, not a guarantee).
- [ ] A7 Update over an earlier build keeps keywords, topics, certificate and switches. Check: before the update write down from Home the number on Hide page elements, on Block by keyword and on Topics, the Certificate row text, the Always-on VPN value and the language, and from `adb shell dumpsys package com.ytfocus.app` the lines versionCode and firstInstallTime; install 1.0 with `adb install -r` over the previous APK on the phone, open the app and read the same values. Pass (proposed): every Home value is the same, firstInstallTime is the same (an update, not a reinstall), versionCode is the new one and the Certificate row says "Installed".


### No supported browser (measured on the Android 14 rig, not on a phone)
- [ ] On a device with no browser YTFocus can filter installed, or with every browser turned off, tap "Turn filter on". Expected: Home shows "No browser YTFocus can filter is installed, or none of them is turned on. The filter did not start." with a "Get Chrome" button, the "No supported browser" notice arrives, and the VPN stays off (no key icon in the status bar: the service returns before it builds the tunnel). Turn on a browser in the Browsers row, or tap "Get Chrome" and install it, then tap "Turn filter on": the filter starts and Home says "Filter is on".

### Uninstalling the app (measured on the Android 14 rig, not on a phone)
- [ ] Write down the certificate list (Settings > Security > Encryption and credentials > User certificates), uninstall the app, then open the list again. Expected: the YTFocus CA is still there, 1 certificate before the uninstall and 1 after it, the list unchanged; Android keeps user certificates when an app is removed. Delete it by hand there if it should not stay.

### device-checks.md
All: not verified. Quoted by title from docs/device-checks.md (the current copy). Record the Android version and the result in docs/TESTED-LOG.md.

### Boot and update (BootReceiver, ReplaceReceiver), services part section 3
- [ ] Filter on, reboot, unlock, wait 60 s: filter back. Then install a new APK over the old one (`adb install -r`) and wait 60 s. Repeat with the filter turned off by the Stop button: nothing may start.
- [ ] Reboot and do NOT unlock the phone for 2 minutes (credential-encrypted storage). BOOT_COMPLETED arrives after unlock; the filter returns after unlock, not before. Expected, but record it.

### Revoke (onRevoke), services part section 5
- [ ] Start another VPN app while the filter is on. Expected: the "YTFocus filter stopped" alert, VPN icon from the other app, no restart loop. Then start YTFocus from Home: it must work with DNS alive.

### Live regions (announcements without moving focus), accessibility part section 5
Turn TalkBack on. Each line: do it, then listen for the spoken text. FAIL if TalkBack stays silent.
- [ ] Home: tap the main button to start the filter: "Filter is on" is spoken. Stop it: "Filter is off" is spoken.
- [ ] Home, Private DNS note: start the filter with Private DNS strict (`adb shell settings put global private_dns_mode hostname`, `adb shell settings put global private_dns_specifier dns.google`): the note is spoken when it appears.
- [ ] Home: refuse the VPN dialog: the "VPN permission denied" note is spoken.
- [ ] Home, certificate row: open the app with the CA installed (nothing spoken). Remove the CA (Android 11 to 13: Settings > Security > Encryption & credentials > User credentials; Android 14 and newer: Settings > Security & privacy > More security & privacy > Encryption & credentials > User credentials, not checked on a device), return to the app: the new note is spoken once. Reinstall the CA from the app: the change is spoken.
- [ ] Home, Always-on: turn on "Block connections without VPN" in VPN settings, stop the filter in the app: the lockdown note is spoken.
- [ ] Setup (`adb shell pm clear com.ytfocus.app`): finish a step, the text of the next step is spoken (the step body is a live region). The progress bar (3 steps) speaks "Step N of 3" (for example "Step 2 of 3"). Refuse the VPN dialog at step 3: the refusal note is spoken.
- [ ] Certificate screen: make the installer fail to open (only a phone with no certificate installer does this; cancelling the system dialog, or having no screen lock, does not show the note: the app ignores the dialog result). If no phone can do it, mark this line not checkable.
- [ ] Topic editor: tap Delete topic once: the topic is deleted at once, "Deleted <name>" shows with an "Undo" button. Wait 5 seconds: the button goes away. Tap Undo before that: the topic is back.
- [ ] Keywords: paste 2,100 lines: the note "Only the first 2000 lines or 256 KiB are kept, 200 characters each. The rest is cut when saved." is spoken once.

### Vietnamese Telex typing (real keyboard), accessibility part section 6
Install Gboard (or Unikey for Android) and set Vietnamese (Telex). Unit tests cannot fake an IME composition, so this is the only check of it.
- [ ] Keywords page (Home > Block by keyword): type `tieesng` and do NOT press space; the word stays underlined (composing). Press Back at once, reopen the page: the line is `tiếng`. FAIL if it is missing, `tie`, or `tieesng`.
- [ ] Same in a topic (Topics > a topic > Keywords box): type `tieesng`, press Back at once, reopen: `tiếng` is there. Repeat in the Name and Channels boxes.
- [ ] Type `tieesng`, wait 1 second without pressing anything, watch YouTube in Chrome (filter running, keyword page open): the half-typed word must NOT be blocking videos yet (nothing is saved until the word is committed by a space or by leaving).
- [ ] Commit with a space: after about 300 ms the text is saved; reload the YouTube page (the settings are read when a page loads), then a video titled with `tiếng` is hidden. Autocorrect is off: the keyboard does not capitalise or change `skibidi` or `=game`.
- [ ] Hardware keyboard or a different IME (Samsung keyboard): repeat the first two checks.
Record: keyboard app and version, Android version, and what the box held after Back.

## 8. Publish the filter list (after the soak)
- [ ] KHANG or the list owner: sign with the real key, `FILTERS_SIGNING_KEY=<path> ./sign.sh`, expect `Verified OK`. Only the owner has the key.
- [ ] Commit `filters.json` and `filters.json.sig` in one local commit, clone it to a fresh directory, `./verify.sh`: `Verified OK`. Push. Record the commit SHA.
- [ ] Both URLs serve the new version and the signature verifies (raw.githubusercontent.com main, and jsDelivr pinned to the commit SHA; not `@main`).
- [ ] The bundled `filters/filters.json` in the APK source is the same version as the published one.

## 9. Publish APK
- [ ] GitHub release for `v1.0`: the APK, the `.sha256`, RELEASE_NOTES_1.0.md as body with the "Not verified on a real phone" section kept. State who built it, the date, the soak result, and that it has not been checked on a physical phone.
- [ ] KHANG: tell him the release exists and where. Do not attach the APK to a message.
- [ ] Download the published APK and compare its sha256 with the recorded value.
- [ ] STATUS.md: latest APK, commit, sha256, filters version, filters commit.
- [ ] Watch the rig for 1 h on the published list: Home shows the new list version, no signature rejections in the log. Owner (proposed): the rig watch reports; the person who builds and signs the APK ticks the box.

## If a step fails
Stop. Do not edit `filters.json` after it is signed (sign again). Do not sign with a debug key or a different keystore. A bad release is fixed forward with a higher versionCode and a new filter-list version (RELEASING.md "Rollback").
