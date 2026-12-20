# Known limits

What YTFocus does not cover, in short. Every section names its own evidence: read from the code, measured on real captures, or run on a phone or JVM. The i/y section below was measured on real captures; none was checked on a physical phone yet.

## What a filter-list update can fix, and what needs a new build

YouTube changes its markup. Three tiers decide what a new `filters.json` can fix without touching the APK, and one of them has a
condition worth knowing.

- **Tier 1, the filter list (`filters.json`): fixed remotely, no APK.** The CSS (every UI switch), the container/title/channel
  selector groups, the three SPA event names (`selectors.events`) and the JSON renderer-key groups (`renderers`) all come from the
  list. Publishing a new list with a higher `version` is enough.
  *Condition:* the CSS only comes from the list when `fl.version > 0` (PageInjector.kt:40); a list at `version: 0` silently falls
  back to the CSS compiled into the APK. The bundled list is version 17, so today the list always wins, but a published list must
  never carry version 0.
- **Tier 2, the injected JavaScript (`app/src/main/assets/injection.js`): needs a new APK.** Selectors written into the script are
  only changeable by building: the Shorts-page detection (`#reels, shorts-page, ytm-shorts-player, #player-shorts-container`), the
  YouTube Music selectors, the Shorts title selectors, the mobile watch owner icon, the continuation sentinel and end-of-results
  message, the shelf/section lists used to hide emptied shelves, the card-kind regexes on `content-id-PL`/`content-id-RD`, the
  `ytLockupMetadataViewModel*` and `ytShortsCarousel*` class names, the channel-page name selectors, and the YouTube URL shapes
  (`a[href*="/watch?v="]`, `/shorts/`, `/playlist?list=`, `/@`, `/channel/`). If YouTube renames one of those, the surfaces it
  drives stop being filtered until a build ships.
- **Tier 3, the Kotlin layer: needs a new APK.** The JSON-layer branch structure (which renderer key is treated as a video, a shelf,
  a channel card) is code. The key *names* are Tier 1 (`renderers`); the branches that act on them are not. The proxy's API-path
  rules and the JSON keys it reads directly (`ytInitialData`, `ytInitialPlayerResponse`, `pageHeaderRenderer`, `c4TabbedHeaderRenderer`)
  are also code.

A full list of every hardcoded selector and tag name, with the line and what breaks if YouTube renames it, is in
[HARDCODED-SELECTORS.md](HARDCODED-SELECTORS.md).

- **IPv6-only network without a clat link.** If the network has no IPv4 at all (not even through 464XLAT), the filter cannot reach YouTube and pages do not load. The filter hides IPv6 addresses of YouTube names on purpose, so the browser has nothing else to try. Networks with 464XLAT work.
- **Private DNS in strict mode.** The phone sends names to your provider over an encrypted channel, so the filter does not see them. It cannot answer or blank HTTPS records for those names.
- **Other DNS-over-HTTPS servers.** Only 34 well-known DoH host names and 11 well-known addresses are blocked. A DoH server with another name or address is not blocked.
- **DNS-over-TLS on another port.** Only port 853 is handled. DNS-over-TLS on any other port is carried like normal traffic and is not seen.
- **ECH.** The filter blanks HTTPS and SVCB records so the browser cannot learn ECH keys. This is observed, not checked against a real ECH-enabled site.
- **Deleting a topic.** The topic is removed at once and Undo lasts 5 seconds (longer if the system "Time to take action" is set), kept in memory only. If the app process dies in that time, the topic stays deleted.
- **Exact alarm permission.** The app declares USE_EXACT_ALARM, which Google Play restricts. A sideloaded APK is not affected.
- **"Block connections without VPN" and temporary errors.** If the filter stops for a reason that looks temporary, the watchdog tries again every 60 seconds. Until it works, the browser has no network.
- **Wi-Fi proxy.** When the Wi-Fi network sets an HTTP proxy, YouTube is not filtered and Home says so.
- **Filter list.** A downloaded filters.json is limited to 1,000,000 bytes. One signing key is built into the app, and it cannot be rotated without a new app version.
- **Large bodies.** A request body sent in chunks that grows past 16 MiB is not held in memory: it is sent on as it arrives, like a Content-Length upload, and is never refused for its size. A request with a Content-Length over 1 MiB is passed on without being read into memory (read from the code, not run). An HTML page over 6 MiB or a JSON answer over 4 MiB is shown unchanged. On a phone whose app heap is under about 175 MiB the limits are lower (about 3.9 MiB for HTML and 2.7 MiB for JSON at 128 MiB), so that a rewrite cannot use more than 40% of the heap (a third when the heap is under 128 MiB).
- **Untrusted certificate, silent close.** The filter pauses a YouTube host only when the browser sends a certificate alert (unknown CA, bad certificate). A browser that drops the connection without an alert is not counted, so for that host the filter would not pause and the pages would keep failing. Not checked which alert Chrome and Cromite send on a real phone; a dropped connection is left uncounted on purpose, since a closed tab or a network drop looks the same.
- **Many connections on a low-heap phone.** On a phone whose app heap is 128 MiB the filter runs at most 64 TCP connections at once and resets a 65th until a slot frees, and uploads use a 32 KiB window there (at 96 MiB: 32 connections and a 24 KiB window). On a heap of 256 MiB or more there is no extra limit.
- **A fresh connection can die just as it is set up (very rare).** The TLS handshake with an origin has a 15-second deadline (ORIGIN_HANDSHAKE_MS). If the close that deadline scheduled wins the race against a handshake that finishes on the same millisecond, the brand-new connection is closed before its first byte. The request then fails once and the relay retries at once on a fresh connection, never reusing a pooled socket on a retry (Http1.kt:1053, Http1.kt:1438), so the page still loads. Read from the code; the race has not been seen in a test run.
- **A retry on a fresh connection drops every idle kept-alive sibling of that host.** When a request fails on a pooled socket, the retry borrows with fresh=true (Http1.kt:1054), and the pool then closes ALL idle connections kept for that host without probing them (OriginPool.kt:81; up to MAX_IDLE_PER_HOST = 8 for youtube.com). The reasoning in the code: the siblings went through the same silence, so none is trusted - true after a sleep or a NAT drop, but one dead socket (one RST) also tears down healthy siblings, and the next requests pay a reconnect burst (a TCP + TLS handshake each). A future improvement is to probe a sibling first, with the 1 ms read the reuse path already has. Read from the code at 3cdbc8c6; not run.
- **The flow window is smaller on a small heap, and it is not 65535.** A flow advertises `upWindow()`: 65535 on a heap of 256 MiB or more, 32768 at 128 MiB, 24576 at 96 MiB (TcpBridge.kt:75 (upWindow)). Any place that uses 65535 as the flow window is a bug. Two places did, and both are fixed in this build: the window-reopen ACK (`TcpUtil.reopensWindow`, called from `TcpBridge.took`) and the client-RST check (`TcpUtil.rstInWindow`, called from `TcpBridge.handle`). The other 65535s in the tunnel code were read and are correct: the SYN-ACK, every data segment and every ACK take `f.advWindow()`; the write credit check uses `upWindow()`; `firstFlight()` is `min(32768, upWindow(heap))`; `Flow.peerWnd` starts at 65535 because that is the client's window before its first ACK, not ours; the rest are DNS message lengths and TCP port ranges.
- **What those two bugs did, before this build.** On a phone whose app heap is 96-128 MiB the reopen ACK never fired, so an upload that filled the queue left the browser with window 0 and nothing in flight and the connection stalled until the browser's own zero-window probe (measured on the JVM at a 96 MiB heap: the client stopped at 25,160 bytes of 8 MiB). A stale RST from an earlier connection on the same 4-tuple, up to 64 KiB ahead of what the flow had received, could kill a live flow. Both are fixed in this build; the checks are `TcpBridgeCoreTest.fastClientAgainstSlowOriginIsHeldBackByTheAdvertisedWindow`, `WindowReopenModelTest` and `TcpSeqTest`.
- **A new connection can be refused for up to 10 seconds after 256 were open at once.** The bridge runs one worker thread per flow and keeps a worker alive for 10 s after its flow ends, and a flow needs a free worker: right after 256 flows have been open, a new SYN can be answered with a RST even though the flow table is empty again (TcpBridge.kt:86 pool, refusal at TcpBridge.kt:205-208). A real TCP stack retransmits the SYN, so the page still loads; a client that sends one SYN and gives up sees a refused connection. Measured on the JVM with the retry a real stack does: ten rounds of 256 flows complete (2,560 upstream connections) with the file descriptors back to where they started (12 to 12), and a run that holds every worker busy for 2 s still completes all ten rounds. Known behaviour, not changed in 1.1.
- **Http1.lastFailure is one global slot.** The last-failure note kept for diagnostics is a single @Volatile field on the Http1 object (Http1.kt:238, written at Http1.kt:1318), shared by every relay flow, so two flows failing at about the same time overwrite each other and only the latest note survives. It is a diagnostic aid only; no request behavior depends on it. Read from the code at 3cdbc8c6.
- **A mutating POST is never replayed, whatever the failure.** Since 3cdbc8c6 the relay replays a POST on a dead pooled socket only after a LITERAL SocketTimeoutException on a read-only API (timeoutOk = e is SocketTimeoutException && isReadOnlyApi(path), Http1.kt:1331). Any other failure - a cut connection, an EOF, a provider-wrapped timeout - cannot be told apart from "the origin processed the request and the connection died on the way back", so a request that changes something (log_event, comment, like, subscribe, playlist edit) ends in a clean 502 and is never resent; the client must retry, and trying the failed action again by hand works. GET/HEAD/OPTIONS are unchanged. RelayLimitsTest.postAfterTheOriginClosedThePooledSocketGetsAClean502AndIsNotResent (RelayLimitsTest.kt:1611, renamed from ...IsRetriedOnceAndSucceeds) pins the 502 and that the POST is not resent. Read from the code at 3cdbc8c6; the test itself was not run.
- **A process killed during the very first start.** If the system kills the app process after the first Start was pressed and before the watchdog is armed, the system restarts the service with no intent while the watchdog is disarmed. That start is refused like a start after Stop (StartGate.stickyStartAllowed), so the filter stays off and the user presses Start again. A restart after the first arm is not affected. Read from the code; not run on a phone.
- **Plain HTTP that carries a body.** The plain-HTTP fallback (YouTube itself is HTTPS) relays one request and never pumps the request body to the origin, so a POST, a PUT, a chunked upload or an Expect: 100-continue ends in HTTP 504 after up to 30 seconds. GET and HEAD work. Read from the code and a Node model, not run on a phone.
- **At most three addresses of a host are tried, one after another.** The MITM pool walks the resolver order inside one connect budget (OriginPool.connectAny, 3 tries, ORIGIN_CONNECT_TIMEOUT_MS in total), so a dead first record no longer fails the page while a later one answers; there is no Happy Eyeballs (no parallel attempts), and the CONNECT tunnel and the plain-HTTP fallback still resolve one address. Pinned by OriginAddressFallbackTest and BoundedAddressTest; run on the JVM, not on a phone.
- **A slow upload has no total time limit.** A request body that is streamed on (over 16 MiB in chunks, or with a Content-Length over 1 MiB) is not given a total deadline, because a legitimate upload can be long. It is closed only when no byte arrives for 60 seconds. A very slow trickle that keeps sending can hold the connection open. Read from the code; not run on a phone.
- **Compiled keyword lists are cut silently.** The keyword box warns when you save text over its 256 KiB budget. The lists the filter builds from all topics and keywords are capped again when they are put into each page (20,000 lines, 256 KiB of characters per list, and at most 100 topics). What is over the cap is dropped without a message, so a rule far down a very large list may never apply.
- **A keyword box has two caps and the smaller result wins.** One box keeps at most 2000 lines (KeywordText.MAX_LINES) and at most 262144 characters in total (MAX_BOX_CHARS, each line counted as its length plus 3). Lines of 200 characters cost 203 each, so the size cap applies first: 1291 lines, not 2000. Short lines reach the 2000-line cap first. The warning under the box appears when either cap cuts something.
- **Work profile and other users.** The filter covers only the Android profile or user YTFocus is installed in (Android runs one VPN per profile). Chrome in a work profile, or in another user account, is not filtered by an install somewhere else. YTFocus does not look for a browser outside its own profile.
**No notice when the filter hides something.** A filtered list is hidden with CSS alone, and the "Results hidden" notice of older builds is gone: a search whose results are all blocked leaves the area empty with no message. A blocked Short is skipped without any indicator; the page only shows the next Short. The one page where the app writes text of its own is a blocked video, which shows "Video unavailable".
- **Another VPN app.** Android runs one VPN at a time per profile. When another VPN app starts, or the user makes another app Always-on, YTFocus is switched off, shows the "YTFocus filter stopped" alert and does not start again by itself. Open the app and tap "Turn filter on": Android asks for consent again and takes the VPN back from the other app.
- **Real phone.** Not run on a physical phone. The 1.0 release notes list each item that is still unverified on a device (certificate install through Settings, stock Chrome, Android 15 and newer, battery and Doze, the signed-in home feed, Always-on VPN restarting the filter, updating over an older build) in their table A1 to A9. The newest run on a device-like system is not a phone: APK z15 (1.39, versionCode 49, sha256 cf4bc312...2ce000c as relayed, abbreviated; signed with the YTFocus key, debuggable) on an Android 14 container (redroid14_x86_64, SDK 34, Docker on the the build machine machine) with Cromite 153.0.8010.37, 2026-12-07 to 2026-12-08. Results: T12c with ON, P=45, 40 MB: PASS (version 1.38 on the same scenario: FAIL at about 6.3 to 6.8 MB). ON matrix 5/7 MiB at P=45, and 40 MB at P=0, 10, 30, 35 (twice), 45 (twice) and 120: PASS, no kill. The filter worked: the HTML of m.youtube.com/results contained ytf-css, and the notices were in Vietnamese. Still open: a white Cromite page at 15 s, Show-only Topics (suspected), P=60 and P=290. Source: reports of the test agent; the logs (T12c_z15.txt, T12e_z15.txt, T12e_z15_P35-120.txt) are on the test machine, not in this repository. Not run on a physical phone, not on stock Chrome, not on a Samsung or other maker phone.

## Measured on real captures (player endpoint, 2026-12-08)

- /youtubei/v1/next (SPA watch -> watch) and the other youtubei answers are filtered only when the keyword-side switches are on (FilterConfig.needsJsonFilter: keywords, channels, show-only, Shorts, Mixes, playlists, inapt shelves). hideEndscreen and disableAutoplay are NOT part of that switch (decision 2026-12-08: CPU/heap on every youtubei answer, many tests pin the default false). With only those two on, the end screen, up-next overlay and prefetch of a /next answer are handled by CSS and the autonav click only. In the HTML page they are also stripped from ytInitialData.
- /youtubei/v1/player: the data-level strip (processPlayer: endscreen, cards, autoplay) runs only on the embedded ytInitialPlayerResponse, never on the /player answer. Not measured on a real watchable answer: from the rig-a datacenter IP the page and /player return LOGIN_REQUIRED "Sign in to confirm you're not a bot" (no endscreen, cards or autoplay keys in them).
- Search-box suggestions: the live request is GET suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q=... (bare JSON array). The old youtubei/v1/search/get_search_suggestions rule (searchSuggestionRenderer) answers 404 today. suggestqueries.google.com (JSONP text/javascript) is another host and not filtered.

## Other hosts (measured on the real watch pages and their JS, 2026-12-07)
Method: every https host in the m. and www. watch HTML, plus the m.youtube.com ytmweb base JS, the www ytmainappweb base JS and both player base.js files fetched with curl; the context of each API host was read.
The page calls its API with a relative apiUrl (/youtubei/v1/next, browse, get_transcript, like/*, ... 10+ in the desk page, innertubeApiKey present), so m./www.youtube.com is the only youtubei host a browser uses.

| host | isTarget | what the page does there | filter needed |
|---|---|---|---|
| www.youtube.com, m.youtube.com | yes | pages and every /youtubei/ call | yes (done) |
| suggestqueries-clients6.youtube.com | yes | /complete/search?ds=yt (SEARCHBOX_HOST_OVERRIDE default in s1.js) | yes (996a0852 (z20: 68ed31e4)) |
| accounts.youtube.com, accountlinking-pa-clients6.youtube.com, studio/music/payments/tv.youtube.com, rr*.c.youtube.com | yes | sign-in, account link, other apps, media redirects | no cards: pass through |
| youtubei.googleapis.com | no | only in the player's Onesie builder (function builds the inner /youtubei/v1/player url with Bearer/visitor headers inside an encrypted innertubeRequest sent to googlevideo). No page fetch to this host | no (player answer, not browser-visible JSON; same /player gap as above) |
| youtubei-att.googleapis.com | no | attestation (att/get), 1 mention in desk HTML | no |
| jnn-pa.googleapis.com | no | BotGuard GenerateIT; on www/m.youtube.com the code uses the same-origin /api/jnn/v1/GenerateIT (target host) | no |
| play.google.com/log | no | telemetry POST | no |
| accounts.google.com | no | sign-in links (39 mentions) | no |
| i.ytimg.com, yt3.ggpht.com, googlevideo.com, gstatic | no | images, media, static (QUIC is still blocked by name in YtIpSet) | no |
Only an Android app (not Chrome) calls youtubei.googleapis.com for feeds; Chrome "Desktop site" and mobile web do not.

- Fixture history: older commits on the feature branches hold the capture machine's public IP (no credential); see docs/FIXTURE_HISTORY.md.

## Duplicate JSON keys (read from source, not run)
JsonFilter parses with org.json, and the two org.json implementations disagree on `{"a":1,"a":2}`:
- Android (device): libcore `JSONTokener.readObject` calls `result.put(name, nextValue())` and `JSONObject.put` is `nameValuePairs.put(checkName(name), value)` on a LinkedHashMap, documented as "clobbering any existing name/value mapping with the same name". The last value wins and the key keeps its first position. No duplicate check exists. Identical in android-11.0.0_r1 (API 30 = minSdk), android-14.0.0_r1 and refs/heads/main. Sources read: https://android.googlesource.com/platform/libcore/+/refs/tags/android-11.0.0_r1/json/src/main/java/org/json/JSONTokener.java and .../JSONObject.java (same paths under android-14.0.0_r1 and refs/heads/main).
- Unit tests (JVM): `org.json:json:20240303` (gradle/libs.versions.toml `orgJson`). `JSONObject(JSONTokener)` throws `Duplicate key "..."` when the key already holds a non-null value (JSON.NULL counts). Source: https://raw.githubusercontent.com/stleary/JSON-java/refs/tags/20240303/src/main/java/org/json/JSONObject.java (the check is at line 242).
Effect on the filter: on a device a duplicate key is filtered like the last-wins document (the same as JS `JSON.parse`). In unit tests the parse throws, processChecked catches it, and the text comes back unchanged with filtered=false. So a JVM unit test cannot show the device behaviour of a duplicate key; JsonFuzzStructureTest probes the classpath and checks the matching behaviour (duplicate-key-card, duplicate-key-contents). The device behaviour is not run on a device. Whether a real youtubei answer ever carries a duplicate key is not measured. On a JVM the Android branch of the test is never executed (NOT COMPILED, NOT RUN either way).

## hideMixes on the search watch card: the DOM layer hides the Mix hero, like the JSON layer
The real search capture (tests/dom-regression/fixtures/search.html.gz) has one ytm-universal-watch-card-renderer whose hero (ytm-watch-card-hero-video-renderer) links to /watch?v=..&list=RD..&start_radio=1. JsonFilter drops exactly this hero (callToAction.watchCardHeroVideoRenderer, playlistId RD...) and keeps the card with its header. injection.js now does the same: under hideMixes the hero is hidden when the RD list id is in its own link (the label "YouTube Mix" is localised and is never read); the card, its header and its video rows stay, and a hero whose link has no RD id (a plain video, or a PL playlist) is never hidden. Pins in tests/dom-regression/home-shelf-pins-test.mjs, recycling cases in tests/dom-regression/hero-mix-test.mjs.
VI: Capture search thật (tests/dom-regression/fixtures/search.html.gz) có một ytm-universal-watch-card-renderer mà hero (ytm-watch-card-hero-video-renderer) trỏ tới /watch?v=..&list=RD..&start_radio=1. JsonFilter bỏ đúng hero này (callToAction.watchCardHeroVideoRenderer, playlistId RD...) và giữ card cùng header. injection.js giờ làm y vậy: khi bật hideMixes, hero bị ẩn khi link của chính nó có id list RD (nhãn "YouTube Mix" bị dịch theo ngôn ngữ nên không bao giờ được đọc); card, header và các hàng video giữ nguyên, hero trỏ video thường hoặc playlist PL không bao giờ bị ẩn. Pin ở tests/dom-regression/home-shelf-pins-test.mjs, case recycle ở tests/dom-regression/hero-mix-test.mjs.

## Search watch card (universalWatchCardRenderer) is not judged by keyword
Decision (parent, 2026-12-08): hide/show keywords do not judge the search "watch card" until a real capture exists. JsonFilter only handles `universalWatchCardRenderer` for hideMixes (drops `callToAction` when its `watchCardHeroVideoRenderer` playlistId starts with RD). The video rows inside it (`watchCardCompactVideoRenderer`), the hero (`watchCardHeroVideoRenderer`) and the header (`watchCardRichHeaderRenderer`) are not in VIDEO_KEYS, so a hide keyword does not remove them. The only data with these keys is the synthetic tests/fixtures/json-corpus/synthetic-watchcard.json.gz (6, 4 and 6 occurrences); no real capture here contains one (scan of all tracked json/gz and embedded ytInitialData). The real JSON shape is therefore unknown. Revisit with a real capture.

## hidePlaylist on the DOM layer: desktop lockup lists are hidden; mix lockups and podcasts are not judged
EN: JsonFilter removes `lockupViewModel` cards of contentType PLAYLIST, COURSE, PODCAST when "hide playlists" is on. Since the real desktop captures of 2026-12-08 (26 cards in /@3blue1brown/playlists, 5 in a playlist search; tests/dom-regression/dom-lockup-real-test.mjs) injection.js also hides a desktop `yt-lockup-view-model` whose host div class is `content-id-PL` + 10 or more chars (all 31 real cards; their links are /watch?v=ID&list=PL.., never /playlist?list=). Not covered on the DOM layer: (1) a PODCAST lockup, (2) a Mix lockup (id RD..) under hideMixes, (3) `ytm-lockup-view-model` on mobile (mobile search uses `ytm-compact-playlist-renderer`, which is covered). No DOM capture of those exists, so no selector was invented. The DOM layer cannot tell the lockup types apart for channel reading (its channel selector is read for any lockup, PODCAST included). The JSON layer covers all of them where the answer goes through the proxy.
VI: Lớp JSON (JsonFilter) xoá thẻ `lockupViewModel` contentType PLAYLIST, COURSE, PODCAST khi bật "ẩn playlist". Từ capture DOM desktop thật 2026-12-08 (26 thẻ ở /@3blue1brown/playlists, 5 thẻ ở tìm kiếm playlist; tests/dom-regression/dom-lockup-real-test.mjs) injection.js cũng ẩn `yt-lockup-view-model` desktop có div host class `content-id-PL` + từ 10 ký tự trở lên (cả 31 thẻ thật; link của chúng là /watch?v=ID&list=PL.., không phải /playlist?list=). Lớp DOM chưa phủ: (1) lockup PODCAST, (2) lockup Mix (id RD..) với hideMixes, (3) `ytm-lockup-view-model` trên mobile (tìm kiếm mobile dùng `ytm-compact-playlist-renderer`, loại này đã phủ). Chưa có capture DOM của các loại đó nên không bịa selector. Lớp DOM không phân biệt loại lockup khi đọc kênh (selector kênh đọc cho mọi lockup, kể cả PODCAST). Lớp JSON phủ tất cả khi phản hồi đi qua proxy.

Hide top bar (hideHeader): on mobile it hides the logo, the page title and the Open App button and keeps the search box and the search button (every search element of the real mobile captures sits inside the top bar). On desktop it still hides the whole masthead, including the search box; the desktop page has no other search path in the captures (desk-search, desk-watch). The masthead internals (search box, buttons) are not captured, so no desktop selector is written; a fix waits for a real desktop capture. Not seen on a device.

## Changing keywords: the proxy applies them at once, an open page keeps the old ones until reload (read from the code and docs, not run on a phone)
A keyword change reaches two layers differently. The proxy (JsonFilter) reads FilterConfig.current for every response, so new continuation answers are filtered with the new words at once. The page script (injection.js) takes its config from the payload spliced into the HTML when the page loads (`var CFG`, `kws` computed once at start) and has no way to receive a new one, so a page that is already open, including its in-page navigations (SPA), keeps judging the DOM with the OLD words until the page is reloaded (docs/SETTINGS_COLD_READ.md: the payload is rebuilt for the next page; docs/RC_CHECKLIST.md: reload the YouTube page). Known behaviour, not a bug: a card from an earlier answer that matches a NEW word stays visible, and a card hidden by a word that was removed stays hidden, until the reload; both disappear with it. The "Filtering..." hint and the notices belong to the open document and are gone with it. Not covered by a test: this is by design, there is no in-page config update to fuzz.

## Channel cards: the card name is its title, so `hideChannels` judges the name (read from the code, not checked on a phone)
For a channel card (ytm-compact-channel-renderer, ytd-channel-renderer, ytd-grid-channel-renderer) the name of the channel is the card title. The JSON layer judges it with blocks(name, name) and the DOM layer does the same (injection.js, CHAN_CARD_TAGS), so a word in `hideChannels` (and `showChannels`) hides a channel card whose NAME holds that word, even though the card has no separate channel line. This is intended. The fuzz harnesses dom-fuzz-lazy-skeleton and dom-fuzz-desktop-and-rich first judged such cards by an empty channel line and reported three false alarms (seeds 148, 73, 2256); the oracle was fixed (050d4dce, e39820ce), the app was not changed. Not checked on a real phone: the fixtures channel.html.gz and m-search.html.gz are real captures, but the retitle step of the harness is synthetic.

## YouTube feature paths (read from the code, not checked on a phone)

- **Embeds on youtube-nocookie.com are not filtered.** Only youtube.com and its subdomains are decrypted. The privacy-enhanced embed host is a different domain, so it is tunnelled untouched while youtube.com/embed is filtered (end screen, cards and autoplay are stripped there). Covering it would need a CA that signs names outside youtube.com; the per-device CA is restricted to youtube.com by Name Constraints, so every user would have to install a new CA.
- **Casting: finding a device on the local network can fail while the filter runs.** Device discovery uses multicast (SSDP, mDNS), and the tunnel refuses multicast traffic. Linking with a TV code still works.
- **Live chat popout, YouTube Studio and Community posts are not verified.** No capture of their markup or JSON exists, so nothing was tuned for them. Community posts are never judged by the keyword rules.
- **Returning to a page from the back-forward cache is not checked.** The page script listens for YouTube navigation events and popstate, not for pageshow or visibilitychange, so what a restored page shows after a back-forward cache restore depends on those events firing. Only a physical phone can show this.

## Continuation replay over the real capture: every dropped card is a named rule, no token lost (JVM-run 2026-12-08)
All 68 real continuation batches (watch-related 39, playlist-mobile 6, search-mobile 23, anonymous CDP capture, queue v49+) replayed through JsonFilter under the defaults: every dropped card maps to a named default rule. Watch-related: exactly 1 card dropped - a Short riding a videoWithContextRenderer with a reelWatchEndpoint (watch-related batch 8, video WclSEDj9ZQY), removed by hideShorts. Search-mobile: every batch wraps its results in one itemSectionRenderer container and the drops are cards INSIDE it - Shorts shelves (gridShelfViewModel) and reelWatchEndpoint Shorts under hideShorts, compactPlaylistRenderer under hidePlaylist; the section itself is never lost. No continuation token (continuationItemRenderer or continuationItemViewModel) lost in any batch, and the empty-streak dead-feed cut never fired. Batches with zero cards in the raw capture (watch-related 21-26 and others) are YouTube throttling its own answers, not the filter. Pinned by ContinuationAuditTest (a container is explained by matching its post-filter self via trackingParams and requiring every inner drop to map to a named rule), ContinuationReplayTest, EmptyStreakBoundaryTest and EmptyStreakViewModelTokenTest (kotlinc subset run on rig-a, JRE 21).

## Search continuation: verified on the real capture (JVM-run 2026-12-08)
The search-mobile capture (23 /youtubei/v1/search continuation batches, anonymous CDP, query "relaxing piano music") is part of the audit above: every drop inside its itemSectionRenderer containers maps to hideShorts or hidePlaylist, and no continuation token is lost. Capture plan and test-machine script: docs/SEARCH_CONTINUATION_CAPTURE_PLAN.md, tools/capture-search-continuation.mjs.

## Two deliberate exceptions to "a hidden thing must not hold space" (2026-12-12)

Everything else the filter hides is `display: none`, so the cards below move up and no gap is left. These two are on
purpose and must not be "fixed" into `display: none`:

1. **`#ytf-fill`** (`injection.js`, the spacer). A transparent `div` with `pointer-events: none` appended to the end of
   `<body>`, only on a feed page, only while the filter itself has hidden something, and only while the document is shorter
   than 1.5 screens. Its job: a page that our own hiding made short stops feeding YouTube's continuation, and the user would
   sit in front of a still, empty page. Its height is `min(need - h, need)` with `need = ceil(1.5 * innerHeight)`, so it tops
   the page up to 1.5 screens and never adds 1.5 screens; a document whose `scrollHeight` reads 0 (layout not ready) used to
   make the height grow by another 1.5 screens on every pass, and that is clamped now. It is removed as soon as nothing is
   hidden any more, and it is never duplicated: one element with that id. The nudges it sends are bounded to 6 per round and
   20 per page, refilled by a real user scroll. Pinned by `tools/fill-budget-test.js`.
2. **The Shorts visibility rule** (`injection.css`: `html.ytf-skipping shorts-page, html.ytf-skipping ytm-shorts-player,
   html.ytf-skipping #player-shorts-container` and the same three under `html.ytf-shorts-check`, all `visibility: hidden`).
   This is the transient state while a blocked Short is being skipped, on a full-screen player, not a row in a list: there is
   no flow for it to hold space in. It stays `visibility: hidden` because the skip logic waits on the player being laid out;
   `display: none` would break that wait and bring back the flash the rule exists to prevent. Pinned by
   `tools/shorts-skip-test.js` and `tools/shorts-flash-test.js`.
- **Frame drops on the rig.** The emulator's WebView surface is not tracked by `dumpsys gfxinfo`: it reports `Total frames rendered: 0` with software rendering, on the page with the filter on and with it off, so dropped frames cannot be measured there. Scroll cost is measured as CPU instead (2026-12-12, RC31: the VPN process used 0.18 % while the page sat still and 0.33 % during 10 s of scrolling).

## Blocked cards never reach the DOM (measured 2026-12-12, RC35)

On m.youtube.com the JSON layer removes a blocked item before the page renders it, so a filtered results page
contains no `.ytf-keyword-hidden` node at all. Measured on the rig with RC35 and the config
french/asmr/prankg/python/cooking: query `neovim setup` 9-10 cards, 0 hidden; `programming` 25 cards, 0 hidden;
queries whose results are all blocked (`cooking`, `study`, `tutorial`) 0 cards, 0 hidden.

The reflow a user sees is therefore a data-layer property: YouTube lays out the list it received, without the
removed items, so there are no holes to fill. The `display:none` path runs only for a card that enters the DOM
after the response (an SPA mutation); it is pinned by `tools/kw-hide-before-paint-test.js` and the `fill-*` tests
and cannot be observed on the rig. Do not re-measure this on the rig expecting hidden nodes.

A query whose results are 100% blocked ends with an empty results area. This paragraph used to say the filter cut the
continuation after the last consecutive empty batch (3 hide-only, 20 Show-only); 1.65 removed that cut, so nothing the
app does ends a page it filtered any more and the pull runs to the 60 s safety stop instead (measured 2026-12-12 on
RC35, when the cut was still there; the removal is the 1.65 entry in CHANGELOG.md and the section below). YouTube does
not draw a "No results" message for a list it had already rendered, so what stays is the YouTube chrome and an empty area.

## Running the node checks on rig-a (2026-12-13)

- `export JSDOM_PATH=/work/ytf/node_modules/jsdom NODE_PATH=/work/ytf/node_modules` before `sh tools/run-node-checks.sh`. `JSDOM_PATH` is the jsdom package itself: pointing it at `node_modules` makes every jsdom test die with MODULE_NOT_FOUND.
- A test DOM that models a feed needs the continuation sentinel (`ytm-continuation-item-renderer`). Since 1.65 the fill loop stops on purpose when there is no continuation left, so a fixture without the sentinel reports "no spacer" or "first visible card at null ms" instead of a real failure. e93c2650 added the sentinel to `tools/fill-after-blocked-test.js` and `tools/fill-latency-test.js`; both pass on this tree.
- `tools/NODE_CHECKS_MIN.pin` is the floor for the node checks: read it from the file and do not copy the number into the docs, because it changes every time a test file is added. The count is `tools/*-test.js` + `tools/oracle-probe-model.js` + `app/src/test/*-test.js` + `tools/doc-sim.py`. A pin above the real count turns a green run into `only N checks ran, expected at least M`.
- After merging lane branches onto lane/rc19, run `sh tools/postmerge-check.sh` from the repo root: the node suite with the floor read from `tools/NODE_CHECKS_MIN.pin`, the doc gates, the fill/no-cut tests, the JVM classes the lanes add, and dom-fuzz three times (2 of 3 counts as a pass). It stops at the first red step, prints a summary with the step count, the red step and the elapsed time, and leaves each step's log in /work/ytf/tmp-build/postmerge-logs (override with YTF_PM_LOG_DIR) so a red step keeps its evidence.
- `tools/dom-fuzz-test.js` is a timing fuzz. It passed 5 of 5 runs on this tree on 2026-12-13 at a load average around 7, and went red once while two full suites ran at the same time; re-run it before reading a red as a regression.

## A fully blocked search never paginates (measured 2026-12-13, RC37 and an experiment build)

Rig online first (example.com 200 in 0.03 s, m.youtube.com 302 in 0.03 s, ping 8.8.8.8 0% loss).

With the current data-layer filter (RC37), query "cooking" whose results are 100% blocked:
21-22 resources on the page, `/youtubei/` 3, of which `/search` 1, at t=12 s, 32 s and 62 s alike; no
continuation request at all in 60 s while the filler kept nudging; 0 cards in the DOM, the spacer #ytf-fill
on, then the 60 s safety stop removes it and the results area stays empty.

Experiment B (a throwaway build: every `/youtubei/v1/search` response passed through untouched so YouTube keeps
its items, the DOM hides them as usual): the DOM got YouTube's own cards (6 cards, 17 hidden nodes, 0 visible,
so no blocked video leaked), and `/youtubei/` was still 3 with `/search` 1 at t=10, 25, 50 and 70 s. No
continuation request, no message renderer, no "No results"; after the 60 s stop the body was 104 px tall and
four real swipes left scrollY at 0.

Conclusion: YouTube does not paginate while nothing is visible on the page, so neither removing the items in the
data layer (A) nor keeping them and hiding them in the DOM (B) makes it ask for more. For a query whose results
are 100% blocked the results area stays empty and the 60 s safety stop is the only thing that ends the pull.
Do not try B again as a way to get pagination.

On a query with cards ("neovim setup", 11 cards, 11 visible) scrollY stayed 0 and the first card's top stayed at
94 px across 8 s: the search header does not drift and the grid does not jump.


## i/y folding: "kỹ" and "kĩ" are different words to the filter (measured on real captures, 2026-12-17)

Vietnamese writes the same word with i or y ("kỹ thuật" / "kĩ thuật", "Mỹ" / "Mĩ"), and the filter does not fold the two. Keyword
rules v2 added that fold (`9b92439`, "i/y folding: kỹ and kĩ are the same word"), and the 1.0 rewrite dropped it (`37f508a`); no
current code path folds i and y, and no document promised it after that.

Why it is not simply put back, measured on 1,398 card texts from 80 real corpus pages (40 search, 20 channel, 10 watch, 10
playlist) with the real matcher: the plain keyword mode matches substrings, so folding turns short Vietnamese keywords into very
common Latin ones. "kỹ" folds to "ki", which matches "Kino", "Skins", "Fly By".

| option | correct cases saved (14 pairs: kỹ/kĩ, mỹ/mĩ, quý/quí, lý/lí, tỷ/tỉ, kỷ/kỉ, kỹ năng/kĩ năng, mỹ thuật/mĩ thuật) | cards hidden that the filter does not hide today |
|---|---|---|
| no fold (today) | 0/14 | 0 |
| fold i/y everywhere | 14/14 | 2,471 |
| fold i/y only word-final, only for a keyword carrying a Vietnamese mark | 14/14 | 1,624 |

Hiding a card the user did not ask to hide costs more than letting one through, so the fold stays out. A whole-word-scoped fold
(only the `=` exact-word mode) was tried on the same sample but the experimental build changed no hidden set and saved 0 of the 14
pairs, so it is unmeasured rather than safe: nobody should read this as "option 4 works".

Workaround for the user: type both spellings as two keyword lines ("kỹ" and "kĩ").

## Keywords and accents (rule of 2026-12-17)

An accented keyword is exact: `má` matches `MÁ` and `má`, and no other tone (`ma`, `mà`, `mả`, `mã`, `mạ`). `đá`
does not match `da` or `dá`; `đ` and `d` are different letters. A keyword written without accents keeps the old
behaviour and matches every accent variant, because that is how the owner types: `cuop` hides `cuop`, `cướp` and
`CƯỚP`, and `da` hides `đá`. The same rule covers an exclusion and the `=`/`^` modes, and the JSON layer follows it
too (JsonFilter.Kw on a Hay of both forms), so a card filtered in the page DOM and one filtered in the JSON answer
agree.

The tone of a diphthong may sit in either place, and both spellings are the same word in Vietnamese: `hòa` / `hoà`,
`khỏe` / `khoẻ`, `thuỷ` / `thủy` match each other in both directions, because the exact form moves that tone to the
second vowel. A different tone is still a different word, and a title that writes a look-alike letter (eth `Ð`
instead of `đ`) does not match an accented keyword. Channel names are always matched folded, so a channel list typed
without accents keeps working.

## A blocked Short with no way forward stays hidden (measured 2026-12-19)

A Short whose id is already known to be blocked is hidden with no timer and skipped without waiting for its title
(the reel's SPA return renders no title). When the skip cannot move on (the reel's Next button is missing and the
swipe escalation does not move either), the app does not give up for good: it tries again once a second, at most
`SKIP_RETRY_MAX` (10) times, and keeps the Short hidden the whole time. The count is a count, never an endless timer.

Measured in real Chrome against live m.youtube.com/shorts with the Next button's aria-label held back so the app could
not find it: the retry ran 10 times, once every ~2.5 s (fire 1 at 4.7 s, fire 10 at 27.2 s), the video element was
`visibility: hidden` in every sample (588/588), and nothing was shown. With the button restored during the third round
(9.69 s) the skip fired **159 ms** later.

After the 10th retry the screen stays hidden until the viewer swipes on. That is deliberate: showing a blocked Short is
the one thing the app exists to prevent, so a blank screen is the lesser failure. It has never been observed on a real
device, because every measured reel had a Next button; if it happens, the cause is a reel with nothing after the
blocked item, and the fix is a decision for the owner, not a silent change here.
