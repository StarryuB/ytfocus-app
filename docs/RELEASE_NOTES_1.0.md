# YTFocus 1.0 release notes (DRAFT)

Fields marked TBD are filled in from the release build. Do not publish while any TBD remains.

Build: version TBD, commit TBD, APK sha256 TBD, built and signed by TBD, date TBD.
Stability: 48-hour emulator run TBD (start and end time, crashes, unplanned restarts, open P1 bugs). Automated test results for this build (JVM and node counts): TBD. These are emulator results, not physical-phone results (see below).

## Features
Filters youtube.com in Chrome (stable, Beta, Dev, Canary) and Cromite on Android: 29 toggles that hide page elements, blocking by keyword on video titles and channel names (case- and Vietnamese-diacritic-insensitive), and Topics (Show only / Hide; channel entries match whole words in the channel name, so "TED" also hides "TED-Ed"). English and Vietnamese interface, light and dark. The filter rule list is downloaded separately from the app, verified by signature, with a bundled copy as fallback.

## Changes in this release candidate
What changed, in plain terms:
- Home shows a note when no video cards were found on several pages ("YouTube may have changed its layout: no video cards found on several pages. Some may stay unfiltered.").
- If the app cannot make a certificate for a site, that page loads without filtering instead of failing.
- After 3 failed TLS handshakes in 5 minutes for one host, the filter lets that host through unfiltered for 5 minutes (then 10, 20, 40 and 60 minutes while the failures continue), and Home shows "Not trusted by the browser. Tap to fix."
- The "Block connections without VPN" case: after 3 failed restarts the app posts a notification that opens VPN settings.
- Home's Status page counts pages shown without filtering and JSON answers where filtering was skipped.
- The content-security-policy header is removed only on YouTube HTML the app injects code into.
- DNS: the browser's lookups go to 8.8.8.8, then 1.1.1.1, then the network's own servers. IPv6 lookups for YouTube names get "no address", so YouTube loads over IPv4. Offline filter-list fetch backs off 1 h. Plain relay has a 30 s read timeout. Tunnel cap 128. The Stop button sends its command in a way Android accepts. The relay never forwards its own proxy token (the X-YTF-Auth header) to a site.

## Not verified on a real phone (A1 to A7)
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

## Known limits
- Only Chrome (stable, Beta, Dev, Canary) and Cromite are filtered. The YouTube app is not. If none of these browsers is installed, the filter does not start and Home shows "Neither Chrome (stable, Beta, Dev, Canary) nor Cromite is installed. The filter did not start." with a "Get Chrome" button.
- While the filter is on, the browser's DNS lookups go to the app, which forwards them in plain, unencrypted DNS (UDP and TCP) to 8.8.8.8, then 1.1.1.1, for every site, not only YouTube; if both fail, the app uses the network's resolvers. The server that answered last is tried first on the next lookup. IPv6 lookups for YouTube names are answered "no address" (NODATA), so YouTube loads over IPv4. This has not been measured on a physical phone with IPv6.
- The bundled filter list in this build is version 15. A downloaded list is accepted only with a valid ECDSA P-256 signature over its exact bytes, and a cached copy is re-checked on every start; the bundled copy is not signature-checked, because it ships inside the signed APK. The published list is currently v3 (signed, 2026-12-05); the bundled v15 is not published yet. The app uses a downloaded list only when its version is higher than the bundled one, so v3 does not replace it. If a published list is unsigned, the phone ignores it and keeps the bundled list: filtering still works, only the published update is affected.
- The certificate's private key is a file in the app's private storage, not in the Android Keystore. The certificate is limited to youtube.com by a Name Constraints extension (checked with OpenSSL on 2026-12-04, see docs/TESTED-LOG.md; the command output is not stored in the repo and the check has not been re-run). Known and accepted.
- No PIN: the Stop button turns the filter off with one tap. A child holding the phone can turn the filter off, remove the certificate, or use another browser.
- The app keeps an exact alarm to restart itself: every 5 minutes while the filter runs, every 60 seconds when it is down or "Block connections without VPN" is on; Google Play restricts this alarm type. This build is for sideloading, not for Google Play.
- Restricted battery: if Android's battery use for YTFocus is set to Restricted, the system can stop the filter and block the watchdog's restart; Home shows "Battery limit may stop the filter." with an action to allow unrestricted battery use.
- Data Saver may block the app's connections when YTFocus is not whitelisted; Home shows "Data Saver may block YTFocus." with an action to allow unrestricted data.
- Work profile: the filter covers only the profile it is installed in; apps in a work profile are not filtered by a personal-profile install (Android runs one VPN per profile).
- Pages that YouTube returns with an unsupported compression, a damaged body, over the size limit (6 MiB for HTML, 4 MiB for JSON), a used-up memory budget, or page data the filter cannot change load without filtering. Home's "Status" page counts them: "Pages shown without filtering: N" for whole pages, "Filtering skipped: N response(s)" for JSON answers.
- QUIC to YouTube addresses is blocked (for 24 hours per address) so the browser falls back to TCP, which the filter can see; other sites' UDP is still forwarded. Covered by automated tests only, not measured on a phone.
- Content-Security-Policy: the proxy removes this header only on YouTube HTML it injects code into, not on other responses. This is scoped removal, not a nonce.
- The 29 toggles are tested only with jsdom and JVM tests. Every toggle with a CSS rule is checked from its flag to its class to display:none (tools/toggle-effect-test.js), on an element built by hand, so that check does not show that YouTube still ships the element. Four toggles have no test naming their class (Shorts, Notifications, Explore, Annotations), by the grep behind the toggle-status table; that is not proof that no test covers them. "More from YouTube" exists only on the desktop site and is not verified. The "Unrelated results" toggle is on by default; the separate search-shelves toggle (hideInaptShelves) is off by default. See docs/toggle-status.md.
- Dark theme: not checked with screenshots on this version. The last dark-theme screenshots are from app 1.16.
- If the certificate is removed or the app's data is cleared, YouTube shows a certificate error until the certificate is installed again (see the install steps in README). After 3 failed TLS handshakes in 5 minutes for one host the filter lets that host through unfiltered for 5 minutes (then 10, 20, 40 and 60 minutes while the failures continue) and Home shows "Not trusted by the browser. Tap to fix."

## Install
See README. Summary: install the APK, open the app, install the certificate from Settings, accept the VPN dialog, set battery use to Unrestricted, turn off Secure DNS in the browser. Samsung Galaxy: if Android blocks installing the APK, turn off Auto Blocker (Settings > Security and privacy > Auto Blocker) and install again (from Samsung's support pages; not tested on a Samsung phone).
