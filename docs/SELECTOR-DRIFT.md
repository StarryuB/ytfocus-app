# Selector drift check (public sources), 2026-12-07

Scope: the 61 selectors with only a synthetic fixture (tools/synthetic-gates-test.js). Method: web search for each tag, then fetch of pages that mention it. Not verified against live YouTube. The sources are community scripts and a renderer inventory; their dates are mostly unknown. "Seen" means the tag is used by at least one of them, not that it renders today. filters.json was not changed.

## Seen in public mobile (ytm-*) sources
ytm-rich-grid-renderer, ytm-rich-section-renderer, ytm-feed-nudge-renderer, ytm-radio-renderer, ytm-merch-shelf-renderer, ytm-ad-slot-renderer, ytm-in-feed-ad-layout-renderer, ytm-promoted-sparkles-web-renderer, ytm-expandable-video-description-body-renderer, ytm-watch, ytm-browse. Player classes .ytp-ce-element, .ytp-endscreen-content, .ytp-videowall-still, .ytp-ce-covering-overlay, .ytp-pause-overlay also appear.

## Suspect: no public mention found
- ytm-live-chat-renderer
- ytm-playlist-panel-renderer (the inventory lists ytm-playlist-panel-video-renderer for mobile mix rows, not the panel tag)
- ytm-fundraiser-renderer
- ytm-notification-topbar-button-renderer
- ytm-search-pyv-renderer (ytd-search-pyv-renderer exists in desktop scraping sources only)
- ytm-engagement-panel-section-list-renderer[target-identifier="live-chat"]: public scripts use this tag with target-id="engagement-panel-comments-section", not target-identifier="live-chat"
- .ytp-cards-teaser, .ytp-cards-button, .ytp-ce-bottom-left-quad, .annotation, .iv-branding, yt-annotation: not found in the sources checked (no hit is not proof they are gone)

"No mention" means the tags are rare in public lists, not that they are dead. Dead-looking rows stay harmless (a selector that matches nothing hides nothing). Confirmation needs a real capture of a live chat, a playlist watch page, a fundraiser and a notifications bar.

## Sources
- https://github.com/varshneydevansh/FilterTube/blob/c550c04e/docs/youtube_renderer_inventory.md (renderer inventory; says mobile ad slots are mostly desktop-only tags)
- https://greasyfork.org/en/scripts/488224-control-panel-for-youtube/code
- https://greasyfork.org/en/scripts/578849-youtube-hide-recommended-videos-skip-to-comments/code
- https://greasyfork.org/en/scripts/596567-search-only-youtube/code
- https://greasyfork.org/en/scripts/596100-youtube-declutter/code
- https://greasyfork.org/en/scripts/584921-youtube-mobile-clean-home-hide-shorts-custom-image/code
- https://greasyfork.org/en/scripts/436535-adguard-script-block-youtube-ads/code
- https://gist.github.com/unknownbreaker/95abf11a5924d7aed4795a0f9a304a09
