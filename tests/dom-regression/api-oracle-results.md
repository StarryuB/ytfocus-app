# youtubei API responses vs the Kotlin filter (api-oracle.mjs, unauthenticated captures in /data/ytfocus/wire-captures/api-*.json, 2026-12-07)

Proxy path: Http1 wantsJson = JSON + FilterConfig.needsJsonFilter() + path contains /youtubei/; then if the body contains "Renderer": JsonFilter.processCounted (tree walk). Endpoint is not looked at, so next, browse, search, guide, get_watch, continuations all take the same walk.
needsJsonFilter() = keywords, hideChannels, showKeywords, showChannels, hideShorts, hideMixes, hidePlaylist, hideInaptShelves. It does NOT include hideEndscreen / disableAutoplay.

| endpoint (desk / mob) | status, size | cards the walk sees | notes |
|---|---|---|---|
| next | 200, 424 KB / 175 KB | desk: lockup 20, shortsLockup 5, endScreenVideo 12; mob: videoWithContext 12, endScreenVideo 12 | desk: overlayAutoplay 1, endScreen 1, contents.autoplay 1, webPrefetchData 1 that the proxy path never stripped (only processInitialData did). FIXED |
| next continuation (related, comments) | 200, 64-269 KB | lockup 20 / videoWithContext 12 | comment continuation: 0 cards, 0 title leaks |
| search | 200, 593 KB / 183 KB | videoRenderer 14, shortsLockup 25 / videoWithContext 19, shortsLockup 8 | no title leak outside cards |
| browse channel | 200, 1.8 MB / 574 KB | lockup 94, channelVideoPlayer 1 / compactVideo 94, channelFeatured 1 | 7 bare watchEndpoints, no text |
| browse FEwhat_to_watch (logged out) | 200, 15 KB / 14 KB | none | empty feed |
| guide | 200, 14 KB / 10 KB | none | nothing to filter |
| search/get_search_suggestions | 404 from youtubei (real suggest request is on suggestqueries / different path), not captured | - | JsonFilter has searchSuggestionRenderer rule; unmeasured here |
| get_transcript | 400 (params from the page not accepted unauthenticated), not captured | - | not measured |
| player | not captured | - | processPlayer (endscreen, cards, autoplay) runs only on the embedded ytInitialPlayerResponse, never on /youtubei/v1/player; by code reading |

Comments and transcript: the comment continuations captured contain no card titles (leak table in the oracle output).
Open decision (not changed): with only hideEndscreen/disableAutoplay on (no keyword etc.), wantsJson is false, so no /next JSON strip happens at all; CSS and the autonav click do the work. Adding them to needsJsonFilter would switch the JSON path on for every youtubei answer.
