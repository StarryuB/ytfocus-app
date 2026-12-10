# Search-continuation capture plan (rig, queue after v49)

The continuation audit (ContinuationAuditTest) covers watch-related (39 batches) and
playlist-mobile (6). No SEARCH continuation batch has been captured yet, so the search continuation path is
unverified at the JSON layer (KNOWN_LIMITS). This plan is what the rig should record when it is free, in the exact
format the replay harness already reads.

## Layout (same contract as watch-related/playlist-mobile)

    /data/shared/ytf-critic/fixtures/continuation-capture/search-mobile-<slug>/
        manifest.json
        batch-001.response.json      one pre-filter /youtubei/v1/search continuation response per file, scroll order
        batch-001.request.json       optional, informational (the continuation POST body)

manifest.json: {"name", "page": "search", "expectTokenAlive": true, "expectTokenCutAfterBatch": 0,
"minSurvivorBatches": 1, "capturedFrom": <search URL>, "note": <query + session info>}.
For a query whose results the defaults would fully filter out on every page, a second scenario may instead set
expectTokenCutAfterBatch to the batch where the dead-feed cut must fire (EMPTY_STREAK_MAX=5 hide / 20 show-only).

## Queries (5, mobile m.youtube.com, anonymous session like the v49 captures, VPN off)

1. `lofi hip hop`          - broad EN, Mixes and Shorts heavy: exercises hideMixes/hideShorts on continuations.
2. `hài mới nhất`          - broad VI.
3. `sigma web development` - mid-size, playlist-adjacent titles.
4. `tin tức hôm nay`       - VI news, fresh uploads.
5. `asdfqwer zxcv uiop`    - near-zero results: reaches the natural end fast, pins the token disappearing with the list.

Per query: scroll until the token is gone (natural end) or 40 batches, whichever first; that mirrors the watch-related
capture. Keep `hl=en` for queries 1, 3, 5 and the account default for the VI ones; note the choice in the manifest.

## Rig script proposal

tools/capture-search-continuation.mjs is a runnable skeleton (chrome-remote-interface style, Cromite 153
CDP like the v49 capture): Network.enable, watch for /youtubei/v1/search POSTs whose request body carries
"continuation", on loadingFinished pull Network.getResponseBody and write batch-NNN in arrival order, stop at the
configured cap or when a response no longer carries a continuation token. NOT RUN here (no test-machine access).
