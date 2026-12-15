# YTFocus 1.52 release notes (DRAFT)

Changes between the previous build and this one. versionCode 62, versionName 1.52.

## Changes
- The "Video unavailable" overlay's state is written once, when the overlay goes from down to up, and never rewritten while it is up. A sweep or a page mutation that still matches used to call the raise path again, and by then the page title was the overlay's own "Video unavailable" placeholder, so the raise recorded the placeholder as the page title and dropped the side that had actually matched. The overlay then came off a page whose real title still matched, because only the channel was left to decide. The keep/clear decision now only reads the state captured at the transition, and a re-raise returns early without touching it. (`tools/watch-overlay-follows-page-test.js`)

## Not verified on a real phone
- The change is checked by node tests that drive the real injection script in jsdom, plus the JVM suite on this tree.

## Build
- RC23 is built from 862728272a31ca6b120891508b3253e454fa8487 on lane/rc19. APK `ytf-rc23-86272827-release.apk`,
  sha256 `e2d4c948dc388ce265e9f82251ea7341097dc360cea3c644a1a3279e1a4b538d`, 3.296.905 B, versionCode 62 / versionName 1.52.
