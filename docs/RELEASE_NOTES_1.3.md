# YTFocus 1.3 (versionCode 81)

This is the last planned build. It closes the accent rule for keywords, keeps the way back into a Google account on the mobile header, and stops a blocked Short from turning into a blank page. If you are on 1.2, install this over it: it is signed with the same certificate, so Android accepts the update and your settings, keywords and certificate stay.

## Fixes

- **An accented keyword matches its own accents, one way.** `má` no longer matches `ma`, the two spellings of one word with the tone mark on either vowel still match each other, and a keyword written without accents still matches every accented form, so `!mua` skips "mưa". README, `docs/GUIDE.md` and the in-app syntax hint said the rule worked both ways; all four places now say what the matcher does.
- **hideHeader keeps the Sign in button.** On a phone with no Google account the Sign in button sits in the same slot as the Open App button, and hiding the slot hid the only way to sign in. The rule now keys on the Open App anchor and leaves the slot alone; the logo, the page title and the Open App button still go, and the search box and search button stay.
- **A blocked Short stays skipped.** The reel can come back to a blocked Short without ever rendering its title again, and the title match that caught it the first time was then gone. The page now remembers the ids of blocked Shorts for the session and hides a known one with no timer. When the skip cannot move, the wait goes on hidden for at most 10 one-second tries instead of leaving a blank screen; `docs/KNOWN_LIMITS.md` records the limit.
- **Show-only topics filter channel pages.** `showOnChannels` now defaults to on, which is the 2026-12-05 decision: a topic with only Shows still filters channel pages. The default set is 22 switches on and 8 off, out of 30.
- **The JSON reader no longer swallows the real assignment.** An earlier mention of `ytInitialData` in the page could take the place of the assignment that matters, so the filter read the wrong object.
- **The channel name is read after the last "by".** On a video aria-label that lists co-authors, the channel was read from the first name instead of the last one.
- **The proxy and the VPN service start on a free port** and the service's own restart path is the one the app documents, not a fixed port that another app may hold.

## Tests and gates

- **The generated-inputs check runs in the suite.** It found two documents that no longer matched their generators; both are fixed, and the node-check floor moved to the number the tree actually yields (433).
- **The DOM corpus oracle was blind in four places** and now proves it is not.
- **Every gate carries a reason, and the reasons are checked** against the files they name.
- **The topic screens are asserted after the store answers**, not on the held frame that made one test fail on a pull request and pass on a push of the same commit.
- **The TCP window test seeds its client window from the handshake** and waits on the value the loop actually reads, which is what made it fail after 64533 bytes.
- **The accented keyword rule has all three Kotlin fixtures and their JS side in the suite**, and the JS test that checks the Kotlin fixtures is part of the run, not only of CI's compile step.

## Not verified on a phone

The seven phone checks (A1 to A7) in `docs/RC_CHECKLIST.md` are still unverified: everything in this build was checked on the Android 14 emulator, with jsdom, or with JVM tests. Nothing was installed on a physical phone.

## versionCode 81

The per-commit list is generated from the release tag when the release is built, so this file never carries a commit that is not in the APK.
