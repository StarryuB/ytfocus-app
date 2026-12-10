# Fixture history note: capture-machine public IP in older commits

What: several test fixtures committed between 944eb917 (z20: 71a57c1a) and 7e64f4e5 (z20: 7d83ce89) (feature branches, 2026-12-07/08) hold the public IPv4 address of the machine that captured them (the `remoteHost` field of ytcfg and the `ip=` parameter of googlevideo URLs). Four of the first mobile wire pages also held `rolloutToken`, `deviceExperimentId` and `DATASYNC_ID` (anonymous per-request ids). `visitorData` was scrubbed in all of them from the start.

What it is not: no account credential, cookie, login or personal data. The captures are unauthenticated (curl, no cookies). The address is that of a rented capture machine, not of the user's home.

Where (commit -> file, from `git log --all` plus a blob scan of every commit that touched these paths):

| commit | file(s) with the old IP |
|---|---|
| 944eb917 (z20: 71a57c1a) | tests/dom-regression/fixtures/wire/mob-{channel,home,search,watch}.html.gz (IP, rolloutToken, deviceExperimentId, DATASYNC_ID) |
| f59655cd (z20: 05bff55f), 8eb83b5b (z20: 79b56b78) | tests/fixtures/wire-watch-autoplay.json (one `ip=` in a googlevideo URL, each commit) |
| 996beb2a (z20: c339df45) | tests/fixtures/json-corpus/api-desk-{next,next-cont1,search}.json.gz |
| 7e64f4e5 (z20: 7d83ce89) | tests/fixtures/json-corpus/real-{ch-MKBHD,ch-3Blue1Brown,ch-3Blue1Brown-c1,chv-MKBHD}.json.gz |
| 00d82f73 (z20: 51cf6d02) | a literal copy of the address inside the scrub check of tests/dom-regression/corpus-html-gen.mjs and JsonHtmlSideTest.kt |

All of these commits sit on the pushed feature branches (every branch after 944eb917 (z20: 71a57c1a) contains at least one of them).

Fixed at the tip (this branch), for the files in the table above only: every file above is scrubbed (the address becomes 192.0.2.1 and the ids become SCRUBBED), the generators scrub on write (`scrubIp` in corpus-vectors-gen.mjs and corpus-modes-gen.mjs, tests/dom-regression/scrub-wire.mjs for pages), and the checks use a pattern instead of the literal address. This does NOT cover the 12 older real captures that still hold visitorData, rolloutToken, deviceExperimentId and DATASYNC_ID: see docs/SCRUB_PLAN.md. The earlier sentence that a grep of all tracked files finds no unscrubbed visitor token was too broad and is withdrawn; it holds only for the files listed here.

Not fixed: the old blobs stay reachable in the history of the branches listed. Removing them needs a history rewrite (git filter-repo on the 944eb917 (z20: 71a57c1a)..tip range, then a force push of every feature branch and a new base for any open work). That is the owner's decision. Given the risk level above, leaving history alone and only keeping the tip clean is a reasonable choice.

Rule for new fixtures: never commit a raw capture. Run it through tests/dom-regression/scrub-wire.mjs (pages) or the `scrub` step of the corpus generators (JSON) and grep the result for the capture machine's address and for visitorData before `git add`.
