# Keyword and topic limits: what the user is told before text is cut

Checked by reading HomeScreen.kt, TopicsUi.kt, KeywordText.kt, Topics.kt, Settings.kt and the two strings files. `tools/keyword-limit-parity-test.js` pins the first block below as a source check. Compose is not compiled or run.

## Told before the cut (the note kw_truncated, English and Vietnamese, with the real limits filled in)

| Box | Limit | Where the note comes from |
|---|---|---|
| Keywords page | 2000 lines, 200 characters per line | overLimit on the text being typed (HomeScreen.kt) |
| Topic keywords | same | KeywordWarnings(kw) (TopicsUi.kt) |
| Topic channels | same | KeywordWarnings(ch, max = 0) (TopicsUi.kt) |

The note uses the same constants as the cut (MAX_LINES and MAX_LINE_CHARS in KeywordText.kt), and clamp and overLimit use the same split, so the note and the cut agree.

## Cut or refused without any note (no string exists for them; a new string needs a decision)

| Situation | What happens | Where |
|---|---|---|
| Topic name over 200 characters | cut when saved; the field has no limit and no note | Topics.mergeText, TopicsUi.kt |
| Tapping "add topic" with 100 topics | nothing happens; addTopic returns -1 and the screen only opens the editor when the result is 0 or more | Settings.kt, TopicsUi.kt |
| Adding a preset with 100 topics | nothing happens | Topics.addPreset |
| All topic keywords together over 20,000 lines or 256 KiB per list | the rest is left out of the filter lists (compile) | Topics.compile |
