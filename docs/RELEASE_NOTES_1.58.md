# YTFocus 1.58 release notes (DRAFT)

Changes between the previous build and this one. versionCode 68, versionName 1.58.

## Verified
- A blocked video shows "Video unavailable" again instead of a blank page. m.youtube.com enforces Trusted Types, so the icon's innerHTML write threw after the page had already been hidden and before the overlay was added: body had 121 children, none visible, no overlay (measured 2026-12-12 in Chromium with a mobile user agent on m.youtube.com). The icon is now built with createElementNS/setAttribute, the page is hidden only after the overlay is in the DOM, and sweep() is wrapped in a try/catch that logs the error instead of dropping every later stage silently. (`tools/tt-overlay-test.js`)

## Not verified
- No device run in this tree yet; the rig run follows the build.
