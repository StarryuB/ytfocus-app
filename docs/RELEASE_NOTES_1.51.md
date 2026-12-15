# YTFocus 1.51 release notes (DRAFT)

Changes between the previous build and this one. versionCode 61, versionName 1.51.

## Changes
- Opening the app for the first time after an install turns the filter on in that same session, with no second open. The home screen used to read the "setup done" flag once at start, so finishing the wizard left the state false and the auto-start branch never ran. (`FirstOpenSessionTest`)
- Leaving a blocked video gives the feed its spacer and the "Hidden by YTFocus filter" line back. The blocked latch stayed set, so later feed pages in the same tab hid cards with no spacer, and an all-filtered feed stayed too short for YouTube to load more. (`tools/fill-after-blocked-test.js`)
- The "Video unavailable" overlay follows the page it was raised for: it clears when the same watch page stops matching on the title as well as on the channel, a channel that arrives after the first judgement does not drop a block the title still justifies, and a channel that never matched does not hold the overlay up once the title that did match stops matching. (`tools/watch-overlay-follows-page-test.js`)

## Not verified on a real phone
- All three changes are checked by JVM and node tests on this tree only.

## Build
- RC22 is built from 03228dd32ebbbb2f0882faffd5a70e01eb3c084b on lane/rc19. APK `ytf-rc22-03228dd3-release.apk`,
  sha256 `458a15ae1ac85f024e8d9eb8aa4f1ff6d4197bb3fd8ace3ab3a8f0f340543211`, 3.296.689 B, versionCode 61 / versionName 1.51.
