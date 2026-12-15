# Keyword rules: syntax, options and limits

The keyword box (Home > Keywords) and a topic's keyword box take one rule per line. This page is the contract that
`KeywordRule.kt` / `JsonFilter.Kw` (the JSON filter) and `parseKw` / `parseList` in `injection.js` (the page script)
both implement; `tests/fixtures/kw-rules-vectors.json` is the shared table both of them run.

## Syntax

| Line | Meaning |
|---|---|
| `word` or `two words` | contains (default) |
| `~word` | contains, even when the box matches whole words |
| `=word` | whole word: the characters on both sides are not letters, digits or marks |
| `^word` | the title or the channel name starts with it |
| `re:pattern` | regular expression, run on the normalised text |
| `... !word` | exclusion: the line does not block a text that also matches `word` |
| `... !=word` | the same, whole word |
| `#@Channel` | every line under it belongs to that channel until the next `#@` line |
| `#@` | back to every channel |

A `#` that is not `#@` is an ordinary character, so `#shorts` stays a keyword. The box has no comment lines; the
import/export file format has them (`# ` or `##` at the start of a line).

Every line is normalised the same way the title is: NFKC/NFKD (so full-width, circled and ligature forms fold),
case, accents, Vietnamese `đ`, curly quotes, runs of spaces. `nhạc` and `nhac` are the same rule, and either
matches either spelling in a title. A `re:` pattern is **not** normalised (its own syntax matters), it is matched
against the normalised text, so `re:nhac` matches "Nhạc".

## Options (Keywords page)

| Row | Default | What it does |
|---|---|---|
| Match whole words | off | Plain lines become whole-word rules (`=word`); `~word` stays a substring rule |
| Regular expressions | on | `re:` lines are compiled and run; off = they are ignored |
| Vietnamese i and y | off | `kỹ` and `kĩ` match each other. Off by default because it also folds English `my` and `mi` |

## Limits

| Limit | Value | What happens past it |
|---|---|---|
| Pattern length | 120 characters | the line is refused (never compiled) |
| Unsafe pattern | nested quantifier `(a+)+`, backreference `\1` | refused: it can backtrack exponentially on a near miss |
| Regex lines | 50 | the rest are ignored |
| Text a pattern runs on | 400 characters | the pattern is not run on that text (a title that long is not a card title) |
| Box | 2000 lines, 200 characters per line, 256 KiB | unchanged (KeywordText) |

The editor warns about a `re:` line that will be ignored (invalid or unsafe pattern), in English and Vietnamese.

## Import / export

Export writes the box as a text file, one rule per line, under one header line. Import reads a text file
(`# ` / `##` comment lines and blank lines are dropped, `#@` scope lines are kept), de-duplicates with the box's
own rule, and either keeps what the box holds or replaces it. A JSON file written by `KeywordIo.exportJson`
(`{"format":"ytfocus-keywords","lines":[...]}`) is accepted too. A file over 256 KiB, or one that starts like JSON
and does not parse, is refused and the box is left as it was.

## Old behaviour vs new (same input, both layers)

Measured with the shared vectors and the saved real DOM; "old" is main before this branch.

| Input | Old | New |
|---|---|---|
| keyword `kỹ`, title `Kĩ năng sống` | no match | no match by default, **match** with "Vietnamese i and y" on |
| keyword `nhạc`, title `Nha\u0323c` (NFD) | match | match (unchanged, now pinned by a vector) |
| keyword `hòa bình`, title `Hoà Bình` | match | match (unchanged, now pinned) |
| keyword `game`, title `gamer`, box matches whole words | not possible (no such option) | no match; `~game` still matches |
| keyword `re:^coroutines`, title `Coroutines: Concurrency in Kotlin` | literal text `re:^coroutines`, never matches | hides the card (real DOM check) |
| keyword `re:(a+)+$`, title 29 characters | literal text, never matches | refused at parse time, never compiled, no page error |
| lines `#@Philipp Lackner`, `kotlin`, 4 Kotlin cards from 3 channels | `#@...` is a literal keyword, all 4 hidden | 3 hidden (only that channel's), the fourth stays |
| box holding `#shorts` | a keyword (no comment syntax) | a keyword (unchanged), and it survives an export/import round trip |
| 2000-line box | applies | applies (unchanged) |
