# Downloads / playback through the proxy

Read at 0561a247. Scope first: `FilterConfig.isTarget` is `youtube.com` and subdomains only, and
`ProxyServer.kt:199` tunnels every other CONNECT host. **googlevideo.com is NOT a target**: video bytes are a
blind TLS tunnel (Tunnel.kt, idle limit 300 s), so Http1 sees only youtube.com pages, youtubei JSON and static
subresources. Per item:

## Range requests / 206 Partial Content
- Request: `Range` is forwarded. It is dropped only together with `If-Range` on a rewritable GET/HEAD
  (Http1.kt relayImpl, dropRange), so a revalidation cannot splice a 206 from a changed file.
- Response: `partial = statusCode == 206` makes isHtml/isJson false: a 206 is never rewritten, Content-Range is
  kept, and (not a rewrite candidate) it streams. RAM: flat 32 KB. Pins: Http1ResponseModelTest (206 in the
  framing oracle), CacheRewriteTest.

## Transfer-Encoding: chunked responses
- De-chunked by ChunkedIn (Http1.kt:312-341). Trailers are read and dropped up to TRAILER_CAP = 256 KB
  (Http1.kt:310,306-314); past the cap the rest is left unread and the origin socket is simply not pooled - a
  long trailer can no longer turn a COMPLETE body into a 502 (pin: manyTrailersDoNotTurnACompleteBodyIntoAnError).
- Buffered + rewritten when a candidate and <= MAX_REWRITE; otherwise streamed, re-chunked to the client
  (relayImpl emit). RAM: flat 32 KB streamed. Pins: bigChunkedNonHtmlIsStreamedAndStaysValidChunkedFraming,
  html30MbChunkedTimes8PassesThrough.

## Content-Encoding with JSON/HTML rewrite (compression bomb?)
- Buffered path: gunzip (Http1.kt:659) decodes with cap rewriteCapHtml() (Http1.kt:251, about 6 MB, heap-scaled).
  Over the cap the decode throws, decodeForRewrite returns null and the ORIGINAL gzipped body passes through
  untouched with its headers (br-skip log line). A 1 MB gzip therefore decodes to at most ~6 MB, never 1 GB.
  The decoded size is charged from the trailer ISIZE before decode and re-charged for the real size after
  (pin: the ISIZE-lies-small guard in Http1BodyFramingRedTest).
- deflate: decoded like gzip, both the zlib-wrapped form RFC 9110 8.4.1.2 names and the raw stream some servers send
  (Http1.inflate), under the same cap and budget; the client is answered as `Content-Encoding: identity` with a
  Content-Length that matches the rewritten body. A body that carries the deflate label but inflates neither way is
  treated as identity when it is plain UTF-8 text (it was never compressed), and only a binary body is passed through
  untouched. Pins: ContentEncodingDecodeTest (the four deflate fixtures).
- br / zstd: never decoded; the body passes through untouched and loud (pin: unknownEncodingBrPageIsPassedThroughUntouchedTimes8,
  brotliJsonIsCountedAsSkipped).
- A labelled body that cannot be decoded (br, zstd, a damaged gzip or a binary deflate) passes through byte for byte, and
  it is not silent: the `br-skip` log line names the encoding, and a navigation is counted in InjectEvidence.pageSkipped
  ("Pages shown without filtering: N" on Home). Only requests that declare `Sec-Fetch-Dest: document` are counted, so a
  subresource that cannot be decoded is not reported as a page the user saw unfiltered.
- Streamed head-first HTML: decoded on the fly through MultiMemberGzipIn(tee, MAX_BODY = 64 MB) (Http1.kt:765).
  Worst case: a page whose gzip inflates past 64 MB ends the stream mid-way - the client sees a truncated page
  (connection close), RAM stays flat. YouTube pages are ~1-3 MB decoded.

## Responses over 64 MB
Over MAX_REWRITE (6 MB) they are already streamed, never buffered (bufferOk in relayImpl). RAM: flat 32 KB.
Pins: html30MbWithLengthTimes8PassesThrough, bigNonHtmlBodiesAreStreamedNotBuffered,
binaryBodiesOverTheBudgetAreStreamedNotBuffered.

## Responses without Content-Length (close-delimited)
Framed as "read to close": originAlive = false, streamed to the client with `Connection: close`; a stall is an
error, never a silent complete page (relayImpl src selection). SSE (text/event-stream) is never held back for
rewriting. Pins: noLengthAndNoChunkingMeansUntilClose, endlessBodyWithoutLengthIsStreamedNotBufferedToExhaustion.
Every streamed (unrewritten) body - subresources, chunked and close-delimited streams, SSE - has a TOTAL time
bound, STREAM_TOTAL_MS = 120 s (SlowGuards.kt, Limits.streamMs), wired as DeadlineIn on the non-candidate source
(Http1.kt relayImpl src selection). Parity with BODY_TOTAL_MS: a full page over the rewrite cap already lives with
120 s, so a subresource of a few MB needs only ~50 KB/s. Long video never takes this path (googlevideo tunnels).
Before this, a byte inside each per-read timeout (30 s) held one of MAX_MITM_SESSIONS = 64 sessions for ever; 64
such drips made ProxyServer refuse every new MITM connection (the 65th is closed at once, TunnelLimiter).
Pins: originThatDripsAStreamedSubresourceBodyIsCutAtTheTotalStreamDeadline,
aStreamedSubresourceInsideTheStreamDeadlineCompletesWhole_regression, aBigFastStreamIsNotCutByTheStreamDeadline_regression.

Which non-candidate youtube.com responses could legitimately live past 120 s (from code and fixtures, not guesses):
- SSE (text/event-stream): the relay deliberately streams it as it arrives (bufferOk comment in relayImpl) and
  unframedEventStreamIsForwardedAsItArrivesNotAfterTheOriginCloses / chunkedEventStreamIsForwardedAsItArrives /
  aSteadyStreamIsNotCutByTheIdleReadTimeout pin that. No fixture in tests/ or tools/ shows a youtube.com endpoint
  answering event-stream, so none is known to exist; if one does, it is now cut at 120 s and an EventSource client
  reconnects automatically (a cut stream is an error, never a silent complete page).
- youtubei long-poll (live surfaces): the wait before the FIRST byte of the answer head is already bounded by the
  per-read origin timeout (ORIGIN_READ_TIMEOUT_MS = 30 s; the head total deadline starts at the first byte,
  relayImpl respDl), so a poll held longer than 30 s failed before this change too; once bytes flow the body is a
  small JSON that finishes in well under 120 s. Live chat's own realtime channel is a WebSocket
  (/youtubei/v1/live_chat/ws, WsUpgradeTimeoutTest) which is refused 501 either way.
- Everything else MITM'd is a page, a youtubei JSON or a static subresource (script/css/font/image), all of which
  complete in seconds on any connection that works at all.

## HEAD
noBody: answered with headers only, the origin's own Content-Length kept (it describes the GET). Pins:
headAndBodylessStatusesHaveNoBodyWhateverTheHeadersSay, headAnswerForABigPageHasNoBodyAndFreesTheBudgets.

## 304
noBody, passes framed. Document validators (If-None-Match/If-Modified-Since) are stripped upstream on rewritable
GET/HEAD, so a page revalidation is a plain GET and a 304 for it cannot resurrect a page cached under another
filter state; subresource validators are forwarded. Pins: origin304ForADocumentPassesThroughFramed,
documentConditionalsAreNotForwarded, scriptConditionalsAreForwarded.

## Upgrade / WebSocket / HTTP-2
- A request with Upgrade (or CONNECT) is refused 501 before anything is forwarded (relayImpl isUpgrade check).
- The forged TLS context negotiates no ALPN, so browsers speak HTTP/1.1; an h2 preface is refused 400 by the
  REQUEST_LINE check. No h2 push exists on h1.
- YouTube web playback needs no WebSocket to youtube.com (media bytes tunnel via googlevideo). If a youtube.com
  feature (e.g. some live surfaces) opens a WebSocket it gets 501 and the page's fallback (youtubei long-poll,
  which the proxy carries) is used. Worst case: a live feature degrades; filtering is never weakened.

## Worst RAM per flow (all charged to BodyBudget, shared, LIMIT 40 MB or a fifth of the heap)
- Buffered rewritten page/JSON: raw <= 6 MB + decoded <= ~6 MB + up to 8x pipeline charge (decoded + String +
  rewritten + bytes); a lone flow is always admitted (takeOrAlone), a busy budget streams the body unrewritten.
- Everything else: flat 32 KB buffers.

No defect found on this path at 0561a247. The one found later - trickling non-candidate streams had no total
time bound - is closed by STREAM_TOTAL_MS (see above). Residual documented risk: the 64 MB streamed-gzip cutoff
(truncated page).
