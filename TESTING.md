# YTFocus

Free (MIT) Android app that filters youtube.com in the browser: applies 29
Unhook-style toggles (hide Shorts, home feed, recommendations, comments,
sidebar, header and more; block autoplay/annotations; optional comment
filtering) and blocks videos by title/channel keywords.

## How it works

- A local VpnService routes only the chosen browser's traffic to an in-app
  HTTP/HTTPS proxy on 127.0.0.1, on a port the OS picks at start.
- The proxy decrypts only *.youtube.com (locally generated per-host certs from
  a per-device CA generated on first run that you install once); everything
  else, including googlevideo.com media, is tunneled untouched.
- No browser setting is needed: Chromium-based browsers ignore the Android system
  proxy by default (verified on the rig: Cromite 153 writes "proxy":
  {"mode": "direct"} in its Local State with no user configuration; desktop
  Chrome not checked). The VPN layer captures the browser traffic by SNI instead.
- An injected JS/CSS layer applies the toggles and keyword rules to the mweb
  DOM; blocked cards are removed entirely (A->B->C becomes A->C).
- Keywords match titles and channel names. Case never matters; accents do, in one direction: a keyword that
  carries an accent is compared exactly (`má` matches `MÁ`, not `ma`, `mà` or `mả`; `đá` does not match `da`), and a
  keyword written without accents matches every accent variant (`cuop` matches `cuop`, `cướp`, `CƯỚP`). NFC and NFD
  spellings of the same word are the same word. `word` = contains, `=word` = exact word, `^word` = starts with.
  A search query containing a blocked word hides the whole results set; a
  direct link to a blocked video shows a "Video unavailable" style page.

## Topics (Home > Topics)
A topic = keywords + channels with a mode. Hide: matching videos go. Show only: while any Show-only topic is on, a video stays only if it matches one (Hide wins). Channels match whole words in the display name, ignoring case and accents: "TED" also matches "TED-Ed" and "TED Talks". Presets: Programming and Study (Show only), Games and Drama (Hide). YouTube's own category is only present on the watch page for the playing video (0 of 4 list pages), so it is not used.

Channel pages (/@x, /channel/, /c/, /user/): Show-only topics are skipped there by default, so a channel's own videos list stays intact; the continuation requests loaded on scroll are detected via the Referer. Settings toggle "Show-only topics on channel pages" applies them there too. Rig (2026-12-05, APK test build): toggle off - @GoogleDevelopers/videos and @LofiGirl/videos 30/30 visible, still 0 hidden after scrolling to 120 cards; toggle on - 29/30 and 26/30 hidden, matching the pre-exemption baseline.

## Build

Standard Gradle build (`gradle assembleDebug`). UI in English and Vietnamese
(language option in Settings). UI design adapted from Hex (MIT,
github.com/anomalyco/hex) - attribution in app/src/main/assets/licenses/.

## Tested (RC 1.39, last updated 2026-12-07, redroid 14 + Cromite 153 via Chrome DevTools Protocol). JVM 425 pass 0 fail (count from the CHANGELOG 1.21 entry; this header previously said 433, no run log found for 433; the remaining suite counts are as recorded in this document); jsdom fixture 15, signed-in 17, fi-injection 28, eq-matrix 88, start+excl 162, kwadv 15, kw-boundary 25, vi-kw 94, kw-script 11, shorts-skip, shorts-overlay 4, rich-item 8, perf-scan; rig A/B (from the earlier v1.14 runs): Shorts-only search results hidden with filter on. Added since 1.12: failure-injection fixes (502 pages, no POST retry, tunnel idle timeout), VPN foreground-service type for Android 15 (doc-based, not tested on a device), DNS fallback, QUIC to learned YouTube IPs gets ICMP so the browser falls back to TCP, QUIC to addresses resolved for other sites is forwarded, QUIC to unknown addresses is blocked (JVM only, not measured on a device), watch-page selectors, Shorts shelf removal, Topics save race fix, keyword normalization for non-Latin scripts, VI translation fixes, accessibility sizes, dark theme (NOT screenshot-verified)

Latest additions (2026-12-05, rig, APK sha256 6c0ba6cf03b74caff1c9b51882ad2f5a4197e8eb8da6617110c9e786d6ad7979):
- Card rescan no longer depends on requestAnimationFrame alone: a 400 ms setTimeout backstop flushes queued cards while the tab is hidden/background (rAF never fires there). Verified on the rig: with Cromite in the background, a non-matching search card is hidden (was 0 hidden before the fix). jsdom: tools/raf-stall-test.js (red on the old code, green after).

2026-12-05, rig, APK sha256 76297be127b68c84e4a595514a2f6eee69096aa3ff3a1b8a234524258518dc23:
- Setup wizard walked end to end in EN and VI (5 screens). Real-phone certificate install via Settings is NOT tested.
- Cards are rescanned before the next paint: hide delay median 49 ms (was 175 ms, with dropped batches). Radio/Mix cards are filtered.
- Kill -9 of the app: VPN is back within 80 s (Watchdog 60 s alarm + START_STICKY; measured when the running tick was 60 s: a healthy running service now ticks every 5 min, 60 s with "Block connections without VPN" on, so without lockdown the tick can take up to 5 min and only the system's sticky restart is faster), browser keeps working unfiltered meanwhile (an earlier run below measured 37 s; both fit one 60 s alarm cycle plus startup).
- App network blackholed for 25 s (iptables on the app uid, eth0 untouched): page load fails, tun0 and process stay up, first load 15 s after restore is filtered again.
- Idle 10 min: 15 CPU ticks, 10 alarm wakeups. Browsing 10 min (52 page loads): 238 ticks. mAh is only an estimate, no real battery on the rig.
- Not measurable on the signed-out rig: home feed, Shorts player (YouTube bot check). Not tested: real phone, Android 15+, Doze.

Older results (v1.12):

Verified on the emulator (redroid, no physical phone):
- Per-install CA generated on first run with a globally unique CN; the Android
  platform trust store accepts it (TrustManager check run as the app's uid).
- Official Android 14 CA install flow end to end (emulator): app exports the PEM to
  Downloads, user installs it via Settings > Security > Install a certificate.
- Proxy MITM chain: per-host leaf certs signed by the per-install CA with
  correct SANs; non-YouTube hosts tunneled untouched.
- All three keyword modes on mweb search: contains (also matches Vietnamese
  diacritic variants, e.g. "nhac" hides "nhạc"), =exact word, ^starts with.
  A query containing a blocked word hides the whole results set and shows a
  "Results hidden" empty state instead of a blank page; non-matching searches
  are unaffected.
- Injected notices follow YouTube's page language: with the device in
  Vietnamese, the blocked-search notice renders in Vietnamese; in English, in
  English (server-rendered <html lang> captured at document start).
- Element toggles apply live and persist across restarts; keywords persist.
- Upgrade path: installing v16 over v13 keeps keywords, toggles and the
  installed CA.
- Proxy overhead on the mweb homepage: median +19 ms over direct (~8%, 5 runs
  each, browser UA).
- Toggle deltas captured as before/after screenshots on home, search and watch
  (2026-12-04, signed out, consent overlay bypassed via SOCS/CONSENT cookies):
  header and search bar hidden, Shorts tab removed from the bottom bar,
  comments and related-video blocks hidden on watch.
- Every selector in injection.css compiled and hid its fake-DOM counterpart in
  the Chromium engine via CDP (tools/csscheck.js, 0 failures / 0 skips,
  2026-12-04). This proves the CSS is valid and matches its intended targets;
  it does not prove YouTube's real DOM uses the same element names.
- mweb home has no page-subtype marker, so page detection now uses an injected
  data-ytf-page attribute (fixed a hideHome regression, 2026-12-04).
- Old-format CA (no unique suffix) is regenerated on next app start.

Not verified on this test machine:
- The watch-page "Video unavailable" block and Shorts-player sequence: YouTube
  serves a bot check ("Sign in to confirm you're not a bot") to this machine's
  datacenter IP, replacing the player, so these paths could not be exercised.
  The watch notice's Vietnamese branch shares the code path verified on the
  search notice.
- Cromite rejects locally installed CAs under its own hardening policy even
  when the platform trusts them; desktop/real-Chrome behavior untested here.
- The machine is signed out, so hiding a populated (signed-in) home feed is
  untested; the "Shop from Shorts" block in search results is not covered by
  any toggle yet.

## DOM corpus (real captured pages)

`tests/dom-corpus/` holds real m.youtube.com / music.youtube.com pages captured after
hydration in Chromium, plus three checks over them (see docs/DOM-CORPUS.md):

- `node tests/dom-corpus/property.js` - no toggle hides the player, the search box, the
  app root or a card it does not own, and the keyword layer removes exactly the cards
  whose own text carries the keyword (the oracle is computed from the page text).
- `node tests/dom-corpus/fuzz.js` - seeded mutations of real DOMs, same checks.
- `node tests/dom-corpus/selector-gate.js --check` - fails when a selector the app ships
  stops matching the real pages pinned in `tests/dom-corpus/selector-baseline.json`.
- `sh tests/dom-corpus/run-group-check.sh` - for every named selector group, how many real
  pages of each type it matches nothing on, and red when a group that matched cards on a
  page type now matches none. The matrix is `docs/SELECTOR-GROUP-COVERAGE.md`; 1118 pages
  in 14 shards, about 78 s. `tools/dom-corpus-groups-test.js` is the 6 s CI sample.

CI runs all three (`dom-corpus` job, and the `tools/dom-corpus-*-test.js` entries inside
`tools/run-node-checks.sh`). Measured 2026-12-15 on the capture box: 1,118 pages in the corpus, 41 selectors pinned live
over 42 pinned pages, property 109 pages / 1,623 cards / 530 checks 0 violations (1 known issue
recorded in `tests/dom-corpus/known-issues.txt`), fuzz 60 rounds / 50 mutations 0 failures. Counts are read
from them.

## Suites at this tip

Counts are read from the source tree, not from a run: 2867 `@Test` annotations under app/src/test and 84 tools/*-test.js files. Neither number is a pass count. The Gradle JVM suite and the Kotlin compile were not run for the changes listed in the CHANGELOG 1.39 entry marked "Not compiled, not run"; the node tests were run (gap-docs, gap-docs-final, gap-docs-final2, gap-privacy, gap-ui, settings-guards, status-notices).

Run the JVM suite from a clean state, so a stale build cache cannot hide a failure:

```
gradle testDebugUnitTest --rerun-tasks --no-build-cache
```

Run one node test with `node tools/<name>-test.js` (gap-ui needs the node_modules of the repository on NODE_PATH).
Most node tests need jsdom (plain `require("jsdom")`, the repo has no package.json): use `tools/run-node-tests.sh tools/<name>-test.js` (or `--all`), which finds jsdom and sets NODE_PATH, and says so if it is missing.

## Not verified on a real phone

Every item below was, at most, checked on the Android 14 emulator (redroid, Cromite 153) or with jsdom/JVM tests. None was checked on a physical phone. Each line says how to check it, in one line. Tick a box only with the date, the device, the app version, and a screenshot or log name.

### A. Phone and system (release note A1 to A9; this list covers A1 to A7)
- [ ] A1 Certificate install through Settings, incl. Honor / MagicOS path, and stock Chrome accepting it. Check: follow the setup wizard on the phone, open youtube.com in Chrome, expect no "Your connection is not private".
- [ ] A2 Filtering in stock Chrome (the emulator used Cromite). Check: load search, home, watch and channel pages 20 times; expect the filter applied on 19 or more and no blank page.
- [ ] A3 Android 15 and newer: foreground-service type, and restart after reboot. Check: start the filter, reboot, expect the VPN back within 120 s with no manual step.
- [ ] A4 Battery and Doze. Check: leave the filter on overnight with the screen off; read battery use in Settings and count watchdog restarts in the log.
- [ ] A5 Signed-in home feed, Shorts player, blocked watch page (emulator is signed out and gets a bot check). Check: sign in on the phone and open each; expect Topics applied to Home, blocked Shorts skipped, a blocked video showing "Video unavailable".
- [ ] A6 Always-on VPN and "Block connections without VPN". Check: turn both on, force-stop the app, open Chrome; expect no network while it is down and the service back within 90 s (the app's own 60 s restart timer, which is the tick while "Block connections without VPN" is on; 90 s is a test allowance, not a guarantee).
- [ ] A7 Update over an earlier build keeps keywords, topics, certificate and switches. Check: install 1.0 with `adb install -r` over the previous APK on the phone; compare Home and Block settings before and after.

### B. Items from the unhook-gap and fault-paths work
- [ ] IPv6. Check: on a network with IPv6, load YouTube in Chrome and confirm in the log that AAAA lookups for YouTube names got "no address" and the page loads over IPv4 and filtered.
- [ ] Vietnamese "unrelated results" shelf titles (hideInaptShelves, off by default). Titles are matched in English plus guessed Vietnamese without diacritics; the check used synthetic shelves and a real search DOM with the header text patched. Check: with the app in Vietnamese, search a term that shows "Người dùng cũng tìm kiếm" and "Tìm kiếm liên quan" shelves; expect both gone with the switch on, and note the exact titles YouTube shows.
- [ ] Comment avatars (hideCommentAvatars, off by default). No fixture has a comment element, so this is a synthetic DOM test. Check: open a watch page with comments, turn the switch on, expect avatars gone and comment text kept.
- [ ] "More from YouTube" (hideMoreFromYouTube). Desktop site only; no guide in any fixture, no test. Check: open the desktop site in Chrome, turn the switch on, expect the section gone from the guide; or mark it "mobile: no effect" in the app.
- [ ] Home redirect (redirectHomeToSubs, off by default). Only a jsdom navigation event was tested. Check: switch on, open youtube.com; expect the Subscriptions page, and the Back button should not trap you on Home. If "login redirect" meant sign-in, add a separate line: sign in, and confirm you are not redirected in a loop.
- [ ] Toggles with no test naming their class: Home, Shorts, Mixes, Notifications, Unrelated results, Explore, Subscriptions page. Check: turn each on, load the page it names on the phone, and expect the element gone. Source: docs/toggle-status.md.
- [ ] Endscreen, comment threads, merch, fundraiser, ad-slot, live chat and playlist panel hiding: covered only by synthetic-fixture tests, and docs/SELECTOR-AUDIT.md marks their selectors DEAD against real captures. Check: on a phone, open a page that shows each element, turn its switch on, expect it gone.

### C. Not a phone item, but still open
- [ ] Dark theme screenshots on the current version (last screenshots are 1.16). Check: take dark screenshots of Home, Topics and Hide page elements at font 1.0 and 2.0, and measure muted-text contrast (4.5:1 or more).
- [ ] Rig 48 h stability. Check: log start and end times, crashes, unplanned restarts. This proves the emulator, not the phone.

## Browser proxy mode note (Cromite / Chromium)

A pristine Cromite profile writes `proxy: {mode: "direct"}` into its Local State. In that mode the browser ignores the HTTP proxy the VPN advertises. Since v1.9 the app terminates TCP inside the tun (TcpBridge), reads the SNI and forwards through the local filter proxy, so filtering works regardless of the browser proxy setting. Port 853 (DNS over TLS) is reset so the browser falls back to plain DNS.

Measured on redroid 14 (not a physical phone, no battery data): 65 min soak, 189/189 page loads filtered; idle CPU 0 ticks in 80 s with the filter on and an empty tab (release build 88155c6d, a build id, not a commit in this repo); while browsing about 2.2% of one core (older build, before the tun read-loop fix, so likely lower now, not re-measured). RSS about 150 MB. Not verified: battery on a real phone, Doze, large uploads, stock Chrome (IPv6 has its own checklist item above).

## If Android kills the app

Since this change the app keeps a watchdog alarm (exact alarm, USE_EXACT_ALARM; every 60 s when this was measured, now every 5 min while the filter runs and every 60 s when it is down or "Block connections without VPN" is on) that restarts the VPN service if the process died while the filter was on. The Stop button and a VPN revoke disarm it. Measured on redroid 14 with kill -9: browser keeps loading pages unfiltered while the app is down, tun0 and the filter came back 37 s after the kill (alarm interval is 60 s, so up to ~60 s; a later run on 2026-12-05 measured 80 s, see above), and a Stop press stayed stopped for 95 s+. After a reboot the filter comes back by itself (verified with a real reboot of the rig: about 80 s). Not verified: real phone, Doze, Android 15+. Force-stop from Settings cancels alarms, so the filter stays off until you open the app.

For a stronger guarantee, in Android Settings > Network > VPN > YTFocus turn on "Always-on VPN" and "Block connections without VPN" (blocks the browser while the app is down). Always-on is NOT verified on a phone: on redroid, setting it makes the system start the service at boot, but kill -9 did not make the system restart it within 90 s.

## Keyword matching

One keyword per line. Matching ignores case, accents and Vietnamese tone marks (d/đ are the same), and collapses runs of whitespace. A keyword typed with accents also matches the unaccented title and the other way round ("nhạc" and "nhac" are the same, and "má" also matches "ma" and "mã"). This is deliberate: for a blocker a miss is worse than an extra hidden video. Accents fold only on Latin, Greek and Cyrillic letters; in Korean, Japanese kana and Thai/Indic text the marks are part of the letter and are kept. Both the JSON filter (Kotlin) and the page script (JS) use the same rules; `tools/jsmatch.js` checks the JS side.

Case folding also covers German sharp s (it matches "ss", so "STRASSE" and the sharp-s spelling are the same) and Greek final sigma (it matches plain sigma). JsonFilter.norm and injection.js norm do the same; tests: NormCaseFoldTest, tools/norm-fold-test.js.

Curly quotes fold to straight ones (a keyword typed with ' matches a title written with the curly one, and the other way round), and U+001C..U+001F at the edge of a keyword or title are trimmed like other whitespace on both sides. Tests: NormMoreFoldTest, tools/norm-more-test.js.

- `word` or `a phrase`: contains
- `=word`: whole word only (neighbours must not be letters or digits; `_` counts as a separator)
- `^start`: title or channel starts with it

Verified by unit tests (JVM) and a node parity check. Not verified on every real YouTube page.

## Security notes

- The per-install CA private key is in the app's private storage (files/ca/key.der, mode 0600, directory 0700, owner = app uid; checked on redroid with ls). Android Keystore is not used (the key must sign a leaf per host; kept as a residual risk, see below). Backups are off (allowBackup=false) so adb/cloud backup cannot copy it.
- The CA carries a critical Name Constraints extension permitting only youtube.com and its subdomains. OpenSSL rejects a leaf for example.com signed by it ("permitted subtree violation") and accepts m.youtube.com (checked 2026-12-04). Older CAs without the extension are regenerated on the next start, so the certificate must be installed again once.
- The proxy listens on 127.0.0.1 only, on a port the OS picks at start (a fixed port is a port another app could hold first; checked with netstat on redroid). Other apps on the same phone can still connect to that port, but a request without the per-process token gets a 407 and the connection is closed (ProxyAuth.kt, ProxyServer.kt), so they cannot use it.
- Only the allowed browsers are routed into the VPN; other apps bypass it (root and shell connections left the tun0 counters unchanged). Only *.youtube.com is decrypted; other hosts are tunneled.

### Local proxy port (127.0.0.1, picked by the OS at start)
Only the app's own TCP bridge uses this port. Each CONNECT must carry a random per-process token (X-YTF-Auth); anything else gets `407` and is closed, so other apps on the phone cannot use the MITM proxy. The VPN no longer advertises an HTTP proxy. Rig check: raw CONNECT without or with a wrong token returned 407, and the filtered page still loaded. Residual: a process running as root, or one that can read the app's memory, can still get the token or the CA key.

## Clean install / reinstall the certificate
1. Install the APK and open YTFocus. Tap "Install certificate in settings" (Home > Certificate; the setup wizard has a button for the same step). The app saves `YTFocus-CA-<hash>.pem` to Downloads (hash = first 8 hex of the CA SHA-256; earlier YTFocus-CA files are removed first) and opens Security settings.
2. Android 13+: Settings > Security & privacy > More security settings > Encryption & credentials > Install a certificate > CA certificate > Install anyway > pick `YTFocus-CA-<hash>.pem` from Downloads. Android 11 and 12: Encryption & credentials is on the Security page itself. (Menu names vary a little by maker.)
3. Back in the app, turn the filter on and accept the VPN prompt.
4. Upgrading from a build before v1.12 (old CA, no Name Constraints): Settings > Security (Android 13 and newer: More security settings) > Encryption & credentials > User credentials > remove the old "YTFocus CA", open the app (it makes a new CA), then repeat steps 1-3.
Steps match the in-app text (strings.xml setup_cert_steps and setup_cert_steps_14) as of this build.

## Uninstall
1. Open YTFocus and press Turn filter off.
2. Settings > Security (Android 13 and newer: More security settings) > Encryption & credentials > User credentials > YTFocus CA > Remove.
3. Uninstall the app. The VPN entry and the stored CA key go with it.

## Turn off Secure DNS (Private DNS)

YTFocus filters through the local VPN. If the browser sends its DNS lookups over its own encrypted channel, they bypass the app and pages can fail with ERR_NAME_NOT_RESOLVED. Turn it off in the browser you use:

- Chrome: three dots menu > Settings > Privacy and security > Use secure DNS > off.
- Cromite: same path (Settings > Privacy and security > Use secure DNS > off). Menu names can differ slightly between versions.
- Android system setting: Settings > Network & internet > Private DNS (on some phones Settings > Connection & sharing > Private DNS) > Off or Automatic. Do this too if you set a custom Private DNS hostname.

Seen on the test rig: with the browser's own DNS the lookup failed (see Troubleshooting). Not measured on a real phone: the exact menu names on each vendor's Android and whether the system Private DNS alone causes it.

Tiếng Việt: Tắt Secure DNS (DNS riêng) để bộ lọc hoạt động. Chrome/Cromite: Cài đặt > Quyền riêng tư và bảo mật > Sử dụng DNS an toàn > tắt. Android: Cài đặt > Mạng và internet > DNS riêng > Tắt hoặc Tự động (trên một số máy: Cài đặt > Kết nối và chia sẻ > DNS riêng). Chưa kiểm trên điện thoại thật: tên menu chính xác theo từng hãng.

## Troubleshooting
- Browser says "Your connection is not private" on youtube.com: the YTFocus CA is not installed or is an old one. Remove old "YTFocus CA" entries, open the app and install the certificate again (steps above). The app shows a warning when the CA has 30 days left.
- Filter is on but YouTube looks unfiltered: only the browser the app is set up for is routed. Check the key icon in the status bar, then reload the page. Another VPN app replaces YTFocus (Android allows one VPN): turn the other one off.
- Filter stopped by itself: the watchdog restarts it at its next check: within a minute if the filter was down or "Block connections without VPN" is on, up to 5 minutes otherwise. If your phone kills background apps, set the app's battery use to Unrestricted. A forced stop from Settings keeps it off until you open the app.
- Page loads but a keyword does not hide a video: keywords are matched on the card title and channel name. `=word` matches one whole word, `^word` the start of the title. Reload after changing keywords.
- Chrome "Desktop site" uses www.youtube.com, which is filtered too. Verified on the rig with a desktop user agent only, not with the real phone setting; see STATUS.md.
- YouTube app (not the browser) is not filtered.
- Pages do not load (ERR_NAME_NOT_RESOLVED): turn off Secure DNS / private encrypted DNS in the browser (Chrome/Cromite: Settings > Privacy and security > Use secure DNS). When the browser uses its own private DNS it bypasses the app's DNS filter.
  - Tiếng Việt: Nếu trang web không tải (ERR_NAME_NOT_RESOLVED): tắt Secure DNS / DNS riêng mã hóa trong cài đặt trình duyệt (Chrome/Cromite: Cài đặt > Quyền riêng tư > Sử dụng DNS an toàn). Khi trình duyệt dùng DNS riêng, nó bỏ qua bộ lọc DNS của app.

- unhook-gap (jsdom): `NODE_PATH=<node_modules> node tools/unhook-gap-test.js` covers the 5 new toggles and the search shelves. REAL = m.youtube watch fixture; SYNTH = hand-built desktop DOM. Not an on-device check.

## Low-heap JVM tests (a 96 MiB heap, like a 1 GB phone)

HeapScaleRealTest checks the heap-scaled limits against the real heap of the
JVM it runs in, not a test seam. Its two `child96...` methods spawn a child
JVM with `-Xmx96m` (via com.ytfocus.app.proxy.LowHeapMain) and assert the
child's exit code:
- `scaledLimitsComeFromTheRealHeap`: flowLimit/upWindow/firstFlight/
  readBuffer/TailBudget/BodyBudget/rewriteCapHtml take the 96 MiB values
  (32 flows, a 24576-byte window, 6 MiB tails, a 19.2 MiB body budget, an
  HTML rewrite cap of about 1.8 MiB).
- `flowsAtTheLimitAndALargeRewriteDoNotOom`: 32 fake flows hold their
  worst-case buffers (upload queue, first flight with its copy, read buffer)
  while a 1.5 MiB HTML page is really relayed and rewritten; asserts no OOM,
  the rewrite happened, the whole body arrived and the budgets are back at 0.

Run: `./gradlew :app:testDebugUnitTest --tests "com.ytfocus.app.proxy.HeapScaleRealTest"`;
the parent methods pass only when both children exit 0. Without gradle:
`java -Xmx96m -cp <unit-test classpath> com.ytfocus.app.proxy.LowHeapMain
com.ytfocus.app.proxy.HeapScaleRealTest flowsAtTheLimitAndALargeRewriteDoNotOom`.
