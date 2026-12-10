# Home, Certificate, Setup, Settings, Topics: long text, cut text, touch targets

Measured with `tools/vi-largefont-measure.py` (Pillow and the app's font, font scale 1.3 and 2.0, 360 and 320 dp, Vietnamese and English) and read from the code. Nothing was compiled or run, and nothing was checked on a device. The measure is an estimate of Compose's text layout (about one line of error on long notes). The Status and Keywords pages are in docs/TEXT_OVERFLOW_MODEL.md.

## Where text can be cut

A text is cut only if its Label has a finite `lines`, or the code turns wrapping off. Searching all screen files:

| Place | Cap | What it holds |
| --- | --- | --- |
| `Entry` value (`HexAtoms.kt`) | `lines = 2`, `widthIn(max = 140.dp)`, ellipsis | "›", "✓", "+", counts, language names, "Đang bật" |
| Home status mark | `lines = 1` | the single character "!" |
| Keywords box | `maxLines = 12`, scrolls inside | user text |
| Topic name field | `singleLine`, scrolls sideways | user text (a name; see below) |
| Topic text boxes | `maxLines = 6`, scroll inside | user text |

Everything else (page title, row title and note, notices, buttons, Action, Section captions, setup and certificate texts) wraps with no cap. There is no `softWrap = false`, no `horizontalScroll` and no fixed text width. A text over its policy cap only makes the page taller; the page scrolls.

## Measured

- Entry values: every value (language names, always-on, `topics_only`, `status_n_more`, Undo, "off") fits in 2 lines at 140 dp in all 8 size and language combinations. None ends in an ellipsis.
- Home notices over their policy cap of 5 lines at 2.0 on 320 dp: `home_canary` 6, `home_no_pages_warn` 6 (VI 7), `home_private_dns_strict` 6 (VI 7). They wrap, nothing is cut.
- Setup: `setup_b4` needs 4 lines at 2.0 against the policy 3. The step lists are the longest texts in the app: `setup_cert_steps_14` is 17 lines in English and 19 in Vietnamese at 2.0 on 320 dp. All wrap.
- Certificate page lines and notes wrap as on Setup (same labels).
- Topics: a topic name of 40 characters with no space wraps by character in the list row and in the Undo row (5 lines at 2.0, 320 dp). It is never cut. The name field is one line and scrolls sideways, so at 2.0 only part of a long name shows while typing.
- Undo row (`filters_reset_done`, `topic_deleted`): the title takes 4 lines in Vietnamese at 2.0 on 320 dp beside "Hoàn tác"; the value fits in 1 line.

## Touch targets

Entry, Toggle, Action, the topic fields and the page back target have a minimum height of 48 dp (`heightIn(min = 48.dp)`, `size(48.dp)`); the big button has a minimum of 52 dp and grows with its text. A row grows with its text at large font, so no target is smaller than its text. The switch drawing (38 by 23 dp) is not a target: the whole Toggle row is. The Setup progress bars (4 dp) are not controls.

## One finding: a title breaks inside a word (fixed: the value stacks under the title)

On a 320 dp screen at font scale 2.0 the Home row "Language" in English sits beside the value "English  ›". The value takes 131 dp, which leaves 115 dp for the title, and the word "Language" is 142 dp wide, so it breaks inside the word ("Languag" and "e"). At 1.3 and on 360 dp it fits. It is not cut, only broken. Sweeping the value maximum from 100 to 140 dp shows no single value maximum that fixes it without breaking other rows (below 130 dp "Only: 99" and "99 more" need a third line). The fix: `Entry` measures the longest word of the title (and of the note) and the value, and when word, 10 dp gap and value do not fit the row (`entryStacks`) the value goes under the title at full width. Every other row keeps the row layout (title left, value and chevron right). The measure table ("Entry stack rule") gives 1 stacked row of 88 (this one), 0 at 360 dp, 0 at font 1.3, and 0 titles broken inside a word after the rule.

## Decisions for the owner of the design

- Topic name field: allow it to wrap to two or three lines (the Done key still ends editing) or keep one line that scrolls.
- Policy ceilings for `setup_b4` and the three Home notices: raise them to 4 and 6 (7 for Vietnamese), or shorten the strings (a string change, not done here).

## Topics list, topic page, presets, Settings

Measured with the same tool ("Topics list subtitle" and the preset, detail and Settings rows). Nothing is cut or broken inside a word:

- Preset rows ("Chỉ hiện: Drama và câu view" with the tick or "+"), the topic page rows (mode, delete, add, syntax, topic on switch) and the Settings rows (language, reset): 128 title and size combinations, no title word wider than its column. The Entry stack rule covers the rest.
- The topic subtitle is "mode, N keywords, M channels", built in code from two plurals. At 2.0 it needs up to 4 lines.
- A number can be separated from its noun at a line end ("Show only, 44 keywords, 0" and then "channels"): 48 of 80 measured subtitles (English and Vietnamese, 360 and 320 dp, 1.3 and 2.0, with the plain or the "off" value). This is the "0 / channels" break seen on the device at 1.3. With a no-break space (U+00A0) between the number and the noun the count is 0 of 80, and the line count does not grow beyond 4. The space is part of the plural strings, so putting U+00A0 there is a string change; it is not done. The fix is in code, with no string change: `nbspAfterNumber` replaces the first space after a run of digits in the two plural results before they are joined (nothing else changes; the plural strings are untouched, and TalkBack reads U+00A0 as a space; the topic row has no separate content description). The measure with that rule gives 0 of 80.
- The topic page keyword and channel boxes are `maxLines = 6` and scroll inside, with a 48 dp minimum height.
- Settings has no dialog: language and reset are rows.

## A count alone at a line end, in the other texts

The same measure ("Number left alone", at the width and size where each text is used) found a lone number in four more texts: the certificate expiry line on the Home row and on the Certificate page ("Expires in 99" then "days."), the skipped-responses line on Status ("Filtering skipped: 99" then "responses"), and the keyword limit line ("Only the first 2000 lines or 256 KiB are kept, 200" then "characters": 3 of 8 size and language cases). Each is joined in code the same way as the topic subtitle (`nbspAfterNumber`; `nbspAfterNumbers` for the limit line, which has two numbers). The strings are untouched. With U+00A0 the lone numbers are gone in all of these cases.

## Setup wizard (five steps)

Measured with the "Setup wizard" section of the tool, at 360 and 320 dp, font 1.0, 1.3 and 2.0, English and Vietnamese. The whole wizard is one scrolling page column (8 dp top, 12 dp between blocks). Each step is the title, a four-bar progress row, one text, then the buttons. Heights are an estimate: line height is (size + 5 sp) times the font scale, the big button is at least 52 dp, an action at least 48 dp.

- Titles and step texts wrap with no cap. At 320 dp and 2.0 a title takes at most 2 lines and a step text at most 4 lines (step 4, "Đặt YTFocus là Không hạn chế...").
- The first button of every step ends at 416 dp or less from the top of the page column in all 60 combinations (the worst is step 4 in English, 316 to 416 dp, where the button text takes 2 lines). A phone 568 dp tall has about 496 dp visible between the bars, a phone 640 dp tall about 568 dp, so the first button is on screen without scrolling in every case. The skip action sits under it and can need a scroll on the shortest phone at 2.0.
- Step 2 puts the notes below the buttons: the administrator hint (4 lines at 1.3, 6 at 2.0) and the numbered steps (up to 20 lines in English and 21 in Vietnamese at 2.0 on 320 dp). They are below the first button, so they only add scroll. The certificate file name ("YTFocus-CA-1a2b3c4d.pem") is 350 dp wide at 2.0 against a 256 dp column; it wraps after a hyphen, which is the only break point, so no part of it is cut.
- Actions ("Tải Chrome", "Thử lại", "Mở cài đặt VPN", "Để sau"): at most 2 lines at 2.0, at least 48 dp high, they grow with their text.

No hole in this measure, so no code change.

