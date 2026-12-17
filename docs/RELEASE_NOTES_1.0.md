# YTFocus 1.0 release notes

Released 2026-12-15 (tag `v1.0`, asset `ytfocus-1.0-vc78.apk`).

This is the launch build: versionName 1.0, versionCode 78.

Build: version 1.0 (versionCode 78). Read from the published asset `ytfocus-1.0-vc78.apk` on the v1.0 release page (checked 2026-12-17): APK sha256 `f5030c6677d93fa7d8f43d8068e00cc42c0d6b4fcfa1964536d9e752a5777d58`, 3393089 bytes, certificate sha256 `ddaa4797c51f2385fd70320979ad6e33e682fa73e61dbb98012c121de1a86818` (SHA-256 of the 1009-byte DER of the first certificate in the APK Signature Scheme v2 block), build revision `f0ca30505e2d98d58ec7470cbdc633074a0a4a22` (what the APK's own `META-INF/version-control-info.textproto` records). The APK records no build date and no builder name, so this file states neither; the release page dates the upload 2026-12-15.
Stability: no 48-hour emulator run for this build yet (the emulator loses the tunnel path at the kernel, see the not-verified table). Automated test results for this build: the node suite, the doc gates, the fill group, the JVM subset and dom-fuzz were all green in the release run of `tools/postmerge-check.sh` before the upload (recorded then; an APK carries no test results, so this line cannot be re-checked from the asset). These are emulator and test results, not physical-phone results (see below).

## Features
Filters youtube.com in the browsers you turn on, from Chrome (stable, Beta, Dev, Canary) and Cromite to Brave, Edge, Vivaldi, Samsung Internet, Opera and Firefox (Beta, Nightly), on Android: 29 toggles that hide page elements (21 of them on by default; they include Shorts, Notifications, Explore and Annotations), blocking by keyword on video titles and channel names (case- and Vietnamese-diacritic-insensitive; a leading `=` means whole word in every script, so `=game` matches "game" and not "gamer", and to match inside a longer word you type the word without `=`), and Topics (Show only / Hide; channel entries match whole words in the channel name, so "TED" also hides "TED-Ed"). English and Vietnamese interface, light and dark. The filter rule list is downloaded separately from the app, verified by signature, with a bundled copy as fallback.

## Fixed since 1.66
What changed, in plain terms:
- The filter no longer dies on the search page: m.youtube.com enforces Trusted Types, and the script's `innerHTML` write threw before the rest of the filtering ran. Nodes are now built with createElementNS/setAttribute, and a failing sweep is caught and logged instead of stopping silently. (1.58)
- Keywords match the channel name on channel pages, where the card's own title is the channel name.
- Search ad cards are judged by the keyword rules instead of being left alone.
- The mobile watch page's sidebar column (`ytm-single-column-watch-next-results-renderer`) is hidden by the sidebar toggle again.
- The Up next panel outside the end screen is hidden with the end-screen toggle.
- The setup wizard no longer gets stuck on the VPN step: a refused VPN prompt shows a clear line and a way forward.
- The skip flag survives closing the app, so a skipped certificate step stays skipped.
- A blocked Short is hidden 2.5 s before the skip instead of showing for a moment.
- A Short that should be blocked because of its channel is now skipped. The channel name reaches the reel about 150 ms after the title, so the reel's channel is read three ways (the anchor text, aria-label or title, the handle in the href) and a reel that has a title but no channel name yet is held up to 300 ms. After the fix 0 of 9 samples stayed on screen, skipped after 464 ms, and a Short from an allowed channel is not hidden. (`tools/shorts-skip-test.js`)
- A channel page whose videos are all filtered out can scroll and keeps loading. A channel page lists its videos with the home feed's card markup but has no continuation sentinel in the DOM, so the fill loop never placed its spacer: the page stayed blank at scrollRange 0 and YouTube never sent the next batch (808 of 808 cards hidden on /@MrBeast/videos). The sentinel guard now skips only channel pages (/@handle, /c/, /channel/, /user/), and the app draws no text of its own there. After the fix the same page had the spacer on, scrollRange 458 and a document height of 1373 px, and the feed went from 570 to 808 cards. Search and home are unchanged: a search for music drew 301 to 324 cards per run, 0 missed, 0 unjudged, 0 flashes. (measured on the real page in Chromium 154 at m.youtube.com; pinned by `tools/channel-page-fill-test.js`)
- Scroll work fell 93-95% on the measured pages, so long lists stay smooth.
- The JSON filter is faster: 10.07 ms to 3.26 ms at p95 on a 202 KB youtubei response, and the output is byte-identical (144/144).
- Every Shorts surface the filter finds is hidden: 251 surfaces on 32 of the 62 captured pages, none left visible, and 39 lockups on the channel Shorts page. (`tools/shorts-sweep-test.js`)
- Every end-screen and end-card element is hidden: 111 end-screen elements and 28 end-card elements across the 62 captures, none left visible, and the toggle off restores them. (`tools/endscreen-sweep-test.js`)
- The shelf and ad rules cover their whole scope: 107 elements in scope on 21 of the 62 captured pages, 102 hidden by the rule and 4 already hidden by YouTube, 0 matched outside the scope. (`tools/inapt-sweep-test.js`)
- Startup cost measured on the rig: 69-94 ms from process start to the first frame, and 154-241 ms for ActivityTaskManager Displayed, with Filters.init taking 5-10 ms. These are measurements recorded in the comment of `app/src/test/java/com/ytfocus/app/ui/StartupMainThreadPinTest.kt`; that test pins the shape of the startup path, not a timing, so no automated check holds these numbers.
- A reboot or an app update brings the filter back when the user left it on, not only while the watchdog is armed: the gate reads a synchronous flag that only Start and Stop change.
- The rebuild debounce counts on the monotonic clock and is clamped to 60 s, so a system clock set back can no longer stop the tunnel rebuild.
- The CA pause ends by itself within 10 s once the store holds the CA.

## Earlier changes carried in this build
- Home shows a note when no video cards were found on several pages ("YouTube may have changed its layout: no video cards found on several pages. Some may stay unfiltered.").
- If the app cannot make a certificate for a site, that page loads without filtering instead of failing.
- After 3 failed TLS handshakes in 5 minutes for one host, the filter lets that host through unfiltered for 5 minutes (then 10, 20, 40 and 60 minutes while the failures continue), and Home shows "Not trusted by the browser. Tap to fix."
- The "Block connections without VPN" case: after 3 failed restarts the app posts a notification that opens VPN settings.
- Home's Status page counts pages shown without filtering and JSON answers where filtering was skipped.
- The content-security-policy header is removed only on YouTube HTML the app injects code into.
- DNS: the browser's lookups go to 8.8.8.8, then 1.1.1.1, then the network's own servers. IPv6 lookups for YouTube names get "no address", so YouTube loads over IPv4. Offline filter-list fetch backs off 1 h. Plain relay has a 30 s read timeout. Tunnel cap 128. The Stop button sends its command in a way Android accepts. The relay never forwards its own proxy token (the X-YTF-Auth header) to a site.

## After a reboot
When Android keeps the VPN consent, the app turns the filter back on by itself after a restart. Some phone makers clear the VPN permission on reboot: the app then posts "Android reset the VPN permission. Tap to turn the filter back on." and one tap turns it back on. This is how the platform behaves, not an app fault.

## Not verified on a real phone (A1 to A9)
Everything in this build was tried on an Android 14 emulator (redroid) with Cromite 153 and with automated tests. **None of the items below has been checked on a physical phone.** Treat each as "not verified" until there is a result.

| # | Not verified on a real phone |
|---|---|
| A1 | Certificate install through Android Settings, including the Honor / MagicOS path, and stock Chrome accepting the certificate |
| A2 | Filtering in stock Chrome on a real device (the emulator used Cromite) |
| A3 | Android 15 and newer: the VPN foreground service starts, and the filter restarts after a reboot |
| A4 | Battery use and Doze overnight with the filter on |
| A5 | Signed-in home feed, Shorts player and watch-page blocking (the emulator is signed out and gets a YouTube bot check) |
| A6 | Always-on VPN and "Block connections without VPN": whether the system restarts the filter after the app is killed (TESTING.md expects the service back within 90 s, an allowance over the 60 s restart timer (the tick while "Block connections without VPN" is on), not a guarantee; not checked) |
| A7 | Updating over an older build keeps keywords, topics and the certificate (only checked from v13 to v16 on the emulator, see docs/TESTED-LOG.md) |
| A8 | Stock Chrome driven on the emulator: only Cromite was used, so Chrome's own behavior on the same pages is unmeasured |
| A9 | hideChat and hideNotifications: no signed-in page with a live chat or the notification button was captured, so both toggles are unverified |

## Known limits
- Only the browsers you turn on are filtered, and the YouTube app never is. If none of them is installed, or all of them are turned off, the filter does not start and Home shows "No browser YTFocus can filter is installed, or none of them is turned on. The filter did not start." with a "Get Chrome" button.
- While the filter is on, the browser's DNS lookups go to the app, which forwards them in plain, unencrypted DNS (UDP and TCP) to 8.8.8.8, then 1.1.1.1, for every site, not only YouTube; if both fail, the app uses the network's resolvers. The server that answered last is tried first on the next lookup. IPv6 lookups for YouTube names are answered "no address" (NODATA), so YouTube loads over IPv4. This has not been measured on a physical phone with IPv6.
- The bundled filter list in this build is version 17. A downloaded list is accepted only with a valid ECDSA P-256 signature over its exact bytes, and a cached copy is re-checked on every start; the bundled copy is not signature-checked, because it ships inside the signed APK. The list published on StarryuB/ytfocus-filters is still version 3 (checked 2026-12-17), so the republish to 17 planned with this release has not happened on that repo. The app uses a downloaded list only when its version is higher than the bundled one, so v3 does not replace it. If a published list is unsigned, the phone ignores it and keeps the bundled list: filtering still works, only the published update is affected.
- The certificate's private key is a file in the app's private storage, not in the Android Keystore. The certificate is limited to youtube.com by a Name Constraints extension (checked with OpenSSL on 2026-12-04, see docs/TESTED-LOG.md; the command output is not stored in the repo and the check has not been re-run). Known and accepted.
- No PIN: the Stop button turns the filter off with one tap. A child holding the phone can turn the filter off, remove the certificate, or use another browser.
- The app keeps an exact alarm to restart itself: every 5 minutes while the filter runs, every 60 seconds when it is down or "Block connections without VPN" is on; Google Play restricts this alarm type. This build is for sideloading, not for Google Play.
- Restricted battery: if Android's battery use for YTFocus is set to Restricted, the system can stop the filter and block the watchdog's restart; Home shows "Battery limit may stop the filter." with an action to allow unrestricted battery use.
- Data Saver may block the app's connections when YTFocus is not whitelisted; Home shows "Data Saver may block YTFocus." with an action to allow unrestricted data.
- Work profile: the filter covers only the profile it is installed in; apps in a work profile are not filtered by a personal-profile install (Android runs one VPN per profile).
- Pages that YouTube returns with an unsupported compression, a damaged body, over the size limit (6 MiB for HTML, 4 MiB for JSON), a used-up memory budget, or page data the filter cannot change load without filtering. Home's "Status" page counts them: "Pages shown without filtering: N" for whole pages, "Filtering skipped: N response(s)" for JSON answers.
- QUIC to YouTube addresses is blocked (for 24 hours per address) so the browser falls back to TCP, which the filter can see; other sites' UDP is still forwarded. Covered by automated tests only, not measured on a phone.
- Content-Security-Policy: the proxy removes this header only on YouTube HTML it injects code into, not on other responses. This is scoped removal, not a nonce.
- The 29 toggles are tested only with jsdom and JVM tests. Every toggle with a CSS rule is checked from its flag to its class to display:none (tools/toggle-effect-test.js), on an element built by hand, so that check does not show that YouTube still ships the element. One toggle has no test naming its class (Notifications), by the grep behind the toggle-status table; that is not proof that no test covers it. Annotations gained a sweep on 2026-12-14 (tools/watchmeta-sweep-test.js). "More from YouTube" exists only on the desktop site and is not verified. The "Unrelated results" toggle is on by default; the separate search-shelves toggle (hideInaptShelves) is off by default. See docs/toggle-status.md.
- Dark theme: not checked with screenshots on this version. The last dark-theme screenshots are from app 1.16.
- If the certificate is removed or the app's data is cleared, YouTube shows a certificate error until the certificate is installed again (see the install steps in README). After 3 failed TLS handshakes in 5 minutes for one host the filter lets that host through unfiltered for 5 minutes (then 10, 20, 40 and 60 minutes while the failures continue) and Home shows "Not trusted by the browser. Tap to fix."
- Uninstalling the app does not remove the certificate it installed. The YTFocus CA stays in the list of user certificates (Settings > Security > Encryption and credentials > User certificates) after the app is gone: measured on the rig, 1 certificate before the uninstall and 1 after it, the list unchanged. Delete it there by hand if you do not want it to stay.

## Install
See README. Summary: install the APK, open the app, install the certificate from Settings, accept the VPN dialog, set battery use to Unrestricted, turn off Secure DNS in the browser. Samsung Galaxy: if Android blocks installing the APK, turn off Auto Blocker (Settings > Security and privacy > Auto Blocker) and install again (from Samsung's support pages; not tested on a Samsung phone).

After the certificate is installed, close the browser completely and open it again before you test: the browser reads the trusted certificates when it starts, so the first page opened right after the install loads without filtering (the page carries no `ytf-css`) and the same page is filtered after the reopen. Measured on Cromite with m.youtube.com/results?search_query=french: css 0 the first time, css 1 after the reopen. This is how the browser behaves, not a fault in the app.
