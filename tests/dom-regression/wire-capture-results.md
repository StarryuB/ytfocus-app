# Wire captures (unauthenticated curl, no cookies), 2026-12-07 17:19 UTC from the rig-a VM (Vietnam IP), HTTP 200, no consent or bot page

Desktop UA = Chrome 126 Linux, mobile UA = Chrome 126 Android Pixel 7. Desktop captures (0.95-1.6 MB each) are kept on rig-a in /data/ytfocus/wire-captures; desk-search and desk-watch plus the four mobile ones are committed gzipped and scrubbed (visitorData replaced by SCRUBBED) in tests/dom-regression/fixtures/wire/. The byte counts and offsets below are of the unscrubbed captures. Test: `JSDOM_PATH=... node wire-capture-test.mjs [DIR]` (default: the six committed captures).

| page | bytes | class (replica vs parse5 head end) | index | custom-style in wire | scripts before payload (blocking external) | inline page scripts run before payload | payload in head, ran, standards |
|---|---|---|---|---|---|---|---|
| desk-home | 955064 | A | 870271 | 0 | 19 (6) | 13 | yes |
| desk-search | 1613048 | A | 872930 | 0 | 18 (5) | 13 | yes |
| desk-watch | 1347686 | A | 868586 | 0 | 16 (3) | 13 | yes |
| desk-channel | 1037210 | A | 873183 | 0 | 19 (6) | 13 | yes |
| mob-home | 362997 | A | 3879 | 0 | 5 (1) | 4 | yes |
| mob-search | 602373 | A | 3888 | 0 | 5 (1) | 4 | yes |
| mob-watch | 644532 | A | 3414 | 0 | 5 (1) | 4 | yes |
| mob-channel | 425270 | A | 3999 | 0 | 5 (1) | 4 | yes |
