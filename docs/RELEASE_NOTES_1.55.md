# YTFocus 1.55 release notes (DRAFT)

Changes between the previous build and this one. versionCode 65, versionName 1.55.

## Changes
- Three toggles that hid nothing on the mobile site now hide the element the page really ships. Measured on the committed
  captures and on live pages (2026-12-12): the sidebar column on mobile is
  `ytm-single-column-watch-next-results-renderer` (hideSidebar had only desktop selectors), the description host is
  `ytm-crawler-description`, and the playlist panel host is `panel-container`, a direct child of `ytm-app`. Each is hidden
  now, counted before and after: column 1 -> 0, description 1 -> 0, panel 1 -> 0. hideSidebar and hideRecommended no longer
  claim the same element: hideRecommended alone hides only the list inside the column and leaves the column visible.
  (`tools/toggle-real-hidden-test.js`)
- disableAnnotations has nothing to do on today's YouTube: annotations were retired in 2019, and 0 of its three selectors
  appear in any committed capture or on the live pages measured. It stays in the UI because Unhook has one, and
  `docs/toggle-status.md` now says it must not be counted as a working toggle.

## Not verified
- Nothing in this build was run on a phone. The counts come from committed captures and live pages, not from a device.
