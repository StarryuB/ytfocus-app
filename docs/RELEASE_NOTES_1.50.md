# YTFocus 1.50 release notes (DRAFT)

Changes between the previous build and this one. versionCode 60, versionName 1.50.

## Changes
- Opening the app for the first time after an install turns the filter on in that same session, with no second open. The home screen used to read the "setup done" flag once at start, so finishing the wizard left the state false and the auto-start branch never ran. (`FirstOpenSessionTest`)
- Leaving a blocked video gives the feed its spacer and the "Hidden by YTFocus filter" line back. The blocked latch stayed set, so later feed pages in the same tab hid cards with no spacer, and an all-filtered feed stayed too short for YouTube to load more. (`tools/fill-after-blocked-test.js`)
- The "Video unavailable" overlay follows the page it was raised for. It clears when the same watch page stops matching, on the title as well as on the channel, and a channel that arrives after the first judgement no longer drops a block the title still justifies. (`tools/watch-overlay-follows-page-test.js`)

## Not verified on a real phone
- All three changes are checked by JVM and node tests on this tree only.

## Build
- RC21 was built from 21a53fc7 on lane/rc19 (versionCode 60, versionName 1.50): APK sha256 `6d4fbe55d5cee5ab45f8e06e0f34bc710769827f7bdf546a915ef4a945c36211`, 3.296.441 bytes, release keystore (cert SHA-256 `ddaa4797c51f2385fd70320979ad6e33e682fa73e61dbb98012c121de1a86818`), debuggable 0, `assets/filters.json` present. Full JVM suite on that commit: 4618 tests, 0 failed, 16 skipped; node checks OK 326.
