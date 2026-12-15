# YTFocus 1.54 release notes (DRAFT)

Changes between the previous build and this one. versionCode 64, versionName 1.54.

## Changes
- The mixes toggle hides the mix card the mobile site actually draws. A mix in a signed-out `m.youtube.com` results page is
  `ytm-compact-radio-renderer` (one element, card text "50+ Mix - lofi hip hop radio", three links carrying `list=RD`), and
  the rule named only `ytd-radio-renderer`, `ytd-compact-radio-renderer` and `ytm-radio-renderer`, so the toggle hid nothing
  there. `filters/filters.json` and `app/src/main/assets/injection.css` now name it too. (`tools/css-sync-test.js`,
  `tools/selector-coverage-pin-test.js`)
- The selector audit behind that fix is in `docs/SELECTOR_LIVE_VERIFICATION.md`: 39 of the 69 distinct selector strings were
  seen on a real page, 30 were not, and none were deleted. (`tools/selector-coverage-pin-test.js`)

## Not verified
- Everything above is source and live-page evidence. Nothing in this build was run on a phone.
