# YTFocus

Free (MIT) Android app that filters youtube.com in your phone's browser. It hides parts of the page (Shorts, home feed, recommendations, comments and more) and removes videos whose title or channel matches words you choose.

| ![Home, dark](screenshots/dark-home-en.jpg) | ![Topics, dark](screenshots/dark-topics-en.jpg) |
|---|---|

Screenshots: Android 14 emulator, font scale 1.3. Not a real phone. They were taken before the Hex-matching dark palette and the Status page and have not been retaken yet. Some labels in them are older than the current strings (the certificate row and three toggle names).

## What it does

- **Hide page elements**: 30 toggles, 22 on by default, in 5 sections. Home and search: Hide Shorts; Hide home feed; Hide unrelated results; Hide search shelves; Hide Explore and Trending; Hide More from YouTube; Hide Subscriptions page; Open Subscriptions as Home. Watch page: Hide video sidebar; Hide recommended videos; Hide end screen; Hide end cards; Hide Mixes; Hide playlists; Hide video info; Hide like and share buttons; Hide channel and Subscribe; Hide video description; Disable autoplay; Disable annotations. Comments and chat: Hide comments; Hide comment profile photos; Filter keywords in comments; Hide live chat. Merch and promos: Hide merch, tickets, offers; Hide fundraisers. App: Hide top bar; Hide notifications; Show-only on channel pages.
- **Block by keyword**: a video card disappears when its title or channel name matches. Case is ignored. An accented keyword matches its own accents only (`má` does not match `ma`), and the two spellings of one word with the tone on either vowel still match (`hoà` = `hòa`); a keyword without accents matches every accent variant.
- **Only these channels**: a channel whitelist, off by default. With it on, a video card whose channel is not on the list is hidden and the rest stay; it runs beside the keyword and topic rules, never instead of them, so a keyword hit still hides a whitelisted channel. One channel name per line; case, runs of spaces and the suffixes YouTube adds (" - Topic", "VEVO") are ignored. A card whose channel cannot be read is left alone, and turning it off brings back exactly the page you had before. Home > Only these channels.
- **Topics**: a topic is a list of keywords and channels with a mode. *Hide* removes matching videos. *Show only* keeps matching videos and hides the rest. Presets: Programming and Study (Show only), Games and Drama and clickbait (Hide). You can edit and add topics under Home > Topics.
- Light and dark theme.

## Quick questions

- **Does the app read my passwords?** Only youtube.com pages are decrypted. Every other page in Chrome or Cromite, banks included, goes through as an encrypted tunnel: the app sees the site name and how much data, not the content. On youtube.com the app handles the page traffic on your own phone, and that includes your YouTube cookies if you are signed in. It does not save them, does not write them to the log and does not send them anywhere. The YouTube app is not filtered, only YouTube opened in Chrome or Cromite.
- **How do I turn it off?** Open YTFocus and tap "Turn filter off" on Home, or tap "Stop" in the "YTFocus is filtering YouTube" notification. The VPN stops. If you turned on "Block connections without VPN" in Android, the phone has no network until you turn the filter on again or turn that block off.
- **How do I know it is working?** Home says "Filter is on". After you open YouTube in Chrome or Cromite it also says how many pages were filtered and how long ago the last one was.
- **Which sites can the certificate be used for?** The certificate is made to be valid only for youtube.com and its subdomains (a rule written into the certificate itself), not for a bank or any other site. Its private key stays in the app's own private storage and is not backed up.

## Install

1. Install the release APK (needs Android 11 or newer) and open YTFocus. If Android asks, allow installs from the app you opened the APK with. The setup wizard has four steps: allow notifications, install the certificate, turn on the filter, keep it running.
   - Samsung Galaxy: if Android blocks installing the APK, turn off Auto Blocker (Settings > Security and privacy > Auto Blocker), then install again. This comes from Samsung's support pages; not tested on a Samsung phone.
2. **Certificate.** YTFocus makes its own certificate on your phone the first time it runs and saves `YTFocus-CA-<hash>.pem` to Downloads. A certificate is a small file that tells your browser to trust YTFocus for youtube.com; without it the browser refuses the pages YTFocus filters. Android requires you to install it yourself, once (Home > Certificate > Install certificate in settings opens Android's Security settings on Android 11 and later, and the installer on Android 10 and earlier):
   - Android 13 and newer: Settings > Security & privacy > More security settings > Encryption & credentials > Install a certificate > CA certificate > Install anyway > `YTFocus-CA-<hash>.pem` (the app's own button opens More security settings directly where the build has that page). Android 11 and 12: Encryption & credentials > Install a certificate > CA certificate > Install anyway > `YTFocus-CA-<hash>.pem`.
   - Honor / MagicOS (steps from the in-app text, not tested on an Honor phone): Settings > Security > More settings > Encryption and credentials > Install from storage > CA certificate, then `YTFocus-CA-<hash>.pem`.
   - If "Install a certificate" is missing or grayed out, an administrator of this device (work or school) may have blocked it. Ask them.
   - Cromite ignores user certificates unless its "allow-user-certificates" setting is on (chrome://flags, search "user certificate"). Turn it on and restart Cromite. Still failing? Turn off "Use secure DNS" in Privacy and security.
   - If Android asks for a screen lock, set one first. If you do not see "CA certificate", pick the CA / Certificate authority type.
   - You can pick Skip for now and install the certificate later from Home > Certificate, which opens Android's Settings; until it is installed YouTube is not filtered.
   - The certificate is limited to youtube.com and its subdomains. This limit (Name Constraints) is built into the certificate; it was checked with OpenSSL on 2026-12-04, the output is not stored and the check has not been re-run. Other sites are not decrypted.
3. **VPN.** Turn the filter on and accept Android's one-time VPN prompt. The VPN is local only: it sends the browser's traffic to a small filter inside the app (a local proxy). Then open YouTube in Chrome or Cromite.
4. **Battery.** Set the app's battery use to Unrestricted so Android does not stop it. The button opens the app's info page: choose Battery (App battery usage on Android 14 and later), then Unrestricted. If that page does not open, it opens the Battery optimization list, where the choice is Not optimized. On some phones (Honor, Xiaomi and others) the maker adds a second setting, often called Autostart, App launch or Protected apps. If the filter keeps stopping, allow YTFocus there too (not checked on an Honor or Xiaomi phone). If it is killed anyway, a watchdog (a timer inside the app) restarts it: if the filter was running, the restart comes at the watchdog's next check, up to 5 minutes later (up to 1 minute with "Block connections without VPN" on). When the filter stops by itself or you swipe the app away, it restarts within a few seconds; if that keeps failing, the gaps grow from 1 to 2, 4, 8 and then 10 minutes (with "Block connections without VPN" on, it tries every minute). After a reboot or an app update the filter starts again about 20 seconds later if it was on. Alerts and notices come in the "YTFocus alerts" and "YTFocus notices" channels: "YTFocus filter stopped" when the VPN stops by itself, "Auto-restart is off" when the restart timer cannot be set, "Turn YTFocus back on" when Android has reset the VPN permission, "Network is blocked" when the filter cannot start and Android blocks connections without VPN, "No supported browser" when neither Chrome nor Cromite is installed, and "No IPv4 on this network" when the network has only IPv6, and "Filter needs the certificate" when a new certificate replaced the old one and the browser does not trust it yet. Tap an alert to open the app; "Network is blocked" opens VPN settings instead.
5. **Secure DNS.** Secure DNS is the browser's own encrypted name lookup, and it skips the filter. Turn it off in the browser (Chrome / Cromite: Settings > Privacy and security > Use secure DNS), and set system Private DNS to Off or Automatic. Otherwise pages can fail with `ERR_NAME_NOT_RESOLVED`.

To remove: turn the filter off, delete "YTFocus CA" under Encryption & credentials > User credentials, then uninstall the app. Android keeps an installed certificate until you delete it, so do not skip that step. Turning the filter off stops the VPN; uninstalling removes its entry.

## Using it

**Hide page elements**: Home > Hide page elements. Each toggle applies right away and is remembered.

**Status**: Home shows up to two notes, and only for what needs attention. Notes that stop the filter come first: certificate missing, the browser does not trust the certificate, the internet is blocked while the filter is off, and a certificate that has expired (it moves up from the group below). Then notes about things that may degrade it, in this order: no YouTube page filtered yet, YouTube may have changed its layout, certificate expiring or expired, battery limit, Data Saver, Private DNS uses a hostname, notifications off (tapping it opens the notification settings), Wi-Fi proxy detected, the filter list could not be updated (a rejected download, or no successful refresh for 14 days; tap to retry). If more do not fit, a Status row with a count ("N more") opens the Status page. It lists all of them, then the plain facts: connections that used ECH (an encryption that hides the site name) and were not filtered, pages filtered, pages shown without filtering, Secure DNS blocked, filtering skipped. The page refreshes every 5 seconds while the filter runs. The Certificate page shows its state and the expiry date. The Background limits row on Home shows whether a battery limit or Data Saver may stop the filter.

**Reset filter list**: Home > Language > Reset filter list deletes the downloaded filter list and goes back to the list bundled in the app. That list stays until the next list check (opening the app checks at once), and a newer published list is downloaded again. Undo shows for 5 seconds, only if there was a downloaded list to delete.

**Keyboard**: with a hardware keyboard, Tab and Shift+Tab move between text boxes, Space presses the focused row, button or switch, and Esc first leaves a text box, then goes Back.

**Block by keyword**: Home > Block by keyword. One rule per line.

| Line | Matches |
|---|---|
| `minecraft` | titles or channel names that contain it |
| `=game` | the whole word "game" only, not "gamer" |
| `^top 10` | titles or channel names that start with it |

Case is ignored, and the accent rule is one-way: an accented keyword matches its own accents only (`má` does not match `ma`, and `nhạc` does not match `nhac`), while a keyword without accents matches every accent variant (`nhac` matches `nhạc`). The two spellings of one word with the tone on either vowel still match each other (`hoà` = `hòa`). Width and style variants (full-width, circled or math-bold letters, ligatures) are folded too, đ counts as d, ß as ss, a final ς as σ, and invisible format characters are dropped. A search whose query contains a blocked word hides the results list (the page keeps its own chrome; nothing is put in place of the results). While no result card is visible the filter keeps asking YouTube for the next batch of results; it stops when a card shows, when YouTube ends the list, or after 60 seconds, and it never ends the page itself. If every result is blocked the area stays empty and YouTube sends no more, so scrolling cannot bring results back. A direct link to a blocked video shows a "Video unavailable" style page. The page follows the language of the YouTube page.

**Notes on the page**: the app writes no text of its own onto a YouTube page. A list the filter emptied simply stays empty. The one exception is a blocked video: that page shows the "Video unavailable" overlay, which is the app's own page, not YouTube's.

**Topics**: Home > Topics. Pick a preset or Add topic, enter keywords (same syntax) and channels (whole words in the channel name: "TED" also matches "TED-Ed" and "TED Talks"), choose Show only or Hide. While any Show-only topic is on, a video stays only if it matches one. Hide wins over Show only. Show-only topics apply on channel pages too; turn off "Show-only on channel pages" to exempt them there. Delete topic removes the topic at once and shows Undo for 5 seconds (longer if the Android accessibility timeout is set longer).

**Where Show-only topics do not apply**: on your own Library, History and playlists (any playlist page, also one you opened from a channel), and on channel pages while the toggle above is off. This holds while you scroll too: loading more of a Library or History page, or more of a channel page, follows the page you scroll. A search, or the list next to a video, started from a channel or Library page is a new page and is filtered as usual. Hide topics, keywords, Shorts and the other toggles are never skipped.

**Presets**: the built-in presets split gaming by one rule: making or programming games is **Programming**, playing or watching them is **Games**. The Games preset excludes game-dev words (dev, devlog, engine, unity, unreal, godot, code, coding, programming, python, "lam", jam, tutorial and more), so with Show-only Programming and Hide Games both on, a game-dev title still shows. Hide is checked before Show only. A bare "Blender" does not match Programming; add it as your own keyword if you want it (the preset only has "geometry nodes" for Blender work, and "blueprint" is there for Unreal).

In a topic's keyword list you can add an exclusion after a space:

| Line | Meaning |
|---|---|
| `=game !nba` | whole word "game", unless the title contains "nba" |
| `game !=nba` | "game", unless "nba" appears as a whole word |

## When something goes wrong

Each line is a message or row you see in the app, and what to tap.

1. **Pages look unfiltered.** Home says "On, nothing filtered yet" (or "Filter needs the certificate" with a "!"). Check the "Certificate" row ("No page filtered yet. Tap to check."): a "!" means it is not installed or the browser does not trust it. Tap it and install the certificate. Then open YouTube in Chrome or Cromite (other browsers are not filtered).
2. **Pages stop loading.** Home says "Private DNS uses a hostname." Set Android Private DNS to Automatic. If the filter did not start, Home shows "VPN permission denied": tap "Turn filter on" and answer OK to the Android dialog.
3. **"Filter paused for YouTube: the browser does not trust the certificate."** Tap the row and install the certificate again (Home > Certificate row, then the button "Install certificate in settings" on Android 11 and later). The Certificate page shows "Filter paused for YouTube: the browser does not trust the certificate. Tap to install again."; on Home the row says "Not trusted by the browser. Tap to fix."
4. **A warning under the button or a "Status" row.** Home shows at most two notes; the Status row lists all of them. "YouTube may have changed its layout" means some videos can stay unfiltered until the app is updated. "Notifications are off" means no alert if the filter stops. The other alerts are lost too: the VPN permission was reset, the restart timer is off, the network is blocked, no browser, and no IPv4.
5. **Certificate.** "Certificate missing. YouTube will not load. Tap to install." or "The certificate expires in N days. Then a new one is made and you need to install it again.": Home > Certificate > Install certificate in settings, then follow the steps shown. On Android 11 and later: Encryption & credentials > Install a certificate > CA certificate > Install anyway, file YTFocus-CA-....pem in Downloads. Asked for a screen lock? Set one first. If you see "Could not open the certificate installer", open Settings > Security and look for Install a certificate yourself.
6. **No internet while the filter is off.** Home > "Always-on VPN" shows "Network is blocked while the filter is off." Tap the row and turn off "Block connections without VPN" in Android VPN settings, or tap "Turn filter on".
7. **"No browser YTFocus can filter is installed, or none of them is turned on. The filter did not start."** Tap "Get Chrome" under the message and install it, or open Browsers on Home and turn on the browser you use, then tap "Turn filter on".
8. **Settings and certificate gone after an update.** An update signed with the same key should keep the settings and the certificate (not checked on a device, see the "Boot and update" section of docs/device-checks.md). If Android refused the update (different signing key) and you had to uninstall first, the settings and the certificate are deleted with the app (no backup is made). After reinstalling, install the certificate again (setup wizard or Home > Certificate row) and set the toggles again.

## Limits (what is and is not verified)

A short list of known limits: [KNOWN_LIMITS.md](KNOWN_LIMITS.md).

**Supported browsers.** Chrome (`com.android.chrome`), Chrome Beta (`com.chrome.beta`), Chrome Dev (`com.chrome.dev`), Chrome Canary (`com.chrome.canary`), Cromite (`org.cromite.cromite`), Brave (`com.brave.browser`), Edge (`com.microsoft.emmx`), Vivaldi (`com.vivaldi.browser`), Samsung Internet (`com.sec.android.app.sbrowser`), Opera (`com.opera.browser`), Firefox (`org.mozilla.firefox`), Firefox Beta (`org.mozilla.firefox_beta`) and Firefox Nightly (`org.mozilla.fenix`). The YouTube app is not filtered. Home's **Browsers** row lists the ones installed on your phone, one toggle each, and all of them start on: only the browsers you turn on are filtered, and a browser you leave off connects directly, not through the VPN. The last toggle cannot be turned off, because a filter that covers no browser would filter nothing. Firefox keeps its own certificate store, so it only trusts the YTFocus certificate after you set `security.enterprise_roots.enabled` to true in `about:config` (Firefox Beta or Nightly: the stable app has no `about:config`); the Chromium browsers read the Android store and need nothing extra. Samsung Internet is distributed through Play and the Galaxy Store, so it can only be tried on a phone that has one of them. Installing, removing, enabling or disabling a browser, or flipping one of the toggles, while the filter is on restarts the filter after about 8 seconds, or up to about a minute if the filter was rebuilt in the last minute (read from the code, not run). If none of them is installed or all are turned off, the filter does not start and Home shows "No browser YTFocus can filter is installed, or none of them is turned on. The filter did not start." with a "Get Chrome" button.

**Work profile and other profiles.** The filter covers only the user or profile YTFocus is installed in. Apps in an Android work profile, a second Android user, Private Space or a dual-app clone are not filtered, because Android runs one VPN per user or profile. This is a decided limitation; it has no device check.

**Incognito.** Incognito tabs are filtered like normal tabs: the filter works at the network level of the browser package and does not know whether a tab is incognito. Not checked on a real phone.

**Secure DNS in the browser.** DNS-over-HTTPS requests are blocked, and Home > Status counts them ("Secure DNS blocked: N"). If the browser has a custom Secure DNS provider set, turn it off or choose "Use your current service provider".

**Wi-Fi proxy.** When the Wi-Fi network or the system sets an HTTP proxy, the browser sends YouTube through that proxy and YouTube is not filtered. Home shows "Wi-Fi proxy detected: YouTube not filtered" only after the browser has tried to open a YouTube page that way: the app watches for that request and does not read the proxy setting.

**DNS.** While the filter is on, the browser's DNS lookups go to the app, which forwards them in plain, unencrypted DNS (port 53, UDP and TCP) to Google DNS (8.8.8.8), then 1.1.1.1 as a fallback, and last the DNS servers of your current network. The server that answered last is tried first on the next lookup, so that order is where lookups start, not a fixed order. This applies to all of the browser's sites, not only YouTube. Networks that block those two addresses make pages slow or fail to load. With Android Private DNS in hostname mode Home shows a note; if pages stop loading, set Private DNS to Automatic.

**Filter list.** The list bundled in this build is filters.json version 19. A downloaded list is used only with a valid ECDSA P-256 digital signature over its exact bytes, and a cached copy is checked again on every start; the bundled copy is not signature-checked, because it ships inside the signed APK. If the published list is unsigned, the phone ignores it and keeps the bundled list: filtering still works, only the published update is affected.

**Size limits.** keyword box 2000 lines x 200 characters, and no more than 256 KiB of text per box (the box is cut when saved and the warning shows; one compiled list cannot carry more); stored topics 100 topics, 2000 keywords and 2000 channels each, 200 characters per entry (longer data is cut when read, and an edit of the topic list writes the cut version back). Each compiled list sent to the page (keywords including Hide topics, hide channels, show keywords, show channels) is capped at 20,000 lines and 256 KiB of text; extra lines are dropped. Filters beyond 200 JSON levels are left unfiltered. When the stored topic list cannot be read, "Add topic" and the presets do nothing (no message; the unreadable list is left untouched rather than overwritten). At 100 topics the Add and Presets rows are hidden (a 101st topic is refused, not written), and Undo is not offered while the list is full.

**Connection limits.** The relay handles at most 128 blind tunnels (non-YouTube sites) and 64 filtered YouTube sessions at once, with a pool of at most 256 handler threads; one more connection is closed instead of starting a thread. DNS lookups use 8 worker threads and a queue of 32; a lookup that waited more than 5 seconds is dropped (the browser has retried by then). A page being filtered is counted against a shared memory budget (8 times its size for HTML, 12 times for JSON); a chunked answer over 16 MiB loads without filtering. A request the relay cannot frame (two Content-Length lines that disagree, or one that is signed or not a number; a request line that is not HTTP/1.x) is answered with 400 and the connection is closed. A write that makes no progress ends its connection (read from the code, not run): 120 seconds toward the browser in a filtered session, 60 seconds toward YouTube for a request, 300 seconds in a blind tunnel and in the filter's own TCP flows, 30 seconds for a plain HTTP answer. A filtered-session answer that is passed on unchanged (a script, a style sheet, an image) is cut after 120 seconds in total, however slowly it arrives (read from the code, not run). The reason a connection or tunnel ended is written only to the debug log of a debug build; it is not shown in the app.

**Certificate key.** The certificate's private key is stored as an ordinary file in the app's private storage (`files/ca/key.der`). It is not in the Android Keystore, because the app must sign a new certificate for each host. Backups are off (`allowBackup="false"`), so reading the key needs a rooted phone or another way into the app's storage. The certificate is limited to youtube.com and its subdomains by a critical Name Constraints extension (checked with OpenSSL on 2026-12-04, see docs/TESTED-LOG.md; the command output is not stored in the repo and the check has not been re-run), which limits what a stolen key could be used for. This is a known, accepted risk.

**Pages that load without the filter.** If a YouTube page cannot be rewritten (an unsupported compression such as br or zstd, a damaged body, an HTML page over 6 MiB or a JSON answer over 4 MiB, a used-up memory budget, or page data the filter cannot change) it loads unchanged, and the log says so. gzip, deflate (zlib or raw) and uncompressed pages are all rewritten, and a body that carries a compression label but was never compressed is rewritten too. Home's "Status" page counts the ones that were not: "Pages shown without filtering: N" for whole pages, "Filtering skipped: N response(s)" for the JSON answers YouTube sends while you browse. Only navigations are counted (a request that declares Sec-Fetch-Dest: document), not sub-requests. This should be rare, since the proxy asks YouTube for gzip or uncompressed pages.

**Dark theme.** Not checked on the current version. The last dark-theme screenshots are from an older version, and no screenshot log covers the translated screens at font scales 1.3 and 2.0. The setup wizard was walked through in both languages on the emulator. Layout tests for these screens exist in the code (ScreensFs2*Test) but have not been run yet.

**Restricted battery.** If you set Android's battery use for YTFocus to Restricted, the system can stop the filter and block the watchdog's restart. Home shows a note with an action to allow unrestricted battery use.

**Data Saver.** When Data Saver is on and YTFocus is not whitelisted, it may block the app's connections. Home shows a note with an action that opens the app's data page. On Pixel, turn on "Unrestricted data usage" ("Unrestricted mobile data usage" on Android 15). On Samsung, allow YTFocus under "Allowed to use data while Data saver is on" (or "Allow app while Data saver on" on the app's Mobile data page). Names from Android and Samsung pages, not tested on a phone.

**DoH.** The relay answers well-known DNS-over-HTTPS host names with NXDOMAIN (name does not exist) and resets TCP 443 to well-known DoH addresses, so the browser keeps using the app's plain DNS. A strict Private DNS host is exempt. Not verified on device.

**Force-stop.** After the system force-stops the app, opening it once re-arms the watchdog. Not verified on device.

**Block connections without VPN.** If that Android setting is on (Settings > Network > VPN > YTFocus) and the filter cannot start, the phone has no network until the block is turned off there. After 3 failed restarts YTFocus posts a notification that opens VPN settings (separate from the "no alarm" notice). If the app was force-stopped, open VPN settings yourself.

**Not verified on a real phone.** Everything was tested on an Android 14 emulator (redroid) with Cromite 153, and with JVM and jsdom tests. None of it has been checked on a physical phone:

- the manual certificate install through Settings, including the Honor / MagicOS steps;
- stock Chrome with the user-installed certificate (Cromite and Chrome can differ);
- battery use, Doze (Android's deep-sleep battery mode), and Android 15 and newer;
- Always-on VPN restarting the filter after a kill;
- updating over an earlier build keeping keywords, topics and the certificate (checked from v13 to v16 on the emulator only);
- QUIC refused for YouTube addresses and for addresses the browser never resolved for another site, with other UDP forwarded (JVM tests only);
- the signed-in home feed, the Shorts player and the watch-page blocks (the emulator is signed out and YouTube shows it a bot check).

### Known limits

Read from the code, not checked on a device unless said so.

- Only the browsers you turn on are filtered, and the YouTube app never is. Brave, Edge, Vivaldi, Samsung Internet, Opera and Firefox are in the picker but were only run on the x86_64 rig for the ones listed under what is not verified below.
- A page is filtered only if YouTube's markup still matches the selectors. When YouTube changes its layout, some videos can stay visible until the app is updated. Home notes it when many pages show no video cards.
- A results page whose cards are all blocked stays empty: YouTube asks for no more results while nothing on the page is visible, so the filter cannot make it load more. Measured on the rig on 2026-12-13 with the current build, and again with a test build that kept the cards in the page and hid them only on screen: no request for more results in 60 seconds either way. The filter keeps pulling for up to 60 seconds and then stops; while it pulls, the page does not move.
- The page script watches added nodes, text changes and changes of `aria-label`, `title`, `href` and `class`. It does not keep old values (no old-value records), and other attribute changes are not watched.
- The page script removes its own `<script>` tag as soon as it starts, so the keywords are not left in the page. This is covered by a jsdom test only, not by a real browser.
- Only youtube.com and its subdomains are filtered. youtube-nocookie.com, embedded videos on other sites, googlevideo.com and ytimg.com are not decrypted or filtered.
- Which flow is filtered is decided by the name in the TLS handshake (SNI) alone. A client that sends another SNI, uses ECH (an encrypted form of that name) or hides the name by domain fronting is not filtered. Chrome can use ECH (on by default since Chrome 117), so the filter removes the ECH keys from DNS answers and the browser normally has none to use.
- With Private DNS in strict mode (a hostname), Android resolves names without the app, so the app cannot remove the ECH keys from DNS answers and ECH can still be used. Home counts such connections in Status ("N connection(s) used ECH and were not filtered.").
- UDP routing (QUIC, a UDP-based web protocol) treats the names youtube.com, googlevideo.com, ytimg.com, ggpht.com, youtube-nocookie.com and youtu.be as YouTube. An app that serves YouTube from any other host is not recognized there.
- A TLS connection whose SNI is an IP address instead of a name is not matched as YouTube and is not filtered.
- UDP 443 (QUIC, HTTP/3) is refused so the browser falls back to TCP when the address is a YouTube address, or when the browser never resolved it for another site (it could be YouTube). Other UDP is forwarded, including QUIC or DNS-over-HTTPS over HTTP/3 to addresses the browser resolved for other sites, so those are not blocked. A YouTube address is refused on UDP ports other than 443 as well.
- At most 64 UDP flows are tracked at once. When the table is full, the least recently used flow is dropped. One app (source port) holds at most 16; its own oldest go first.
- IPv6 is routed into the filter only to be refused at once, so the browser uses IPv4. This is on when the network has IPv4.
- A 101st topic is refused: Add topic and the presets do nothing once the list is full, with no message.
- A channel entry always matches whole words in the channel name. A leading `^` or `=` is dropped, so `^` does not mean "starts with" there. `TED` matches "TED-Ed" but not "TEDx". `@handle` matches only if the channel text on the card contains `@handle`, not the display name.
- If the settings store fails while the filter runs, the filter keeps the last good settings and retries, pausing 250 ms and doubling up to 30 s. Settings that cannot be read when the service starts use the defaults.
- Casting to a TV or Chromecast can fail to find the device while the filter runs (local-network discovery is blocked); linking with a TV code still works.

See [TESTING.md](../TESTING.md) for each result and its date.

## Privacy

What the app sends out, read from the code. There is no account, no analytics, no ads and no crash reporting.

- **Filter list update.** Each time you open the app, and otherwise at most once every 24 hours (1 hour after a failed try), the app checks for a new list and downloads `filters.json` and its signature from raw.githubusercontent.com or cdn.jsdelivr.net (repository StarryuB/ytfocus-filters). If both fail or are rejected, it asks api.github.com for the latest commit and tries a pinned cdn.jsdelivr.net URL. The requests carry no keywords, settings or ids from the app. The servers still see your IP address and the standard headers Android adds; no User-Agent is set in the code, so Android's default applies (it can include the device model and Android version; not checked on a device).
- **DNS.** Lookups go to 8.8.8.8 and 1.1.1.1, then to your network's own DNS servers (see Limits). They are not encrypted.
- **Browser traffic.** It passes through the proxy inside the app and goes on to the site the browser asked for. The app does not keep it or send it anywhere else.
- **Your settings, keywords and topics** stay in the app's private storage on the phone. The app uploads none of them. If the settings file is damaged, the app starts again from defaults and keeps up to 3 copies of the damaged file in the same private storage; they can hold your keywords. The app also keeps one copy of the last settings file that could be read (`ytfocus_prefs.bak`, renewed each time the app opens) and restores it when the file is damaged; it can hold your keywords too. One exception inside the browser: your toggles, keywords and topics are written into every youtube.com page the filter handles, in a script that erases itself as soon as it starts. Other scripts on that page, YouTube's own included, run in the same page and might read them before that, or by loading another YouTube page and reading its text. This was not tested in a real browser.
- **What a YouTube page can tell.** A YouTube page can detect that YTFocus is running and see which toggles are on. After the filter has run it cannot read your keywords or channels from the page. It can read how many items the filter removed from the page data (the top-level `ytfRemoved` number in `ytInitialData`), and it can still tell which cards a rule hid, and by testing look-alike cards it can check guesses against your keywords.
- **Backup.** Off: `allowBackup="false"`, and the data extraction rules exclude all files, databases and preferences from cloud backup and from device transfer.
- **Logs.** Log messages go only to Android logcat, never to a file. Lines that name a host, a host name (SNI), a destination IP:port, the browser's package name or a request path without its query string (the TCP connection log, the proxy timing log, the browser check) are written only by debug builds; a release build logs none of them. The remaining release lines hold no host, URL, keyword, topic or channel name (service start and stop, watchdog, CA state counts, exception text). Proxy messages, some of which hold a host name or an exception message, go through one logger that writes to logcat only in debug builds, so a release build prints none of them.
- **Crash reports.** None. There is no crash-reporting library and no uncaught-exception handler. The watchdog receivers and a few service callbacks run inside a try/catch wrapper (Uncaught.guard) that logs the error and carries on; it is not a default handler.
- **Permissions.** INTERNET (filter list, forwarding browser traffic and DNS), network state, foreground service, notifications, exact alarm (watchdog) and boot completed. The foreground service also declares the system-exempted and special-use types. The exact alarm uses USE_EXACT_ALARM; SCHEDULE_EXACT_ALARM is declared only up to API 32. No location, contacts, storage, camera or microphone.

## How it works

A local `VpnService` (Android's built-in VPN feature) routes only the supported browsers' traffic into the app. A small in-app proxy decrypts `*.youtube.com` with the per-device certificate and injects CSS and JavaScript that apply your toggles and keywords. What it can see: everything in your youtube.com traffic once decrypted, including searches and, if you sign in, the cookies and requests of your account. Other sites in Chrome or Cromite, banking included, pass through as encrypted tunnels: the app sees the site name and how much data moves, not the content. Other apps and browsers are not routed into the app. All other hosts, including `googlevideo.com` video streams, pass through untouched. The proxy listens on `127.0.0.1` only, on a port the OS picks when it starts (never a fixed port that another app could hold first), and requires a random per-process token (the `X-YTF-Auth` header, which the proxy never forwards to a site), so other apps cannot use it.

## Build from source

Needs JDK 17 or newer, the Android SDK with platform 36, and Gradle 8.14.3 (the Android Gradle plugin is 8.11.1 and needs at least Gradle 8.13). The repository has no Gradle wrapper, so there is no `./gradlew`: install Gradle yourself and run `gradle`. Install the SDK platform with `sdkmanager "platforms;android-36"` (or from Android Studio), then point the build at the SDK with `sdk.dir=/path/to/Android/sdk` in a `local.properties` file in the project folder, or with the `ANDROID_HOME` environment variable.

```
gradle assembleDebug
gradle testDebugUnitTest --rerun-tasks --no-build-cache
```

A release build must be signed with your own key. Changing the signing key means Android will not update over an older install.

## License

MIT. UI adapted from Hex (MIT, github.com/anomalyco/hex); attribution in `app/src/main/assets/licenses/`. Inter font: SIL OFL 1.1. Libraries (Bouncy Castle, SLF4J, and the Apache-2.0 libraries): `third-party.txt` in the same folder.
