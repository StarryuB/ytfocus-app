# Hex design principles (extracted for YTFocus)

Source (MIT): github.com/anomalyco/hex, android/app/src/main/java/ly/anoma/hex/HexSettings.kt and res/values/colors.xml, themes.xml (branch dev). Items marked [inferred] are my reading, not a quote.

## Layout (from code, exact numbers)
- One column, max width 520 dp, centered. Side margin 20 dp, top 12 dp, bottom 24 dp. Blocks separated by one rhythm: 16 dp. No ad-hoc spacers.
- Header row min 52 dp: 26 sp SemiBold title (max 2 lines, marked as heading). Sub-pages: 44 dp back target with a 24 dp arrow, no "Back" text.
- Card: radius 14 dp, flat fill (#F0F2F5) on page (#FAFBFC), no shadow, no border. Rows inside separated by a 1 dp rule inset 16 dp from the left.
- Row: min 52 dp (56 dp with a switch), 16 dp side padding, 10 dp vertical. Title 16 sp Medium; note 13 sp quiet, max 2 lines. Value at right, quiet, chevron 22 sp.
- Primary action: one full-width ink bar, 52 dp high, radius 14 dp. Secondary action: text only, min 48 dp, 15 sp Medium.
- Section caption: 14 sp quiet, 16 dp in, 8 dp above its card.
- Colour: ink #191C20, quiet #575E68, rule #D9DDE2; one accent only (ink). No colour for meaning other than ink vs quiet.
- Type: Inter, line height = size + 5 sp.

## Content (what shows, order, words)
- Home is short: name, one status line (14 sp, check icon when ready), one primary button, then 2 to 4 entries. Detail lives one level down (sub-pages), not on Home. [inferred from Page enum in HexSettings.kt: Home, Labs, Keyboard, Feedback, Licences ...]
- Each page has one job. A list longer than a screen is a sub-page, not Home.
- Status is a short fact ("Ready"), not an instruction paragraph.
- Words: short, plain, action first. No tagline or helper text where the layout can carry the meaning (also the owner's ui-design preference, 18/11).
- Setup: one step per screen, one action. [inferred; Hex README: "Get started", fixed progress, Retry on failure]

## Applied to YTFocus
Home = name, status ("Filter is on/off"), primary button, an Attention card only when something needs attention (see below), then two cards of 3 entries (Hide page elements, Block by keyword, Topics; Certificate, Always-on VPN, Language). Toggles, keywords, certificate, language each on their own page. Wizard: one task per screen, action title, one sentence, one button, 4-bar progress.

## Parity with Hex: same, and deliberate differences

Checked statically against Hex dev (HexSettings.kt, WordsSettings.kt, WordsSheet.kt, MainActivity.kt, values and values-night colors.xml). Files are in `app/src/main/java/com/ytfocus/app/ui/`; the Where column names the file and the function or constant, not a line number (lines drift). Token values live in `HexTokens.kt`.

### Same as Hex
| Item | Value | Where |
|---|---|---|
| Card and primary button radius | 14 dp | HexAtoms.kt Card, BigButton (HexTokens.CardRadiusDp) |
| Primary button | min 52 dp, 16 sp SemiBold, line height size+5 | HexAtoms.kt (ButtonMinDp, ButtonSp) |
| Line height | size + 5 sp | HexAtoms.kt Label (LineExtraSp) |
| Section caption | 14 sp, 16 dp in, 8 dp above card | Page.kt (CaptionSp) |
| Row note | 13 sp quiet | HexAtoms.kt (NoteSp) |
| Row value / chevron | 15 sp / 22 sp | HexAtoms.kt (ValueSp, ChevronSp) |
| Home status line | 14 sp, min 26 dp | HomeScreen.kt (StatusSp) |
| Text input | 16 sp, line height 21, vertical padding 14 dp | HomeScreen.kt; TopicsUi.kt (InputSp, FieldPadDp) |
| Toggle size | 38 x 23 dp, knob 17, padding 3 | HexAtoms.kt |
| Column | max 520 dp | Page.kt |
| Back arrow icon | 24 dp | Page.kt |
| Colours | every light and dark token equals Hex (page, sheet, ink, quiet, rule, modifier, key) | res/values/colors.xml, res/values-night/colors.xml |
| Empty and status text | plain muted Label, no line cap | HomeScreen.kt (BodySp) |

### Different on purpose
| Item | Hex | YTFocus | Where | Why |
|---|---|---|---|---|
| Side margin | 20 dp | 16 dp | Page.kt | the owner asked for compact (Dec 4, "bu qua" at 8:06 PM). Group B kept compact. |
| Top / bottom margin | 12 / 24 dp | 8 / 16 dp | Page.kt | Same. |
| Gap between blocks | 16 dp | 12 dp | Page.kt | Same. |
| Header row | min 52 dp | min 48 dp | Page.kt | Same. |
| Page title | 26 sp | 22 sp | Page.kt | Same. |
| Row height | min 52 dp, 56 dp with a switch, 10 dp vertical | min 48 dp, 8 dp vertical | HexAtoms.kt | Same. 48 dp is also the Android touch target minimum. |
| Default Label size | 16 sp | 15 sp | HexAtoms.kt | Same. Notes, captions, inputs and buttons use Hex sizes. |
| Back target | 44 dp | 48 dp | Page.kt | Touch target minimum. |
| Toggle off state | knob in key colour, no outline | knob in quiet colour plus a 1.5 dp quiet outline | HexAtoms.kt | The Hex off track (modifier) is 1.34:1 on sheet in light and 1.73:1 in dark, under the 3:1 needed for a control. The quiet outline is 5.84:1 and 7.48:1. Locked by A11yNightContrastTest. |
| Warning colour | none | warn (#9A4A12 light, #E0A060 dark) for keyword typing warnings | TopicsUi.kt | The warning must differ from quiet text. Contrast 5.57 to 8.30 on both backgrounds. |
| Setup paragraph | Detail, 16 sp, no line cap | 15 sp, no line cap | SetupScreen.kt (BodySp) | Compact default. The old 13 sp with 3 lines clipped text at a large system font. |
| Setup layout | Heading 34 sp, 24 dp margin, step rows in a card, 64 dp top row | PageScaffold title, four progress bars, one BigButton per step | SetupScreen.kt | One action per screen, same compact page as the rest of the app. |
| Title and entry lines | 1 to 2 lines | title up to 2 to 4 lines | HexAtoms.kt RowTitle (no line cap) | Large system fonts wrap instead of truncating. |
| Home | logo and status row | no logo | HomeScreen.kt | Compact. |
| Status row (Home) | no equivalent | a normal Entry (48 dp min, 16 dp side, chevron) with "N more", last row of the Attention card, shown only when more than 2 notes are active | HomeScreen.kt Attention card (`pick.more`) | Same row atom as every other entry. The Status page itself opens from it; it lists every note. |
| Home notes (Attention card) | quiet 13 sp lines, no action | one card under the button, at most 2 rows, tier 1 (stops the filter) before tier 2 (may degrade it); the card is not composed when empty. Cert, Always-on and system limits are tappable rows; evidence notes (NO_PAGES, CANARY, PRIVATE_DNS, NOTIF_OFF) keep 13 sp quiet text, 8 dp vertical padding | HomeAttention.kt, HomeScreen.kt AttentionRow | Home keeps only what needs attention (the owner dislikes helper text). Plain facts (tier 3) live on Status. |
| Certificate page expiry line | no equivalent | "Expires {date}" or "Expiry unknown", 13 sp quiet, one block in the 12 dp page rhythm | CertScreen.kt | Shows the date instead of a day count. No extra spacing. |
| Blocks page redirect note | no equivalent | one 13 sp note on the "Open Subscriptions as Home" row (4 lines max); the ignored row is only dimmed | HomeScreen.kt BlocksPage | One note instead of one per ignored row. |

### Contrast (computed, WCAG)
All text pairs pass 4.5:1 in both palettes: ink/page 16.50 light, 17.20 dark; quiet/page 6.32, 8.84; quiet/sheet 5.84, 7.48; warn/sheet 5.57, 7.02. Rule lines and the card edge (sheet on page, 1.08 light, 1.18 dark) are decorative and match Hex.
