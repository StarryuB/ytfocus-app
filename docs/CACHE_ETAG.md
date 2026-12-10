# Browser cache and validators against the rewrite

The mismatch to prevent: the body is rewritten but the origin's ETag survives, a later If-None-Match matches it, the origin answers 304, and the browser shows a page cached under a different filter state. Two independent strips make that impossible, one per direction.

## Response direction: an injected document owns no cache headers

A document that actually received the payload loses Cache-Control, Pragma, Expires, ETag and Last-Modified and gets `Cache-Control: no-cache` instead (Http1.kt:91 (noStoreHeaders), called on the buffered path at Http1.kt:1246 (relayImpl) and on the head-first stream path at Http1.kt:768 (streamHtml)). no-cache, not no-store: reuse always revalidates, and the page stays eligible for bfcache, which no-store would forfeit. A document the injector left alone keeps every origin cache header (pinned: injected and unrewritten cases in CacheRewriteTest).

## Request direction: rewritable requests carry no validators upstream

For a rewritable GET or HEAD (a document, or any api path), If-None-Match, If-Modified-Since, If-Match, If-Unmodified-Since and If-Range are dropped before the origin (Http1.kt:82 (CONDITIONAL_REQ), Http1.kt:1030 (relayImpl dropCond)); If-Range takes Range with it, so a range answer is never spliced from a changed file. A revalidation therefore always fetches fresh through the proxy, with the current filter state. Validators on a POST go through (they guard a state change, RFC 9110 13.1), and subresource requests keep theirs: a script or style is never rewritten, so its ETag still matches its bytes (rewritableKind: Http1.kt:416 (rewritableKind)).

## What survives, and why it cannot mismatch

| Case | Survives | Why safe |
| --- | --- | --- |
| filtered youtubei JSON (wantsJson) keeps ETag / Cache-Control | yes | noStoreHeaders is documents-only; a POST answer is not cached by a browser, and a GET on an api path revalidates unconditionally (validators dropped), so no 304 can ever bless a filtered body. Pinned: CacheRewriteTest.filteredYoutubeiJsonKeepsOriginCacheHeaders |
| Age on an injected document | yes | not a cache-ownership header; the same answer carries no-cache, so reuse revalidates anyway. Pinned: CacheRewriteTest.anInjectedDocumentKeepsTheOriginAge |
| a 304 from the origin | passes through, framed, no body | only reachable for subresources (documents never carry validators upstream), where the cached bytes are the origin's own. Pinned: CacheRewriteTest.origin304ForADocumentPassesThroughFramed |
| an unrewritten document (charset not rewritable, budget skip, br passthrough) | all origin cache headers | the bytes are the origin's own, so its validators stay true. Pinned: CacheRewriteTest.unrewrittenDocumentKeepsOriginCacheHeaders |
