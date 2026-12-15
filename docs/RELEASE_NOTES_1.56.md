# YTFocus 1.56 release notes (DRAFT)

Changes between the previous build and this one. versionCode 66, versionName 1.56.

## Changes
- The feed spacer (#ytf-fill) can no longer grow without limit. Its height was `need - h`, and a document whose
  `scrollHeight` reads 0 (layout not ready) made `h` negative, so each pass added another 1.5 screens; a test measured
  2700 px against a 1350 px cap. It is now `min(need - h, need)`: the spacer tops the page up to 1.5 screens and never
  more. Still one element, still no pointer events, still removed as soon as nothing is hidden, nudges still bounded to
  6 per round and 20 per page with a real scroll refilling the budget. (`tools/fill-budget-test.js`)
- docs/KNOWN_LIMITS.md now records the two deliberate exceptions to "a hidden thing must not hold space": the spacer
  above, and the Shorts `visibility: hidden` rule, which is the transient skip state on a full-screen player and not a row
  in a list.

## Not verified
- Nothing in this build was run on a phone.
