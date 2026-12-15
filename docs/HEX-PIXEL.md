# Hex pixel parity

YTFocus's screens are held to Hex's own geometry, measured in pixels rather than copied by eye.
`HexPixelParityTest` renders every screen at the size of Hex's published Android screenshot, measures the
same regions on both images with the same code, and fails when a measurement leaves its tolerance.

## The reference

`tools/hexpixel/ref/03-settings.png` is Hex's Android settings screenshot from the Hex repository
(MIT, (c) 2026 Christopher Langton, github.com/anomalyco/hex, `android/play/screenshots/`). It is
1080x1920 px on a 411.43 dp wide screen, so its density is 2.625 px/dp (420 dpi). That density is derived
from the frame itself: Hex's source puts the card at a 20 dp page margin, and the frame's card is 974 px
wide with 53 px margins, which only closes at 2.625 px/dp.

Every capture is rendered at `w411dp-h731dp-420dpi`, which gives 1080x1920 px too, so a value in dp means
the same thing on both sides.

Dark mode has no published Hex frame. Its palette is checked against Hex's own `values-night/colors.xml`
(quoted in the test); its geometry is held to the same numbers as light, which is the point of rendering
both modes.

## What is measured

Each metric is a region measurement, taken in dp at the frame's density:

| metric | how it is read |
|---|---|
| side margin | left edge of the first card |
| card width | width of the first card |
| block gap | background between the first two cards |
| row pitch | distance between the rule lines inside a card |
| card radius | on the card's topmost row, the first filled pixel sits at `left + radius` |
| button height / radius | the biggest ink-filled box |
| title / row / status / button size | cap height of a text line, `cap / 0.727` = sp |
| title / row / button stroke | twice the ink area over the number of ink edges, as a fraction of cap height: this reads weight and does not move with the words |
| page / sheet / ink / quiet / rule | the palette, exact |

Tolerances: geometry ±1 dp (2.6 px on the frame), a corner ±2.5 dp, type ±1.6 sp, stroke ±0.07 of cap.
Type is the loosest because a cap height is read off different words on the two apps and a raster
reading carries about a pixel of antialiasing slack; the exact sp values are pinned by `HexTokensTest`
and `HexSpacingGuardTest`, and the pixel bound catches a whole size step of drift.

## What is asserted

Home is the only YTFocus screen Hex publishes a frame of, so Home is held to every metric above, in both
palettes and both languages. Every other screen (Blocks, Keywords, Topics, Certificate, Settings, Setup) is
held to the invariants that come from that frame wherever the surface exists: the 20 dp page margin, the
14 dp card corner, the row pitch of a plain-row card, and the palette. Screens with no card (Setup) simply
have no margin or corner to assert, and a page that draws no rule has no rule colour; those rows are marked
`info` or `absent` in the report instead of being asserted.

Cards are found as wide uniform bands whose own colour owns most of the row. Colour frequency alone cannot
find them: on a dark page the 1 dp rules and the off-state of eight switches together out-cover the card
fill, and a page with no card would hand the part to its button.

531 measurements over 7 screens x light/dark x English/Vietnamese run in one test.

## Running it

```
gradle :app:testDebugUnitTest --tests '*HexPixelParityTest'
```

Outputs land in `app/build/hexparity/`:

- `report.md` — every measurement, Hex's value beside ours, the delta, the tolerance and whether it passed
- `<screen>-<lang>-<mode>.png` — the capture each row was read from
- `home-en-light-side-by-side.png` — Hex's frame on the left, YTFocus on the right, both 1080x1920

CI runs it as part of `gradle testDebugUnitTest`, so a regression in spacing, type or colour is red.
