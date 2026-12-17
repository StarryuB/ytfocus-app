# Filter list updates: version, integrity, cache, transport (audit 2026-12-08, no defect)

The remote filter list (selectors, hide CSS, keyword presets) updates outside the APK. What keeps
an older, corrupt or attacker-made list from ever replacing a good one. Read from the source and
pinned by unit tests; not run against the live endpoints in this audit.

## The pipeline

1. Refresh triggers: VPN start (YtVpnService.kt:78), first page injection (PageInjector.kt:48),
   app open (MainActivity.kt:78, forced). Background, at most one in flight
   (FilterList.kt:773 (Filters.refresh)).
2. Spacing: 24 h between checks (FilterList.kt:586 (INTERVAL_MS)), persisted `filters.checked`;
   force bypasses. Pinned: FilterListTest.dailySpacingIsRespectedUnlessForced.
3. Mirrors tried in order: raw.githubusercontent.com, cdn.jsdelivr.net @main
   (FilterList.kt:582 (URLS)); if every one failed or was rejected (never on a 304), a commit-
   pinned jsDelivr URL whose sha comes from the GitHub commits API (FilterSources.kt:13, :17, :27).
   The pinned URL is immutable, so its json and .sig cannot be mixed-age - the observed 2026-12-05
   failure of @main per-PoP caching. Pinned: FilterSourcesTest (6 tests).
4. Conditional GET: If-None-Match with the stored ETag, but only while the cache really holds the
   list that ETag belongs to (FilterList.kt:515-516 etag guard in update): a 304 can never pin a
   missing or corrupt cache. Pinned: FilterAttackTest.notModifiedCannotPinACorruptOrMissingCache,
   FilterListTest.notModifiedKeepsCacheAndSendsEtag.

## Integrity: signature first, always

- Every candidate body is verified BEFORE parsing, saving or applying: ECDSA P-256 / SHA-256 over
  the exact UTF-8 bytes, against the embedded X.509 public key (FilterList.kt:390 (FilterVerifier)).
  No valid signature: try the next mirror; the body is never parsed or written
  (pinned FilterSigTest.updaterRejectsBadSignatureKeepsOldAndWritesNothing,
  FilterUpdateE2ETest.listSignedByAttackerNeverTouchesDisk).
- The private key is not in the app or the repo. A signature from another key, over an older body,
  with one changed byte, or with a trailing newline is rejected (FilterSigTest, 12 pins).
- The on-disk cache is re-verified at every load: a hand-edited or unsigned cache file is ignored
  (FilterList.kt:432 (loadList); FilterSigTest.cacheEditedByHandOrWithoutSignatureIsIgnored).

## Version: only up

- A downloaded list applies only when its version is strictly higher than the active one
  (FilterList.kt:601 (update)); equal is UNCHANGED, lower is STALE (the publisher is behind), and
  nothing is saved either way (FilterListTest.lowerOrEqualVersionIsNotApplied,
  FilterAttackTest.hijackedListWithLowerOrSameVersionNeverApplies).
- Only UPDATED and UNCHANGED stamp `lastSuccess` (FilterUpdater.recordsSuccess): a STALE answer
  delivered nothing, so the 14 day "filters are stale" row keeps counting from the last list that
  actually arrived (FilterStalePublisherTest).
- At startup the bundled list is the floor and the cache replaces it only when newer
  (FilterList.kt:382 (pick), :301 (init); FilterListTest.pickKeepsHigherVersionOnly).
- Version must be a plain integer 1..1_000_000; strings, floats and overflows are rejected
  (FilterAttackTest.versionOverflowAndTypes).

## Corrupt, truncated or wrong-shape downloads

- Who is at fault for a refused body is `FilterList.shapeOf`: a body that is not JSON at all (a captive portal page,
  a proxy error line, an empty body, a cut transfer, a body over the cap, a nesting bomb) is the network answering, so
  the attempt ends OFFLINE and Home/Status raise no filter-list row; valid JSON that is not an object (`null`, `[]`,
  `42`, `"x"`, `true`) is a body that is not a list, so it is REJECTED (FilterBodyShapeTest, FilterPortalInterstitialTest).

- Fetch: hard cap at 1 MB (FilterList.MAX_BYTES), strict UTF-8 (malformed bytes fail, no silent
  U+FFFD), both over-long and undecodable bodies are Fail (FilterFetcherHttpTest).
- Parse (FilterList.kt:284 (parse)) is all-or-nothing: schema 1, nesting depth <= 16, no U+FFFD,
  css non-blank <= 400 kB and no `url(//...)`, `@import`, `expression(`, `</`, `<!--` or a rule
  whose last compound matches everything; every required selector group present, non-empty,
  <= 200 entries, each a balanced, rule-free, non-match-everything selector; presets <= 50,
  <= 5000 keywords total. Any miss: parse returns null, the attempt is REJECTED and the current
  list stays (FilterAttackTest 12 pins, FilterCssEverythingTest, FilterListTest.rejectsBadInput /
  badBodyKeepsOldList / corruptCacheIsIgnored).
- The save itself is crash-safe: temp file + rename, and the ETag is written only when valid
  (FilterList.kt:431 (save)).

## Transport and its known limits

- HTTPS only, hosts hardcoded to raw.githubusercontent.com, cdn.jsdelivr.net and api.github.com.
  There is NO TLS certificate pinning: integrity is anchored in the content signature, so a
  TLS-level attacker can suppress updates (same effect as being offline) but cannot apply content.
  Known and accepted, not a hidden risk.
- The GitHub commits-API answer (for the pinned fallback) is unsigned: an attacker who pins an old
  commit sha gets an old, validly signed list that the version check then rejects. Worst case is
  again a suppressed update.
- Redirects are followed; a redirect target still has to produce a maintainer-signed body, so it
  can only fail, never inject.

## Offline and failure outcomes

All mirrors unreachable or erroring: Outcome.OFFLINE, nothing written, current list stays
(FilterListTest.networkErrorFallsToSecondUrlThenOffline, FilterFetcherHttpTest.httpErrorFails /
unreachableHostFails). No network never deletes or downgrades the active list.
