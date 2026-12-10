# splice-diff results (replica of PageInjector.headClose/splice vs parse5), 5000 seeded pages + 26 real captures (33 saved pages on tip 071fae5f, see the section below)

Classes: A agree, B explicit `</head>` that parse5 saw but the port did not pick, C parse5 has no head end tag and the port returns -1 (payload after the doctype, lands in head), D parse5 has no head end tag but the port picked a `</head`.

| class | pages | end to end (payload in head, script ran, standards mode) |
|---|---|---|
| A | 927 | 927 ok |
| C | 2269 | 2269 ok |
| B | 202 | 167 ok, 35 bad (only 400 rows per chunk are checked end to end) |
| D | 1602 | 15 ok, 1587 payload in body |

Cause of B/D (counts are rows kept, script ran / payload in head):
- B1 `</head/>` 178 rows (ran 172, inHead 151). parse5 accepts `/` after `</head`; the port wants `>` or whitespace. Accepted: the page falls back to the doctype position, still in head, unless a second `</head ` exists later.
- B2 other 24 (23 of them have an unclosed noscript/template/svg/math before the index).
- D2 head closed implicitly by text or a body-level element in head before the literal `</head>` 1359 rows (ran 1186, inHead 1): payload lands in body. Real pages do this (below).
- D3 other 243 (no head end offset from parse5; e.g. `</head>` with no open head).
- Script NOT run: 262 rows; 176 have an unclosed `<template>`, `<noscript>` (scripting on: raw text), `<svg>` or `<math>` before the chosen index (60/64/50/34), so the payload sits in inert content or foreign content. Not modelled by the port: noscript raw text, template content, foreign content end-tag rules, quotes inside end tags.

Real captures (26 saved pages): 23 in head (A or C). 3 are not: tools/fixtures/watch-live-desktop, watch-mix-desktop, watch-player-desktop (.html.gz). They have `<custom-style>` and `<iron-iconset-svg>` inside `<head>`, so the parser closes the head implicitly at byte 6491 / 1141; the literal `</head>` is 76-81 KB later, and the payload lands in the body there (script ran, standards mode kept, not in head). The mobile captures are all A.

## After lane/splice-implicit-head-close (same 5000 pages, same seeds)

headClose now returns the start of the first element that cannot live in an explicit `<head>` (anything outside html/head/base/basefont/bgsound/link/meta/title/noscript/noframes/style/script/template, custom elements included), but only when a real `</head>` follows; otherwise the old result. Not looked at inside `<noscript>` (raw text, scripting on) or `<template>`; detection stops (old result) on a page whose first start tag before `<head>` is not `<html>`, and after an end tag with a quoted attribute value (the scan stops at the first `>`, the parser honours the quotes). Text in head is not handled.

| class | before | after |
|---|---|---|
| A agree | 927 | 927 |
| B | 202 | 202 |
| C | 2269 | 2269 |
| D | 1602 (D2 1359, D3 243) | 613 (D2 370, D3 243) |
| E agree on the implicit close | n/a | 989 (all e2e ok) |

Real captures: 26/26 payload in head when this section was written; the same run today finds 33 saved pages on tip 071fae5f (tools/fixtures 9, tests/dom-regression/fixtures 22, app/src/test/resources 1, tools/fuzz 1; it was 28 on bc27861d) and 33/33 in head (the 3 desktop watch pages are class E: offsets 6491, 1342, 1141). Vectors: 659 old vectors, 3 changed their index (2 better end to end, 0 worse, 1 same); 12 new hand vectors added (671 total).

Re-run on bc27861d + r159 (20 x 250, seeds i*7919, `SPLICE_DIFF_RUNNER=1`, agg.mjs): A 927 / B 202 / C 2269 / D 613 (D2 370, D3 243) / E 989, total 5000, e2e bad A 0, C 0, E 0. Causes: B1 178 (ran 176, inHead 176), B2 24 (ran 17, inHead 16), D2 370 (ran 334, inHead 1), D3 243 (ran 170, inHead 14). Script NOT run: 118 rows. The "Cause of B/D" list above (B1 ran 172 / inHead 151, D2 1359, Script NOT run 262) is the state BEFORE the lane: the same run with the implicit-close detection switched off in splice-replica.mjs (the `cand = i; st = -1` branch emptied) gives exactly those numbers (B 167 ok / 35 bad, D 1602, B1 ran 172 inHead 151, NOT run 262, 3 real captures not in head). So the lane moved B1 inHead 151 -> 176, D 1602 -> 613 and NOT run 262 -> 118, and no new cause appeared.

Re-run on tip 071fae5f (same 20 x 250 seeds, `SPLICE_DIFF_RUNNER=1`, agg.mjs, exit 0 on all 20 chunks): the same 5000-page numbers as above (A 927 / B 202 / C 2269 / D 613 / E 989, e2e bad A 0, C 0, E 0), and real captures 33 pages, 0 where the payload does not end up running in `<head>`.
