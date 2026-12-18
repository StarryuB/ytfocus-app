# Media hosts, tunnels and Range/206 (audit 2026-12-08, no defect)

Which hosts the proxy decrypts and which it tunnels, where YouTube's real media bytes flow, and
how byte ranges behave on each path.

## Host -> route table

The CONNECT dispatcher decides per host (ProxyServer.kt:200-220):

| Host | Route | Why |
| --- | --- | --- |
| `youtube.com`, `*.youtube.com` | MITM (decrypt, filter, relay) | `FilterConfig.isTarget` (FilterConfig.kt:152-158): exact domain or subdomain, ASCII-only, host-alphabet only |
| `*.googlevideo.com` (video/audio streams) | tunnel, blind | not a youtube.com name: `isTarget` false |
| `i.ytimg.com`, `yt3.ggpht.com` (thumbnails) | tunnel, blind | same |
| everything else | tunnel, blind | same |

A tunnel is a raw byte copy after `200 Connection Established` (ProxyServer.kt:214 (Established)): TLS runs
end-to-end between browser and origin and the proxy never parses a byte. So the actual YouTube
media - `/videoplayback` on googlevideo, thumbnails on ytimg - never crosses the relay at all.
Range, 206, Accept-Ranges and If-Range on those URLs are purely browser<->origin; the proxy
cannot get them wrong. The 5-minute MITM pause after repeated handshake rejections
(ProxyServer.kt:213-218) only ever applies to youtube.com hosts.

## Range through the MITM relay (youtube.com hosts)

Media-type requests can still arrive on youtube.com itself, and the relay handles them as
pass-through:

- A request whose Sec-Fetch-Dest is script/style/image/font/audio/video/track is never rewritten
  (`Http1.kt:376 (PASS_THROUGH_DESTS)`, `Http1.kt:405-408 (rewritableKind)`), so its Range header
  is forwarded verbatim and its Accept-Encoding is preserved rather than replaced
  (`Http1.kt:410-414 (upstreamAcceptEncoding)`; pinned RelayRangeTest.kt:104, :114).
- A 206 answer is never treated as a document: `Http1.kt:1208 (partial)` forces isHtml/isJson
  false, so no injection and no JSON filtering touch the bytes, and Content-Range/Content-Length
  stay true (RelayRangeTest.kt:104-130, RelayLimitsTest.kt:1559, :1543). A 206 that lies about
  being text/html is still not rewritten (RelayRangeTest.kt:141).
- Accept-Ranges is not in SKIP_RESP (`Http1.kt:20-24`): the origin's advertisement reaches the
  browser, so the media element knows seeking is possible (pinned
  RelayRangeTest.acceptRangesAdvertisementReachesTheClient).
- A 416 range miss is passed through with its Content-Range (RelayRangeTest.kt:136).
- br/zstd-compressed media is relayed byte for byte, Content-Encoding header intact
  (RelayRangeTest.kt:114).

## If-Range and seeking

Validators are stripped only where the relay rewrites: a rewritable document GET/HEAD drops
If-None-Match/If-Modified-Since/If-Match/If-Unmodified-Since/If-Range
(`Http1.kt:83 (CONDITIONAL_REQ)`, `Http1.kt:1067-1078`), and when If-Range goes, Range goes with
it - the origin then answers 200 with the whole page instead of a 206 spliced from a changed
representation the filter no longer matches (CacheRewriteTest.kt:105). On a media request nothing
is rewritten, so If-Range and Range both reach the origin and it decides 206 vs 200 per RFC 9110
13.1.5 (pinned RelayRangeTest.ifRangeAndRangeOnAMediaRequestReachTheOrigin).

Seeking in practice: the video element fetches ranges from googlevideo (tunnel, untouched), so
playback seeking is unaffected by the proxy on every path.

## Large media bodies and the rewrite budget

Only rewritable bodies are buffered and charged to BodyBudget. Media is pass-through and streams
unbuffered: a 3 MB media chunk arrives intact (RelayRangeTest.kt:130), and the streamed-upload /
streamed-body budget paths never engage for it. The total-time guards (TIMEOUT_OUTCOMES.md) still
bound a stalled media stream like any other connection, but no size budget rewrites or truncates
media bytes.
