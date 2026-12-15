# Hex pixel parity

YTFocus's screens are held to Hex's own geometry, measured in pixels rather than copied by eye.
`HexPixelParityTest` renders every screen at the size of Hex's published Android screenshot, measures the
same regions on both images with the same code, and fails when a measurement leaves its tolerance.

## The reference

`tools/hexpixel/ref/03-settings.png` is Hex's Android screenshot from the Hex repository
(MIT, (c) 2026 Christopher Langton, github.com/anomalyco/hex, `android/play/screenshots/`). It is
1080x1920 px on a 411.43 dp wide screen, so its density is 2.625 px/dp (420 dpi). That density is derived
from the frame itself: Hex's source puts the card at a 20 dp page margin, and the frame's card is 974 px
wide with 53 px margins, which only closes at 2.625 px/dp.

The frame is Hex's Home page: its title reads "Hex", its status line "Ready", its primary button "Dictate",
and its first row labels "Dictation", "Keyboard", "Privacy", "Experiments".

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
| title / row / status / button size | ink width of the line, against Hex's own size for that role (see below) |
| title / row / button stroke | twice the ink area over the number of ink edges, as a fraction of cap height: this reads weight and does not move with the words |
| page / sheet / ink / quiet / rule | the palette, exact |

Tolerances: geometry ±1 dp (2.6 px on the frame), a corner ±2.5 dp, type ±0.35 sp, stroke ±0.07 of cap.

## Type, measured on the frame's own words

A screen carries different words from the frame ("YTFocus" against "Hex"), and an x-height read off two
different words is not the same measurement on the two sides: the body of "Hex" and the body of "YTFocus"
differ by a pixel or two whatever the font size. So the four type rows are not read off the screens. The
test draws a probe page with the frame's own words and our tokens (title "Hex" at 26 sp SemiBold, status
"Ready" at 14 sp, row labels "Dictation" and "Keyboard" at 16 sp Medium, primary button "Dictate" at 16 sp
SemiBold) and compares it with the frame, same words, same algorithm.

The reading is the ink width of the line, not its height. One pixel of antialiasing on a 120 px word is
0.8%, about 0.2 sp at 26 sp; one pixel of x-height on a 19 px body is 5%, 0.84 sp. The width is what makes
a third of a sp measurable rather than a wish. The x-heights of the same four lines are printed beside the
rows for the record.

Two things the measurement has to survive, both of which it got wrong once:

- Hex draws the app icon before its title and a check mark before its status. A glyph is taller than the
  word beside it, so "the tallest line" picked the icon and the type was read off a logo. The title and the
  status are now the rightmost piece of their band, which is the word on both apps.
- A primary button has rounded corners that show the page colour. Scanning the whole button for
  page-coloured pixels made the "label" the corner. The scan now stays a corner radius inside the edge.

The exact sp values are also pinned in the code by `HexTokensTest` and `HexSpacingGuardTest`; this harness
checks that the same words render at the same size as Hex's.

## What is asserted

Home is the only YTFocus screen Hex publishes a frame of, so Home is held to every metric above, in both
palettes and both languages. Every other screen (Diagnostics, Blocks, Keywords, Topics, Certificate,
Settings, Setup) is held to the invariants that come from that frame wherever the surface exists: the 20 dp
page margin, the card width that follows from it, the 14 dp card corner, the row pitch of a plain-row card,
and the palette. Screens with no card (Setup) simply have no margin or corner to assert, and a page that
draws no rule has no rule colour; those rows are marked `info` or `absent` in the report instead of being
asserted.

Two rows stay `info` on the screens other than Home, on purpose: "block gap" reads the space between the
first two card bands, which on Keywords is a note line between two blocks and on Blocks is a 1 dp rule
inside one card, and "button height" only means something where the screen draws a primary button (Home).
Asserting those elsewhere would pin a coincidence, not a design number.

Cards are found as wide uniform bands whose own colour owns most of the row. Colour frequency alone cannot
find them: on a dark page the 1 dp rules and the off-state of eight switches together out-cover the card
fill, and a page with no card would hand the part to its button.

484 measurements over 8 screens x light/dark x English/Vietnamese run in one test.

## Running it

```
gradle :app:testDebugUnitTest --tests '*HexPixelParityTest'
```

Outputs land in `app/build/hexparity/`:

- `report.md` — every measurement, Hex's value beside ours, the delta, the tolerance and whether it passed
- `<screen>-<lang>-<mode>.png` — the capture each row was read from
- `<screen>-en-light-side-by-side.png` — Hex's frame on the left, that screen on the right, both 1080x1920
- `probe-vs-hex-side-by-side.png` — the same pair for the type probe

CI runs it as part of `gradle testDebugUnitTest`, so a regression in spacing, type or colour is red. The
whole table is printed into the CI log on failure, not just the names of the rows that broke.
