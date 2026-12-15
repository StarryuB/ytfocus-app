# Captures wanted

Real page captures that would turn "no real element" toggles into REAL evidence (see `tools/toggle-evidence.js`, `docs/toggle-status.md`). Only captures that need NO login are listed as doable. Captures that need a signed-in account are listed at the end as not done.

## How to capture (no login)

Run it as a rig job: follow the lock and start/end rules in `docs/RIG_RUNBOOK.md`. The steps below are read from `tools/rig-cdp.js`, not run.

1. Use a browser tab that is NOT filtered by the app (VPN off or app stopped), so the DOM has no injected `#ytf-css` style or config script. If a capture does contain them, strip them before committing, as `tools/toggle-evidence.js` readers expect page markup only.
2. Connect with `tools/rig-cdp.js` (`conn`, `nav`, `ev`). It opens its own tab, so the user's tabs are left alone. It reads the DevTools port from `CDP_PORT` (default 9341, the same default as `tools/rig/cdp-common.sh` and the forward in `docs/RIG_RUNBOOK.md`).
3. `nav(c, url)` waits 9 s. For lazy parts (comments, guide) call `ev` to scroll or click, wait, then dump.
4. Dump the live DOM, not the page source: `ev(c, 'document.documentElement.outerHTML')`. Runtime elements (player overlays, hydrated comments, the open guide) exist only in the live DOM.
5. Save as `<name>.html`, gzip it, and put it in `tests/dom-regression/fixtures/`. Add an entry to `tests/dom-regression/fixtures/fixture-meta.json` with `url` and `title`.
6. Run `node tools/toggle-evidence.js --print` and `node tools/toggle-status-test.js` to see whether the toggle moved from NONE or SYNTH to REAL. Report what changed. If it did not, say so.
7. Remove personal data before commit. These pages are anonymous, but check for the account or location strings anyway.

## Table (no login needed)

| Toggle | Page to capture | How | File name in `tests/dom-regression/fixtures/` |
|---|---|---|---|
| hideEndcards | Desktop watch page of a long public video that has end cards | Play it, seek to the last 20 s, wait for `.ytp-ce-element`, dump | `watch-endcards-desktop.html.gz` |
| hideDescription | Desktop watch page, hydrated | Open a public video, wait for `ytd-watch-metadata`, dump | `watch-hydrated-desktop.html.gz` |
| hideDescription | Mobile watch page, hydrated | Same on `m.youtube.com/watch?v=<id>`, wait for the description body element, dump | `watch-hydrated-mobile.html.gz` |
| filterComments | Watch page after comments load (mobile and desktop) | Scroll to the comment section, wait until comment items exist, dump | `watch-comments-loaded-mobile.html.gz`, `watch-comments-loaded-desktop.html.gz` |
| hideChat | Public live stream with chat (desktop, mobile) | Only if a public live stream with chat is up when capturing. Dump after the chat frame appears | `watch-livechat-desktop.html.gz`, `watch-livechat-mobile.html.gz` |
| hideExplore | Desktop home with the guide drawer open | Open `youtube.com`, click the menu button, wait for guide entries, dump. Also `youtube.com/feed/explore` and `/feed/trending` if they still load | `home-guide-open-desktop.html.gz`, `feed-explore-desktop.html.gz` |
| hideMerch | Public channel Store tab or a watch page with a shopping shelf | Only if a public channel with merch exists. Dump after the shelf renders | `channel-store.html.gz` |
| hideFundraiser | Public channel or watch page with a fundraiser | Only if a public one is found. Dump after it renders | `watch-fundraiser.html.gz` |

If no public page with the feature is found, record that in the report and do not add a file.

## Not done, needs an account

These cannot be captured anonymously. Not done, needs an account:

- hideNotifications: logged-in top bar (desktop and mobile).
- hideMoreFromYouTube: logged-in desktop guide, bottom section.
- hideMixes: a Mix card. Mix links exist in search captures but no mix renderer is seen anonymously. The selectors stay unchanged.
- hideEndscreen, disableAnnotations: not wanted. disableAnnotations is probably dead on current YouTube.
- redirectHomeToSubs, showOnChannels: behaviour toggles with no element to capture.

For a signed-in capture use a test account and `tools/capture-signedin.mjs` (see `tools/capture-home.md`). Nobody's personal account is used.

## Captured 2026-12-14 (cloud Chrome, signed out, US)

Two captures that were listed as missing are now in `tests/dom-regression/fixtures/`, so their toggles no longer rest on guesses:

- `search-ads-desktop.html.gz` (https://www.youtube.com/results?search_query=best+laptop+deals): real rendered ads, 5 `ytd-ad-slot-renderer`, 5 `ytd-in-feed-ad-layout-renderer`, 2 `ytd-search-pyv-renderer`, 5 "Sponsored" labels, 17 ad click links. Measured by `tools/inapt-sweep.js`.
- `watch-mix-real-desktop.html.gz` (https://www.youtube.com/watch?v=jfKfPfyJRdk&list=RDjfKfPfyJRdk): a real Mix. It renders as ONE `ytd-playlist-panel-renderer` and has no `ytd-radio-renderer` / `ytd-compact-radio-renderer` at all, which is why hideMixes is now gated on the `list=RD` URL. Measured by `tools/playlistmerch-sweep.js`.

Both are markup only: scripts, styles, iframes, `img src`, href query strings and the masthead account area were stripped, and the files hold no name, phone, email or avatar URL.

## Not measurable without a signed-in session (2026-12-14)

hideChat and hideNotifications were attempted on real pages in the cloud browser, signed out:

- https://www.youtube.com/live/jfKfPfyJRdk and https://www.youtube.com/live/21X5lGlDOfg, both fully loaded: 0 elements matching `ytd-live-chat-frame`, `ytm-live-chat-renderer`, `#chat`, and no chat button in the page. The chat is not mounted for a signed-out desktop viewer.
- The only "notification" element on those pages is `ytd-subscription-notification-toggle-button-renderer-next` (the bell next to Subscribe), not the topbar inbox the rule targets.

So both toggles need a signed-in test account (never the owner's account) before a capture and a measurement exist.
