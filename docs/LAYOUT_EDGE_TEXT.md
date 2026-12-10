# Layout edge text: RTL, numbers, long names

Read from the code, not run, not compiled, not checked on a device. Sizes are the Pillow estimate of tools/layout-320dp-audit.py (columns: docs/LAYOUT_COLUMNS.md).

## RTL and locale

| Question | Answer from the code | Source |
|---|---|---|
| Does the app run in an RTL layout? | No. The manifest has supportsRtl="true", but the app only has English and Vietnamese resources and forces its own locale: L10n.wrap sets the Configuration locale to "en" or "vi" (anything else stored reads as English). Both are left to right, so the layout direction is always LTR, also on an Arabic or Hebrew phone | AndroidManifest.xml:28, L10n.kt (supported, wrap) |
| Is there any layoutDirection, textDirection or mirroring code? | None (grep of app/src/main/java) | |
| Back arrow ic_back | A plain vector, no autoMirrored. Irrelevant while the layout is always LTR; it would point the wrong way in an RTL layout | res/drawable/ic_back.xml |
| The chevron "›" in Entry values | A text glyph (U+203A), not a drawable. Unicode lists it as bidi-mirrored with U+2039 (BidiMirroring.txt), so it would be drawn as "‹" only inside a right-to-left text run. In a Latin value it stays "›" | HexAtoms.kt Entry, https://www.unicode.org/Public/UCD/latest/ucd/BidiMirroring.txt |
| Digits | Latin digits in en and vi. Counts come from %d in strings.xml and plurals (getQuantityString), formatted in the forced locale; %d has no thousands separator, so 1234 shows as "1234" (not "1,234") in both languages. No NumberFormat in ui/. The largest count is 2000 keyword lines (KeywordText.MAX_LINES), so at most 4 digits | ui/*.kt grep, KeywordText.kt:13 |
| An "ar-test" pseudo-locale | Not reachable: L10n.current() only returns "vi" or "en" | L10n.kt |

Not determined: how Compose lays out a topic or channel name written in an RTL script (Hebrew, Arabic) inside an LTR layout. The name is plain text in an Entry title, so the run itself is shaped right to left by the text engine, while the row stays LTR. Needs a screenshot.

## Long and unusual names

| Case | Limit in the code | What happens at 320 dp |
|---|---|---|
| Topic name | 200 code points (Topics.MAX_NAME_CHARS, capCp), line breaks and tabs become one space (KeywordText.cleanName) | Entry title, no line cap (RowTitle uses lines = Int.MAX_VALUE), so the full name wraps. Column 237.5, 235.0, 229.1 dp at font 1.0, 1.3, 2.0 (a chevron value). Estimate for a 200-character name made of short words: 7, 9 and 14 lines. Nothing is cut with an ellipsis |
| A name with no spaces (40 "W") | same | wraps by character: 3, 4 and 6 lines at 1.0, 1.3, 2.0. Entry puts the value under the title when the longest word does not fit beside it (entryStacks), so the title then gets 256 dp |
| Emoji and ZWJ sequences | counted in code points, not glyphs | Not measured: Inter has no emoji, so the width comes from a fallback font. A long ZWJ sequence is one glyph on some fonts and several on others. Not determined |
| Channel names | 200 characters per line (KeywordText.MAX_LINE_CHARS), shown only inside the multi-line text box, which scrolls inside itself (maxLines 6 in Topics, 12 in Keywords) | no ellipsis; the box scrolls |
| The deleted-topic row ("Topic deleted: name" with Undo) | name from displayName, the same 200 cap | the title wraps; value "Undo" or "Hoàn tác" stays beside it at 140 dp or less |
