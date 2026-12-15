# Redirects (3xx) through the MITM relay

The relay never follows a Location. A 3xx is an ordinary answer: its status and headers pass verbatim (minus the hop-by-hop set), its body is framed and possibly rewritten like any other. Everything a redirect *means* - which method the next request uses (303), whether the upload is resent (307/308), when a loop stops - is the browser's semantics, and the next request is routed by its own SNI like any first request: MITM for a filtered name, blind tunnel otherwise. So a redirect can never move traffic between filtered and unfiltered paths on its own.

| Case | Behavior | Where | Pinned by |
| --- | --- | --- | --- |
| Location: absolute, relative, empty, duplicate lines | forwarded verbatim, in order, never parsed; a bad Location cannot crash the relay or leak a host into it | Http1.kt:58 (clientResponseHeaders) | Redirect3xxEdgeTest.locationLinesPassVerbatimAbsoluteRelativeEmptyAndDuplicate |
| Location line with control bytes | the line is dropped (a line the browser may reject the whole answer for), the rest of the answer stays well-formed | Http1.kt:63 (clientResponseHeaders), Http1.kt:189 (hasControl) | Redirect3xxEdgeTest.aLocationLineWithControlBytesIsDroppedAndTheAnswerStaysWhole |
| 301/302 with a gzip text/html body | a rewrite candidate like any page: decoded, re-framed with a fresh Content-Length, Location untouched | Http1.kt:1161 (relayImpl isHtml), Http1.kt:1294 (relayImpl) | Redirect3xxEdgeTest.aGzipHtml301IsDecodedReframedAndKeepsItsLocation |
| 307/308 with a body (chunked or long) | de-chunked and re-framed whole; resending the upload is the browser's next exchange | Http1.kt:200 (responseFraming: only 1xx/204/304 are no-body) | Redirect3xxEdgeTest.aChunked307KeepsItsBodyWhole, oracle WsSseStreamingOracleTest (301 in the status mix) |
| redirect to an unfiltered host and back | nothing at response time; the next request's SNI routes it (ProxyServer.kt dispatch) | docs/TLS_EDGE.md | ProxyServer dispatch tests |
| redirect loop A to B to A | the relay keeps no redirect state, so 30 hops are 30 independent exchanges; the browser's own cap ends it | (no code: no state) | Http1ResponseKeepAliveFuzzTest (answer independence invariants) |
