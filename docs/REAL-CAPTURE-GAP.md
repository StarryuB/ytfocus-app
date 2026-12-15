# Real signed-in capture: what is still missing

No capture of a signed-in account exists. Every Home/Subscriptions expectation rests on synthetic fixtures (docs/SYNTHETIC-SIGNEDIN.md at commit 7551e56c).

## Data missing

| Page | Needed | Why |
| --- | --- | --- |
| Home (m.youtube.com/) | ytInitialData with real richItemRenderer cards, lockupViewModel (title.content, metadataRows, contentImage), richSectionRenderer shelf (title, Shorts, Posts), continuationItemRenderer | JSON field names for Home items are only synthetic |
| Home | rendered DOM of the same: card wrapper (ytm-rich-item-renderer?), section header tag, reel shelf, chip row | DOM selectors for wrapper, section title and gaps are only guessed |
| Subscriptions (/feed/subscriptions) | ytInitialData and DOM: video cards, Latest posts, Live now, Continue watching, Members only | page structure is synthetic |
| Subscriptions / Home | one playlist card and one mix card in a feed (compactPlaylistRenderer or lockup, ytm-compact-playlist-renderer) | no DOM fixture has a playlist card |
| Home / Subs | a shelf with all cards hidden by a keyword, before and after (for the empty gap) | layout gap cannot be measured in jsdom |
| Channel Live tab | rendered DOM or ytInitialData of /@<ch>/live | code read 2026-12-08: nothing tab-specific exists; live/upcoming cards would arrive as ordinary video renderers, which VIDEO_KEYS already judges by keyword (upcomingEventVideoRenderer is NOT in VIDEO_KEYS). Needs a real capture to confirm the markup |
| Live / Premiere upcoming cards (upcomingEventVideoRenderer) | any real capture containing one | scan 2026-12-08 over every real capture (repo fixtures incl. wire/*.html.gz, /work/ytf/real3 12 json, tests/fixtures/json-corpus 17 gz): 0 occurrences; the only "premiere" hits are PLAYER_PREMIERE_LABEL player UI strings. It is NOT in VIDEO_KEYS, so until a capture exists a keyword would not judge an upcoming-live card. No rule added without real evidence |
| Channel Community ("Posts") tab | rendered DOM or ytInitialData of /@<ch>/posts | CORRECTED 2026-12-08: postRenderer IS real in the channel-home captures (real-ch-MKBHD + real-ch-3Blue1Brown, 12 posts each: text/image/poll, one embeds a videoId). No key anywhere in JsonFilter / injection.js / filters.json judges it (audit: docs/KEYWORD-SURFACE-AUDIT.md). The /posts TAB itself is still uncaptured (backstagePostRenderer) |
| Mobile playlist page (/playlist, playlistVideoRenderer) | ytInitialData or DOM | in VIDEO_KEYS + ytd-playlist-video-renderer container, but no real capture contains playlistVideoRenderer (audit 2026-12-08) |
| notificationRenderer, miniplayerRenderer, searchSuggestionRenderer (DOM), Shorts caption key | any real capture | keyword coverage audit 2026-12-08: never seen real (suggestions ARE dropped by hide keywords in JsonFilter; the rest have no rule) |
| Channel Playlists tab (mobile) | rendered DOM of /@<ch>/playlists | the ytInitialData IS real: wire/mob-channel.html.gz is this tab ("Playlists" selected, 8 compactPlaylistRenderer, 7 PL + 1 FL, no RD); lifted to real3/channel_playlists_mob.json + RealCoverageTest.channelPlaylistsTabMobileHidePlaylistDropsCompactPlaylists. Only the RENDERED DOM markup is still missing |
| Wire captures (fixtures/wire/*.html.gz) | - | checked 2026-12-08: pre-JS payloads, content sits in ytInitialData JSON (0-1 rendered rows); not usable for DOM surveys |
| Continuation | the /youtubei/v1/browse continuation response (onResponseReceivedActions, appendContinuationItemsAction) | only the in-page continuation shape is real |
| Layout | screenshot at narrow width and large font after hiding | gap check needs real layout |

## How to capture (5 lines)
1. After the APK is installed, sign in with the test account only (never the owner's account); VPN stays on, prefs untouched.
2. Open Home, scroll twice (so a continuation loads), then Subscriptions the same way.
3. Run `node tools/capture-signedin.mjs` (in the tree since z14 27a7a0f5; see tools/capture-home.md; it refuses a signed-out page and reads no cookies or storage).
4. Run tools/capture-sanitize.js on the output so no names, ids or tokens remain, then gzip into tests/dom-regression/fixtures/.
5. Add one keyword that matches a whole shelf, capture again, take a narrow-width screenshot; report file names and SHA to main.
