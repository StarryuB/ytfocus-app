# Unkeyed video cards in real ytInitialData (wire captures 2026-12-07)

Oracle: `node unkeyed-cards.mjs DIR [all]` lists every object with videoId / watchEndpoint under a *Renderer/*ViewModel key, whether the key is in JsonFilter.VIDEO_KEYS, and whether the subtree is dropped wholesale (OLD rules vs this lane). Desktop pages are on rig-a (/data/ytfocus/wire-captures); mobile are fixtures/wire.

| page | key | count | in VIDEO_KEYS | dropped OLD | dropped NEW | verdict |
|---|---|---|---|---|---|---|
| desk-watch / mob-watch | endScreenVideoRenderer | 12 / 12 | yes | 12 / 12 (stripEndScreen, hideEndscreen default on) | same | filtered (walk, if hideEndscreen off) |
| desk-watch | playerOverlayAutoplayRenderer | 1 | NO | 0 | 1 | GAP: only contents.*.autoplay was stripped; the overlay "Up next" card (videoTitle, byline, videoId) stayed and was never keyword-judged |
| mob-watch | playerOverlayAutoplayRenderer | 1 | NO | 0 | 1 | same |
| mob-watch | slimVideoMetadataSectionRenderer | 1 | NO | 0 | 0 | the video being watched (title/channel of the page itself), not a suggestion: left alone |
| desk-search | macroMarkersListItemRenderer | 42 | NO | 0 | 0 | chapters inside a result videoRenderer: leave with the parent card |
| all | videoRenderer, lockupViewModel, videoWithContextRenderer | 17, 8/20, 10/12 | yes | - | - | filtered by walk |

Keyword in JSON but hidden in DOM (.ytp-modern-videowall-still): with hideEndscreen on the JSON endScreen is removed, so no keyword remains; with it off, endScreenVideoRenderer is walked and a blocked card is removed from the data.
Kotlin NOT COMPILED, NOT RUN.

## Every object with "videoId", any key name (videoid-all.mjs, 8 wire captures)
COVERED = has an ancestor in VIDEO_KEYS (walk filters it). UNCOVERED rows, all of them carry no card title/channel except the two marked:
- playerOverlayAutoplayRenderer 1+1 (desk-watch, mob-watch): has title+channel. FIXED in f59655cd (overlay strip/judge).
- slimVideoMetadataSectionRenderer 1 (mob-watch): the page video itself. Leave.
- sets.autoplayVideo.watchEndpoint 1+1, currentVideoEndpoint 1+1, buttonRenderer.navigationEndpoint (overlay nextButton) 1+1, webPrefetchData.navigationEndpoints.watchEndpoint 3 (desk-watch): bare watchEndpoints, no text. autoplayVideo is stripped by disableAutoplay; the rest cannot be keyword-judged.
- likeEndpoint.target 4-6 per watch page, signInEndpoint.nextEndpoint.watchEndpoint 4-6, offlineVideoEndpoint / getDownloadActionCommand 1-2 (desk-watch), slimMetadataToggleButtonRenderer.target 2 (mob-watch): endpoints of the watched video, no text.
