# Status and Keywords: long text, very large numbers, zero, negative, "none"

Measured with `tools/vi-largefont-measure.py` (Pillow and the app's font; greedy wrap; about one line of error on long notes). Read from the code. Nothing was compiled or run, and nothing was checked on a device. Right-to-left is not supported and is not measured.

## What the code does

- Every Label on the Status page, in the attention rows, in the notices and on the Keywords page is `lines = Int.MAX_VALUE`: it wraps and the page grows taller (the page scrolls). The page title is also uncapped. Nothing here uses `softWrap = false`, `TextOverflow`, `horizontalScroll` or a fixed width.
- Rows (`Entry`, `Toggle`) put the title and note in a column with `weight(1f)`, so a long note wraps beside the chevron.
- The only capped text is an Entry value (`lines = 2`, `widthIn(max = 140.dp)`, ellipsis). Status and Keywords show only "›", "+" and "−" as values.
- The Keywords text box has `maxLines = 12` and scrolls inside itself. The warning lines under it have no cap.
- Counts come from `%d` in the string resources. Android formats `%d` without a thousands separator, in every language: 1234567 reads "1234567".

## Measured (320 dp, font scale 2.0, Vietnamese and English)

Every Status and Keywords string was measured with the count 99 and with 1234567. A very large count adds a line in 21 of 220 measured rows, all of them wrapping labels (they only get taller). Nothing is cut, nothing runs off the row. The longest are `topic_syntax_hint` (21 to 22 lines) and `keywords_help` (9 to 10 lines) when open, and the warning lines (4 to 7 lines).

| Case | Result |
| --- | --- |
| Long notice or error text | wraps, no cut |
| 1234567 in a count | one more line at most, no overflow |
| 0 | same length as 99 or shorter |
| Negative count | "-" and the digits: one or two characters more. A negative "N minutes ago" can come from a clock set back (see the stale-and-negative minutes item) |
| None yet | "Nothing to report." wraps at 2 lines |

The Home rows `topics_only` and `status_n_more` (outside these two pages) have the only capped values: with 1234567 they need a third line and would end in "...". Real counts are small (topics and attention items), so the measure marks it and nothing is changed.

## Result

No certain hole: no row fails to wrap, is cut, or overflows sideways. So there is no red step. `StatusKeywordsTextWrapTest` pins what is true now (green by design; NOT COMPILED, NOT RUN) so a later edit that adds a one-line label, `maxLines` or `softWrap` there fails the build.

## Decisions for the owner of the design

- Thousands separator for large counts: needs the number formatted in code (not `%d`), which means `%s` in the strings and a changed string; not done, no string change here.
- Home value cap with a very large `topics_only` count: raise `lines` for the value or accept the cut; not changed.
