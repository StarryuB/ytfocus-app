# Keyword leak check on 8 wire captures (leak-oracle.mjs)

Method: take title and channel of every VIDEO_KEYS card, then find those strings in ytInitialData OUTSIDE any VIDEO_KEYS card subtree.
Cards per page (titles/channels): desk-channel 7/1, desk-search 17/15, desk-watch 20/18, mob-search 10/9, mob-watch 12/11; home pages and mob-channel have 0 cards.

| group | where | leaks another card's title? | action |
|---|---|---|---|
| up-next overlay (videoTitle, accessibility label, byline) | playerOverlays...autoplay | yes, desk-watch + mob-watch | fixed in f59655cd |
| own-video strings (videoPrimaryInfo title, videoDetails, titleHeader, subscribe/notification labels, channel URLs) | desk-watch | no: they are the watched video/channel; hits on channel text come from related cards of the same channel | none |
| channel tab titles / URLs ("Playlists", /@blender/...) | desk-channel | no (substring of a short channel name only) | none |
| engagementPanels (Comments, In this video, Transcript, description) | desk-watch 6, mob-watch 5 | no card title found in them in ytInitialData; comments and transcript bodies are fetched later by separate API calls, not in the page data | none |
| chips (chipCloudChipRenderer 6) | desk-search | no | none |
| shelf titles (shelfRenderer, reelShelfRenderer, horizontalCardListRenderer) | mob-channel, mob-watch, desk-search | no card title | none |
| ad/promoted renderers (adSlotRenderer, promotedSparklesWebRenderer, carouselAd...) | 0 in all 8 | n/a (logged-out, no ads in these captures) | none |
| searchSuggestions | not in page data (separate suggest request, JsonFilter already handles searchSuggestionRenderer) | n/a | none |
