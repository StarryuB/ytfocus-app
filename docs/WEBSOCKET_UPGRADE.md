# WebSocket / Upgrade through the proxy (audit 2026-12-08, no defect)

What a WebSocket handshake meets on each path, and why YouTube live chat is not broken by it.

## MITM path (youtube.com hosts): a clean, immediate 501

The relay is a buffered HTTP/1.1 path and cannot relay a protocol switch, so it says so:

- `Http1.kt:963-965`: an Upgrade request (or a nested CONNECT) is refused before the origin is
  contacted. The answer is `Http1.kt:586 (NOT_IMPLEMENTED)`: 501, Content-Length: 0,
  Connection: close. No hang, no half-open state, nothing upstream.
- Detection is header-based (`Http1.kt:582-584 (isUpgrade)`): an `Upgrade` header OR a
  Connection token "upgrade". `Upgrade-Insecure-Requests: 1` is correctly NOT an upgrade
  (pinned RelayLimitsTest.kt:1668).
- Pins: RelayLimitsTest.kt:1663 (connectInsideTheTunnelIs501AndNothingGoesUpstream, 501, nothing upstream), WsUpgradeTimeoutTest.kt:94 (a
  live_chat-named ws URL: 501 + Connection: close + origin never contacted),
  WsUpgradeTimeoutTest.kt:101 (Connection-token-only upgrade).
- The reverse direction is just as strict: an origin that answers 101 uninvited gets the
  connection cut and the client a clean 502 (`Http1.kt:1142`; RelayLimitsTest.kt:1525,
  RelayFuzzTest unsolicited-101 pin). See INTERIM_1XX.md for the full 1xx table.

A browser WebSocket constructor that meets the 501 fails fast - the same failure shape as any
network that blocks WebSockets (corporate proxies, HTTP/2-only paths, where RFC 8441 extended
CONNECT is needed and this HTTP/1.1 relay never speaks it). Page JS that offers a fallback takes
it.

## Tunnel path (every other host): untouched

Non-youtube.com hosts are tunnelled: after `200 Connection Established` the proxy copies raw
bytes both ways (ProxyServer.kt:249-258 tunnel/tunnelInner, Tunnel.run). The TLS session - and
any WebSocket handshake inside it - is end-to-end between browser and origin. WebSockets to
tunneled hosts cannot be broken by the proxy.

## Does YouTube live chat need a WebSocket through the MITM?

No. Evidence, checked 2026-12-08:

- A devtools investigation of the live page (2023, https://qna.habr.com/q/1300508) hunted for
  WebSocket, SSE and service-worker channels and found none: chat arrives via periodic POST
  `https://www.youtube.com/youtubei/v1/live_chat/get_live_chat` fetches whose interval adapts to
  chat activity (server-driven long polling via the continuation's timeout).
- The whole third-party ecosystem (chat overlays, chatterino-yt, yt-chat-proxy and similar) polls
  the same InnerTube `get_live_chat` POST endpoint; a WebSocket-to-youtube.com transport exists in
  none of them.

So the 501 never meets a real YouTube page need: live chat and live chat replay are ordinary
POSTs on the JSON path, which the relay handles (and filters) like any youtubei call. The
watch-page chat iframe (www.youtube.com/live_chat) is a document GET, not an Upgrade. INTERIM_1XX
.md's design note ("YouTube live features are long-polled /youtubei POSTs") stands.

If YouTube ever ships a WebSocket live transport on youtube.com, the failure would be visible and
bounded: ws constructor error -> the page's own fallback (it already long-polls), never a silent
stall, because the refusal is immediate and the connection closes cleanly.
