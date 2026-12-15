| group | selector | live / mix / player matches | hidden after payload |
|---|---|---|---|
| ytf-hide-sidebar | `#secondary` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-sidebar | `#related` | 2 / 2 / 2 | 2 / 2 / 2 |
| ytf-hide-sidebar | `ytd-watch-next-secondary-results-renderer` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-recommended | `ytd-watch-next-secondary-results-renderer #items` | 1 / 1 / 2 | 1 / 1 / 2 |
| ytf-hide-chat | `#chat-container` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-playlist | `ytd-playlist-panel-renderer` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-fundraiser | `#donation-shelf` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-endscreen | `.ytp-modern-videowall-still` | 12 / 12 / 12 | 12 / 12 / 12 |
| ytf-hide-endcards | `.ytp-cards-teaser` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-endcards | `.ytp-cards-button` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-shorts | `ytm-shorts-lockup-view-model` | 0 / 0 / 5 | 0 / 0 / 5 |
| ytf-hide-shorts | `ytd-reel-shelf-renderer` | 0 / 0 / 1 | 0 / 0 / 1 |
| ytf-hide-shorts | `ytm-shorts-lockup-view-model-v2` | 0 / 0 / 5 | 0 / 0 / 5 |
| ytf-hide-comments | `ytd-comments` | 2 / 2 / 2 | 2 / 2 / 2 |
| ytf-hide-comments | `#comments` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-comments | `ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-comments-section"]` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-merch | `ytd-merch-shelf-renderer` | 1 / 0 / 0 | 1 / 0 / 0 |
| ytf-hide-merch | `#offer-module` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-merch | `ytd-engagement-panel-section-list-renderer[target-id^="shopping_panel"]` | 2 / 0 / 0 | 2 / 0 / 0 |
| ytf-hide-videoinfo | `#info-contents` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-videoinfo | `ytd-video-primary-info-renderer` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-videoinfo | `ytd-watch-metadata` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-videoinfo | `ytd-structured-description-content-renderer` | 2 / 2 / 2 | 2 / 2 / 2 |
| ytf-hide-videoinfo | `ytd-engagement-panel-section-list-renderer[target-id="engagement-panel-structured-description"]` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-header | `ytd-masthead` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-self | `.ytf-keyword-hidden` | 0 / 0 / 10 | n/a |
| ytf-hide-actionbar | `ytd-watch-metadata #actions` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-channelbar | `ytd-watch-metadata #owner` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-description | `ytd-watch-metadata #description` | 2 / 1 / 1 | 2 / 1 / 1 |
| ytf-hide-description | `ytd-watch-metadata ytd-text-inline-expander` | 1 / 1 / 1 | 1 / 1 / 1 |
| ytf-hide-comment-avatars | `ytd-comment-view-model #author-thumbnail` | 0 / 0 / 20 | 0 / 0 / 20 |
| ytf-hide-comment-avatars | `ytd-comment-thread-renderer #author-thumbnail` | 0 / 0 / 20 | 0 / 0 / 20 |

Zero matches in all 3 (not mobile-looking):

- ytf-hide-home: `ytd-browse[page-subtype="home"] ytd-rich-grid-renderer`
- ytf-hide-home: `ytd-browse[page-subtype="home"] #contents.ytd-rich-grid-renderer`
- ytf-hide-chat: `ytd-live-chat-frame`
- ytf-hide-chat: `#chat`
- ytf-hide-chat: `ytd-engagement-panel-section-list-renderer[target-identifier="live-chat"]`
- ytf-hide-fundraiser: `ytd-fundraiser-renderer`
- ytf-hide-endscreen: `.ytp-endscreen-content`
- ytf-hide-endscreen: `.endscreen-container` (old name: not in www-player.css any more, only inside the kevlar bundle; the live endscreen nodes are `.ytp-endscreen-content`, `.ytp-videowall-still`, `.videowall-endscreen`. Kept as a fallback, recorded DEAD in docs/SELECTOR-AUDIT.md, checked 2026-12-12)
- ytf-hide-endscreen: `.ytp-pause-overlay`
- ytf-hide-endscreen: `.ytp-videowall-still`
- ytf-hide-endscreen: `.videowall-endscreen`
- ytf-hide-endcards: `.ytp-ce-element`
- ytf-hide-endcards: `.ytp-ce-covering-overlay`
- ytf-hide-endcards: `.ytp-ce-bottom-left-quad`
- ytf-hide-endcards: `.ytp-ce-bottom-right-quad`
- ytf-hide-shorts: `grid-shelf-view-model:has(a[href^="/shorts/"]):not(:has(a[href*="/watch?v="]))`
- ytf-hide-shorts: `ytd-rich-shelf-renderer[is-shorts]`
- ytf-hide-shorts: `ytd-guide-entry-renderer:has(a[title="Shorts"])`
- ytf-hide-shorts: `ytd-mini-guide-entry-renderer:has(a[title="Shorts"])`
- ytf-hide-shorts: `grid-ytd-shorts`
- ytf-hide-shorts: `ytd-shorts`
- ytf-hide-shorts: `yt-tab-shape[tab-title="Shorts"]`
- ytf-hide-comments: `yt-comment-teaser-carousel-item-view-model`
- ytf-hide-comments: `yt-video-metadata-carousel-view-model:has(comments-entry-point-teaser-view-model)`
- ytf-hide-comments: `comments-entry-point-teaser-view-model`
- ytf-hide-mixes: `ytd-radio-renderer`
- ytf-hide-mixes: `ytd-compact-radio-renderer`
- ytf-hide-merch: `ytd-ticket-shelf-renderer`
- ytf-hide-merch: `ytd-ticket-event-renderer`
- ytf-hide-merch: `ytd-offer-module-renderer`
- ytf-hide-notifications: `ytd-notification-topbar-button-renderer`
- ytf-hide-inapt: `ytd-ad-slot-renderer`
- ytf-hide-inapt: `ytd-in-feed-ad-layout-renderer`
- ytf-hide-inapt: `ytd-promoted-sparkles-web-renderer`
- ytf-hide-inapt: `ytd-display-ad-renderer`
- ytf-hide-inapt: `ytd-brand-video-singleton-renderer`
- ytf-hide-inapt: `ad-slot-renderer`
- ytf-hide-explore: `ytd-guide-entry-renderer:has(a[title="Explore"])`
- ytf-hide-explore: `ytd-guide-entry-renderer:has(a[title="Trending"])`
- ytf-hide-explore: `ytd-mini-guide-entry-renderer:has(a[title="Explore"])`
- ytf-hide-explore: `ytd-browse[page-subtype="explore"]`
- ytf-hide-explore: `ytd-browse[page-subtype="trending"]`
- ytf-hide-subscriptions: `ytd-guide-entry-renderer:has(a[title="Subscriptions"])`
- ytf-hide-subscriptions: `ytd-mini-guide-entry-renderer:has(a[title="Subscriptions"])`
- ytf-hide-subscriptions: `ytd-browse[page-subtype="subscriptions"]`
- ytf-disable-annotations: `.annotation`
- ytf-disable-annotations: `.iv-branding`
- ytf-disable-annotations: `yt-annotation`
- ytf-hide-home: `ytd-browse ytd-rich-grid-renderer`
- ytf-hide-subscriptions: `ytd-browse`
- ytf-hide-explore: `ytd-browse`
- ytf-skipping: `shorts-page`
- ytf-skipping: `#player-shorts-container`
- ytf-shorts-check: `shorts-page`
- ytf-shorts-check: `#player-shorts-container`
- ytf-hide-actionbar: `yt-compactify-video-action-bar-view-model`
- ytf-hide-comment-avatars: `comments-entry-point-teaser-view-model avatar-view-model`
- ytf-self: `.ytf-inapt-hidden`

Zero matches in all 3 (mobile-only tokens, 44): not applicable to desktop.
