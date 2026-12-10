# What the browser sees when an origin hangs, drips or dies mid-answer

The timeout *values* per stage live in docs/TIMEOUTS.md (pinned by TimeoutConsistencyTest), and what frees every blocking wait lives in docs/CLOSE_PATHS.md. This file records the *outcome* the browser gets once a bound fires, and the retry policy behind it. Rules: an answer that already started is never half-presented as complete, an answer that has not started fails as one clean 502 page, and a state-changing request is never sent twice.

## Outcome matrix (Http1.kt relayImpl catch, :1279)

| Origin behavior | Browser sees | Pinned by |
| --- | --- | --- |
| head dripped one byte at a time | cut by the total head deadline, then a clean 502 page | OriginErrorsTest.originThatDripsItsResponseHeadOneByteAtATimeIsCutByATotalDeadline |
| body (buffered page/JSON) drips | cut by the body deadline, clean 502 | ProxyFailureInjectionTest.truncatedBodyIsA502NotAHalfPage |
| streamed subresource drips or dies | cut by the stream deadline; what arrived keeps flowing, then the connection closes: a chunked answer ends WITHOUT the terminal 0-chunk, a Content-Length answer ends short, so the browser errors instead of showing a half page as complete | ProxyFailureInjectionTest.truncatedSubresourceStreamsThenClosesInsteadOfA502, brokenChunkedSubresourceStreamsThenClosesInsteadOfA502 |
| close-delimited body stalls | a timeout is an error, never an end-of-body: the stalled body is not presented as complete (Http1.kt:1148) | ProxyFailureInjectionTest.stalledNoLengthBodyIsNotPresentedAsComplete |
| dies before any answer byte, request not sent yet / GET | retried (below), else clean 502 | ProxyFailureInjectionTest.getIsRetriedOnceThenAClean502 |
| dies mid-upload (streamed body) | no replay is possible; clean 502 if nothing reached the browser yet, else a plain close (Http1.kt:1280-1285) | ProxyFailureInjectionTest.postIsNotReplayedWhenTheOriginDropsAfterReceivingIt |
| 502 page itself | a complete short HTML answer (`Connection: close`, no body on a HEAD), never a blank page (Http1.kt badGateway :917) | OriginErrorsTest.assertWellFormed |

## Retry policy (Http1.kt:1276-1307)

| Request | Retried? | Pinned by |
| --- | --- | --- |
| GET / HEAD / OPTIONS | yes: up to 2 attempts, plus one free retry when a pooled socket turns out stale (it costs nothing and lost nothing); a retry never takes another pooled socket | RelayLimitsTest.retryAfterAStalePooledSocketOpensAFreshConnectionEvenWhenSeveralIdleOnesAreDead, ProxyFailureInjectionTest.getRecoversWhenOnlyTheFirstConnectionBreaks |
| POST that reached an origin | never: a slow origin is not a stale socket, the POST is there once | RelayLimitsTest.postOnAPooledSocketThatTimesOutWaitingForTheAnswerIsNotSentTwice |
| POST on a silently-dead pooled socket | retried once on a fresh socket, exactly one POST ever reaches an origin | RelayLimitsTest.postAfterTheOriginClosedThePooledSocketIsRetriedOnceAndSucceeds, ProxyFailureInjectionTest.aStalePooledSocketDoesNotLoseAPost |
| POST on a pooled socket that TIMED OUT before any answer byte | only when the api is read-only (player, next, browse, search, guide, att/get, get_*): the origin may have processed it, so a mutation (log_event, comment, like, subscribe, playlist edits) is never replayed on a timeout (Http1.kt isReadOnlyApi :518) | RelayLimitsTest.readOnlyApiPostsAreReplayedOnAFreshSocketAfterAPooledTimeout, mutatingApiPostsAreNeverReplayedAfterATimeout |

## Places a client could wait without a bound

None found in the audit, with one deliberate exception: a streamed upload has no TOTAL time, only the per-read idle timeout (docs/UPLOADS.md) — a browser that keeps its upload dripping inside each idle window may hold its session, bounded only by the session cap. Every other wait ends: head/body/stream by their total deadlines, handshakes by Watch.closeAfter, writes to a peer that stopped reading by StallGuardOut, pooled-socket reuse by a staleness probe, keep-alive idle by MITM_IDLE_MS.
