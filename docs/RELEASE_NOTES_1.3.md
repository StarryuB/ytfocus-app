# YTFocus 1.3 (versionCode 81)

This is the last planned build. It closes the accent rule for keywords, keeps the way back into a Google account on the mobile header, stops a blocked Short from turning into a blank page, and says when a keyword line cannot block anything. If you are on 1.2, install this over it: it is signed with the same certificate, so Android accepts the update and your settings, keywords and certificate stay.

## What changes behaviour

Three things behave differently from 1.2. Each one is a decision, not a bug fix:

- **A Show-only topic now filters channel pages too.** `showOnChannels` defaults to on, so if you never touched that switch a Show-only topic now also filters channel pages by the topic's channel list: before this build only the home feed and search were filtered, and channel pages were left alone. Anyone who has set the switch keeps their own value; only a fresh install, or someone who never touched it, gets the new default.
- **A `!` before punctuation is part of the phrase.** `=a !nba !^` keeps `a` as the phrase and `nba` as the exclusion instead of swallowing the whole tail, and the box now warns when a line cannot block anything. Emoji variant selectors are ignored when comparing, so `=Đồng❤` matches `Đồng❤️`.
- **Home rows end in a "›" again**, and the setup wizard shows "Step 1 of 3" in its header instead of three progress bars. A new Home row appears while there is no keyword, no topic and no channel list, and disappears once there is one.

## New

- **The keyword box says when a line blocks nothing.** A line that cannot hide anything now gets a warning under the box: a `!` that ended up inside a phrase, or a line with nothing left after its markers (`=`, `^`, `!` on their own). The note about a line that only has exclusions no longer claims the line is dropped, because with the bang rule below it usually is not.
- **Show-only topics filter channel pages.** `showOnChannels` now defaults to on, which is the 2026-12-05 decision: a topic with only Shows still filters channel pages. The default set is 22 switches on and 8 off, out of 30. Only a fresh install or someone who never touched that switch gets the new default; anyone who has ever set it keeps their own value.
- **The bundled filter list ships as version 19**, the same bytes as the published list.

## Fixes

- **An accented keyword matches its own accents, one way.** `má` no longer matches `ma`, the two spellings of one word with the tone mark on either vowel still match each other, and a keyword written without accents still matches every accented form, so `!mua` skips `mưa`. README, `docs/GUIDE.md` and the in-app syntax hint said the rule worked both ways; all four places now say what the matcher does.
- **A bang is an exclusion only before a letter or a digit.** `=a !nba !^` now keeps `a` as the phrase and `nba` as the exclusion, instead of turning the whole tail into the phrase. A bang followed by punctuation is part of the phrase.
- **Emoji variant selectors are ignored when comparing.** `=Đồng❤` matches `Đồng❤️` and the other way round, in both the page script and the app's own matcher.
- **A keyword pasted from a PDF is no longer cut.** The box measured its 200-character limit on raw characters, so Vietnamese text pasted in decomposed form counted twice per accented letter and lost visible characters; the same string is 153 characters composed and 209 decomposed. The box now composes the text before it measures or stores it.
- **hideHeader keeps the Sign in button.** On a phone with no Google account the Sign in button sits in the same slot as the Open App button, and hiding the slot hid the only way to sign in. The rule now keys on the Open App anchor and leaves the slot alone; the logo, the page title and the Open App button still go, and the search box and search button stay.
- **A blocked Short stays skipped.** The reel can come back to a blocked Short without ever rendering its title again, so the page now remembers the ids of blocked Shorts for the session and hides a known one with no timer. When the skip cannot move, the wait goes on hidden for at most 10 one-second tries instead of leaving a blank screen; `docs/KNOWN_LIMITS.md` records the limit.
- **The JSON reader no longer swallows the real assignment.** An earlier mention of `ytInitialData` in the page could take the place of the assignment that matters, so the filter read the wrong object.
- **The channel name is read after the last "by".** On a video aria-label that lists co-authors, the channel was read from the first name instead of the last one.
- **The proxy and the VPN service start on a free port**, and the service's own restart path is the one the app documents, not a fixed port that another app may hold.

## Look

- **Home rows end in a chevron.** All eight rows that open a page show their value, then a "›". It is a separate glyph, so TalkBack reads the value and not the arrow.
- **The wizard shows "Step 1 of 3" in its header** instead of three progress bars, and keeps it spoken.
- **Topics rows use the same glyphs**: "✓" for the chosen preset, "›" for the rows that open a page.

## Tests and gates

- **The generated-inputs check runs in the suite.** It found two documents that no longer matched their generators; both are fixed, and the node-check floor moved to the number the tree actually yields (434).
- **The DOM corpus oracle was blind in four places** and now proves it is not.
- **Every gate carries a reason, and the reasons are checked** against the files they name.
- **A dead report came back to life and was registered**: the keyword-box edge-input report had stopped working when a region of the page script was renamed, and nothing ran it. It runs now, and it is recorded that the matcher was asked in one form instead of two, which had made every accented keyword look broken in that report.
- **The topic screens are asserted after the store answers**, not on the held frame that made one test fail on a pull request and pass on a push of the same commit.
- **The TCP window test seeds its client window from the handshake** and waits on the value the loop actually reads, which is what made it fail after 64533 bytes.
- **The keyword oracle was two rules behind.** `tools/fuzz/ref.py` gained the bang rule and the variant-selector rule; the 30000-case fixture was regenerated from the generator, 646 expected answers changed, and the Kotlin and JS matchers now agree with it.

## Not verified on a phone

The seven phone checks (A1 to A7) in `docs/RC_CHECKLIST.md` are still unverified: everything in this build was checked on the Android 14 emulator, with jsdom, or with JVM tests. Nothing was installed on a physical phone.

## versionCode 81

The per-commit list is generated from the release tag when the release is built, so this file never carries a commit that is not in the APK.
