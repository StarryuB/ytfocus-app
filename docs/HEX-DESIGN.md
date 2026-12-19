# Hex design principles (as YTFocus applies them)

Source (MIT): github.com/anomalyco/hex, `android/app/src/main/java/ly/anoma/hex/HexSettings.kt`, `res/values/colors.xml`, `values-night/colors.xml`, and the four published frames in `android/play/screenshots/` (01-keyboard, 02-dictation, 03-settings = Home, 04-welcome = setup). Items marked [inferred] are our reading, not a quote.

**These numbers are the code's, not a plan.** `HexTokens.kt` holds them and `HexPixelParityTest` measures them back off a rendered screen and off Hex's own 03-settings frame (484 measurements, 8 screens × light/dark × en/vi). A change here without a change there is a bug in one of the two.

## Layout (Hex's own values)
- One column, max width 520 dp, centred. Side margin 20 dp, top 12 dp, bottom 24 dp. Blocks separated by one rhythm: 16 dp. No ad-hoc spacers.
- Header row min 52 dp: 26 sp SemiBold title. Sub-pages: 48 dp back target with a 24 dp arrow, no "Back" text (Hex uses 44 dp; see the differences below).
- The header's right end carries one quiet line where a page has a count to show (Hex's setup: "Step 1 of 3", 15 sp quiet). YTFocus's wizard uses it for "Step 1 of 3" / "Bước 1 trong 3".
- Card: radius 14 dp, flat fill (`sheet`) on `page`, no shadow, no border. Rows inside separated by a 1 dp `rule`, inset 16 dp from the left.
- Row: min 52 dp (56 dp with a switch), 16 dp side padding, 10 dp vertical. Title 16 sp Medium; note 13 sp quiet; **one** trailing element: value 15 sp quiet, or the chevron 22 sp, or a tick, never two.
- Primary action: one full-width ink bar, 52 dp high, radius 14 dp, 16 sp SemiBold. Secondary action: text only, min 48 dp, 15 sp Medium.
- Section caption: 14 sp quiet, 16 dp in, 8 dp above its card.
- Toggle: track 38 × 23 dp, knob 17 dp, 3 dp padding, radius 50%: `ink`/`page` when on, `modifier`/`key` when off, no outline.
- Colour: `ink` #191C20, `quiet` #575E68, `rule` #D9DDE2, `page` #FAFBFC, `sheet` #F0F2F5, `modifier` #CED3DA, `key` #FFFFFF; dark mode is Hex's `values-night` unchanged. One accent only (ink). No colour carries meaning beyond ink vs quiet.
- Type: Inter (variable), line height = size + 5 sp.

## Content (what shows, order, words)
- Home is short: name, one status line (14 sp, check icon when ready), one primary button, then an Attention card only when something needs attention, then two cards of entries. Detail lives one level down.
- Each page has one job. A list longer than a screen is a sub-page, not Home.
- Status is a short fact ("Filter is on"), not an instruction paragraph.
- Words: short, plain, action first. No tagline or helper text where the layout can carry the meaning (also the owner's ui-design preference, 18/11).
- A row's trailing glyph comes from Hex's set only: `›` (opens a page), `✓` (chosen / on), `↗` (leaves the app). A value replaces the chevron; the two never share a row.

## Parity with Hex: same, and the deliberate differences

### Same as Hex
| Item | Value | Where |
|---|---|---|
| Page rhythm | 20 / 12 / 24 dp sides, top, bottom; 16 dp between blocks | Page.kt (HexTokens.PageMarginDp, PageTopDp, PageBottomDp, BlockGapDp) |
| Header row / page title | min 52 dp / 26 sp SemiBold | Page.kt (HeaderMinDp, TitleSp) |
| Row | min 52 dp, 56 dp with a switch, 16 dp sides, 10 dp vertical, title 16 sp Medium | HexAtoms.kt (RowMinDp, ToggleMinDp, RowPadDp, RowTitleSp) |
| Card / primary button radius | 14 dp | HexAtoms.kt Card, BigButton |
| Rule | 1 dp, inset 16 dp from the left | HexAtoms.kt RuleLine |
| Note / value / chevron / caption | 13 / 15 / 22 / 14 sp | HexAtoms.kt (NoteSp, ValueSp, ChevronSp, CaptionSp) |
| Toggle | 38 × 23 dp, knob 17, padding 3, no outline | HexAtoms.kt Toggle |
| Line height | size + 5 sp | HexAtoms.kt Label (LineExtraSp) |
| Primary button | min 52 dp, 16 sp SemiBold | HexAtoms.kt BigButton (ButtonMinDp, ButtonSp) |
| Text input | 16 sp, line height 21, 14 dp vertical padding | HomeScreen.kt, TopicsUi.kt (InputSp, FieldPadDp) |
| Home status line | 14 sp quiet, min 26 dp, check icon 16 dp | HomeScreen.kt (StatusSp) |
| Status row (Home) | a normal Entry (48 dp min, 16 dp side, value then chevron) with "N more", last row of the Attention card, shown only when more than 2 notes are active | HomeScreen.kt Attention card (`pick.more`) |
| Home notes (Attention card) | quiet 13 sp lines, no action: one card under the button, at most 2 rows, tier 1 (stops the filter) before tier 2 (may degrade it); the card is not composed when empty. Evidence notes keep 13 sp quiet text, 8 dp vertical padding | HomeAttention.kt, HomeScreen.kt AttentionRow |
| Certificate page expiry line | "Expires {date}" or "Expiry unknown", 13 sp quiet, one block in the 12 dp page rhythm | CertScreen.kt |
| Blocks page redirect note | one 13 sp note on the "Open Subscriptions as Home" row (4 lines max); the ignored row is only dimmed | HomeScreen.kt BlocksPage |
| Column | max 520 dp | Page.kt |
| Palette | every light and dark token equals Hex | res/values/colors.xml, values-night/colors.xml |

### Different on purpose
| Item | Hex | YTFocus | Where | Why |
|---|---|---|---|---|
| Back target | 44 dp | 48 dp | Page.kt | 48 dp is the Android touch minimum. |
| Title and row labels | Hex: 1 to 2 lines, then an ellipsis; ours: title up to 2 to 4 lines (a typed topic name caps at 2, everything else wraps) | no line cap | Page.kt, HexAtoms.kt RowTitle | At font scale 2.0 a capped line truncates the label instead of wrapping it. |
| Home header | hex mark 27 dp + 10 dp before the title | no mark | HomeScreen.kt | YTFocus is not Hex; it does not carry Hex's logo. The owner kept this on 19/12. |
| Warning text | no such colour | `quiet` (same as every other note) | TopicsUi.kt | Keyword-lint lines read as notes; a second colour would break the one-accent rule. The old `warn` token is gone from use. |

### Rows that carry a value
Hex has an opinion wherever it has a screen, so the rule follows Hex page by page:

- **Home**: every row that opens a page keeps the chevron, with the value 8 dp before it ("21 ›"). Hex's Home is the same: a row that opens something always shows the chevron, because its rows carry no value.
- **Sub-pages** (Topics, Language, Certificate): a row that shows a value shows it alone, the way Hex's "Style → Polished" and "Language → ✓" rows do. `Entry`'s `trailingChevron` is what adds the Home shape; the default stays value-only.

### Inline expanders keep a static `›`
A row that opens its text in place ("Keyword syntax" on the keyword page) keeps the same chevron open and closed: the only visual feedback is the content appearing, and open/closed is carried by `state=` for TalkBack (`a11y_expanded` / `a11y_collapsed`), never by the glyph. This was decided on 19/12 after measuring the row: it is 52.2 dp and does not move between states. Do not "fix" it into a rotating chevron: that adds a second state to keep in sync with `state=` and breaks the one-trailing-element rule.
