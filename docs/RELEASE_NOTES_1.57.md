# YTFocus 1.57 release notes (DRAFT)

Changes between the previous build and this one. versionCode 67, versionName 1.57.

## Verified
- A blocked search query no longer takes the page with it. On the m.youtube.com variant where the only match for the results list wraps the whole page (topbar, pivot bar), hiding that container left a white page with no search box and no bottom nav (rig 2026-12-12: "asmr" white, "guitar" on the same build kept both bars). The rule now picks the first match that holds no page chrome and, when there is none, hides the result cards themselves. (`tools/search-qb-chrome-test.js`)

## Not verified
- No device run in this tree yet; the rig run follows the build.
