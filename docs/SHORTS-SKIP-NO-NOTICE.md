# Skipping a blocked Short draws no notice, by design

The app never inserts an on-screen indicator when it skips a keyword-blocked Short. `checkEmptyNotice()` in
`app/src/main/assets/injection.js` is deliberately empty ("nothing is drawn"), and the skip path only hides the reel
(`html.ytf-skipping ... { visibility: hidden }`), presses the reel's own Next button and un-hides once the next Short
is there. Nothing replaces the blocked container.

Do not go looking for a missing "skipped" toast: there is none, and none is planned. Any wording such as
"đã bỏ qua short bị chặn" belongs to a comparison video's captions, and must sit on the moment of the jump
(measured on the real page 2026-12-14: 143 ms from the blocked Short arriving to the next allowed Short).

Measured on real m.youtube.com through the app proxy (Chromium 154, mobile UA, 2026-12-14, /work/rigmeas/shorts-verify):
- two blocked Shorts met mid-flow: 24 samples at 40 ms, 0 samples with the blocked Short visible; one Next press each;
  no "video unavailable" page on the Shorts path.
- pre-hide fix (same day): the reel's overlay `h1` can stay empty on a slow page, and the pre-hide then waited out its
  2.5 s safety timer with the whole reel invisible (2,492-2,528 ms after every advance). The reveal now accepts any
  source that names the Short (overlay h1, wider title nodes, then `document.title` when it is not YouTube's
  placeholder); re-measured: 121/346/792 ms, with the 2.5 s timer left only for the case where no name exists at all.
