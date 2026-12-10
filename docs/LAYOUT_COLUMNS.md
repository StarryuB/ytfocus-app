# Layout columns at 320 dp

Read from the code, not run, not compiled. Why this file exists: tools/layout-320dp-audit.py measures a string against a column width. A wrong column gives a wrong line count (an earlier run used 200 dp for toggle titles that really get 208 dp, and 256 dp for Setup body text that really gets 288 dp). Each width below is derived from the source line named next to it. The audit is a Pillow estimate of the wrap, not Compose.

## Widths (screen 320 dp)

| Text | Width | Size | Where it comes from |
|---|---|---|---|
| Page content | 288 dp | | Page.kt:48-49: Column widthIn(max 520) fillMaxWidth, padding(horizontal = 16.dp): 320 - 2 x 16 |
| Label straight in the page (Setup body setup_b1 to setup_b5, cert_body, status_none) | 288 dp | 15 sp (HexTokens.BodySp) | SetupScreen.kt:238, CertScreen.kt:76, HomeScreen.kt:543: Label with no extra padding |
| Notes straight in the page on the Certificate screen (cert_remove, cert_cromite_hint, cert_install_failed, cert_export_failed, cert_admin_hint) | 288 dp | 13 sp (NoteSp) | CertScreen.kt:77, :108-113: Label with no horizontal padding |
| The same cert_* notes inside the Setup wizard | 256 dp | 13 sp | SetupScreen.kt:261-266: Label with padding(horizontal = 16.dp). The audit measures the narrower one |
| Card row inner width (Entry, Toggle) | 256 dp | | HexAtoms.kt Entry and Toggle: padding(horizontal = 16.dp) inside a full-width Card: 288 - 2 x 16 |
| Toggle title and its note (t_*) | 208 dp | 15 sp w500 (title), 13 sp (note) | HexAtoms.kt Toggle: row 256 - spacedBy 10 - switch 38 = 208 (RowTitle has weight(1f)) |
| Entry title and note with the chevron value "›" (most Entry rows, and the Attention card rows attn_*) | 256 - 10 - chevron: 237.5 dp at font 1.0, 235.0 at 1.3, 229.1 at 2.0 | 15 sp w500 title, 13 sp note | HexAtoms.kt Entry: the value is a Label at ChevronSp 22 (HexTokens.kt:10) beside RowTitle, spacedBy(10.dp). The chevron width is measured with the Inter font at 22 sp times the font scale (8.5, 11.0, 16.9 dp). When the longest word of the title or note plus 10 plus the value is wider than 256 dp, entryStacks() (HexAtoms.kt) puts the value under the title and the column is 256 dp |
| Entry with a text value (Language, Topics count, Always-on) | 256 - 10 - value, value at most 140 dp, 2 lines | | The same rule with the measured value (min 140 dp). Because stacking triggers whenever the longest word does not fit beside the value, an Entry title or note never breaks mid-word unless one word is wider than 256 dp; a long value costs lines, not a broken word |
| Notes in padded Boxes (attn_proxy, status_ech, HomeNotice lines on Home and Status) | 256 dp | 13 sp | HomeScreen.kt:577-588: Box padding(horizontal = 16.dp) |
| Setup notes (setup_cert_steps*, ca_steps_honor) | 256 dp | 13 sp | Label with padding(horizontal = 16.dp) |
| Topic help notes | 256 dp | 13 sp | TopicsUi.kt:221-232 padding(horizontal = 16.dp) |

Line height is (size + HexTokens.LineExtraSp 5) sp times the font scale (HexAtoms.kt:51-52): 20 dp for 15 sp, 18 dp for 13 sp, before the scale.

## What the audit does with this

- Strings are classed by key prefix first (t_*, attn_*, status_*, vpn_*, setup_bN, cert_body, status_none, cert_remove, cert_cromite_hint), then by length (34 characters or fewer with no newline: Entry title with the chevron value), else note (256 dp). It does not know where a key is really used. When a screen changes, update the class list in the script and this file together.
- Wrapping is greedy on spaces, and also after a hyphen-minus unless a digit follows (Unicode UAX 14 class HY: "Provide a line break opportunity after the character, except in numeric context", https://www.unicode.org/reports/tr14/). The app sets no lineBreak or hyphens in any TextStyle (grep of app/src/main), so Compose uses its default, the platform breaker; Compose's LineBreak page (https://developer.android.com/reference/kotlin/androidx/compose/ui/text/style/LineBreak) describes presets and word-break options but does not name hyphens. That the Android breaker follows UAX 14 for the hyphen was not verified here (no device, no Minikin source read), so a long hyphenated word is measured by its pieces and the result is an estimate. Example: "allow-user-certificates" in cert_cromite_hint splits into "allow-", "user-" and "certificates" (widest piece 0.68 of the 288 dp column at font 2.0), so no mid-word break; if the platform does not break after hyphens it would be 1.05 of the column.
- Strings joined at run time (topic names, last page time) are not measured.
