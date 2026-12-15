# Settings at font scale 200% on a 320 dp screen: which lines are cut

Status: measured from the code and a Pillow model of the Inter font. Not measured in Compose, not run on a device. Allow about one line of error.

## Where text can be cut

`Label` in `HexAtoms.kt` passes `maxLines = lines` with `TextOverflow.Ellipsis`. The default is 1. Every call in `ui/` passes `lines = Int.MAX_VALUE`, with two exceptions:

| Call | Cap | Can it be cut? |
| --- | --- | --- |
| Entry value (`HexAtoms.kt`, value label) | 2 lines, `widthIn(max = 140.dp)`, 15 sp (22 sp for a lone chevron) | Yes, the only place with a real cap |
| Home attention mark `!` | 1 line | No, one glyph |

Everything else grows or scrolls:

| Element | Behavior at 200% |
| --- | --- |
| Row title and note (`RowTitle`) | No cap. Wraps; a very narrow column may break a long word by character, which is not truncation |
| Big button, Action, Toggle row | `heightIn(min)` only, so the row grows |
| Toggle switch | Fixed 38 x 23 dp box with no text inside |
| Keywords field | `maxLines = 12`, scrolls inside the field |
| Topic field | single line (scrolls sideways) or 6 lines |
| Page | `verticalScroll` column, max width 520 dp, 16 dp side margin |

## Entry values at 320 dp, scale 2.0

The value column is 140 dp wide. The title column gets the rest of the 256 dp row (about 106 dp or more). Home adds two spaces and a chevron to each value. Counts use the largest the code allows.

Lines used, with the text 0% / 3% / 6% / 10% wider than the model (cap is 2; a third line would end in an ellipsis):

| Value | EN | VI |
| --- | --- | --- |
| Language, Tiếng Việt | 2 / 2 / 2 / 2 | 2 / 2 / 2 / 2 |
| Language, English | 1 / 1 / 1 / 2 | 1 / 1 / 1 / 2 |
| Only: 100 | 2 / 2 / 2 / 2 | 2 / 2 / 2 / 2 |
| N more (99) | 2 / 2 / 2 / 2 | 2 / 2 / 2 / 2 |
| Always on: on | 1 / 1 / 1 / 1 | 2 / 2 / 2 / 2 |
| Always on: off | 1 / 1 / 1 / 1 | 2 / 2 / 2 / 2 |
| Keyword count (2000) | 1 / 1 / 1 / 1 | 1 / 1 / 1 / 1 |
| Topic count (100) | 1 / 1 / 1 / 1 | 1 / 1 / 1 / 1 |
| Block count (29) | 1 / 1 / 1 / 1 | 1 / 1 / 1 / 1 |
| Undo | 1 / 1 / 1 / 1 | 1 / 1 / 1 / 2 |

Result: no Entry value reaches 3 lines in the model, so none is cut by the ellipsis, even with 10% error. Several rows already use both lines (Tiếng Việt, Only: 100, the VI on/off values, N more). A longer translation or a longer count format would be the first thing to hit the cap.

Reproduce: `python3 tools/entry-value-slack.py` (needs Pillow with raqm).

## Lines that are not cut but are tall

These grow long at 200% (see `tools/vi-largefont-measure.py`, its OVER list): the long Home notes (canary, no pages, private DNS), Setup step b4, and the certificate steps (13 lines). They wrap; nothing is lost. They only cost scrolling.

## Proposals (no code or strings changed here)

1. Keep the cap of 2 lines. It is not hit today.
2. Add a Compose test for the Entry value at fontScale 2.0, width 320 dp, with the longest VI value, asserting no visual overflow. Not written: Compose tests cannot be run now.
3. If a translator adds a longer value, re-run `tools/entry-value-slack.py` and treat a 3-line result at 0% as a failure.
4. Decision for the owner, optional: let the value column grow to 160 dp at scale 1.5 or above. It would give one line of headroom on Tiếng Việt, and take 20 dp from the title column.
