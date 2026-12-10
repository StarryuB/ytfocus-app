# Timeout map

Every hop of a request, with the constant that bounds it and why. The constants are
scanned by `TimeoutConsistencyTest`, which also pins the ordering rules below.

| Stage | Constant | Value | Why |
| --- | --- | --- | --- |
| Client request head, one read | `CLIENT_HEAD_READ_MS` (ProxyServer) | 30 s | Generous per-read cap; the total head budget below is what actually ends a stalled head. Reset to none once the head is parsed, so slow responses are governed by origin timeouts instead. |
| Client request head, total | `HEAD_TOTAL_MS` (ProxyServer) | 15 s | Whole head must arrive in 15 s. A slow-loris drip is cut by this, not by the 30 s per-read cap. |
| MITM handshake with the client | `MITM_HANDSHAKE_MS` (MitmSession) | 15 s | TLS handshake to the browser; same 15 s budget as connect/head so a stuck handshake can't hold a worker. |
| MITM keep-alive, idle | `MITM_IDLE_MS` (MitmSession) | 120 s | An idle keep-alive connection to the browser is closed after 2 min. Never fires mid-response: the origin read timeout (30 s) ends a slow answer first. |
| Origin TCP connect | `ORIGIN_CONNECT_TIMEOUT_MS` (OriginPool; also tunnel + plain relay) | 15 s | 15 s per connect to an origin. YouTube answers in well under this on mobile data; a hung connect would otherwise park a worker. |
| Origin read | `ORIGIN_READ_TIMEOUT_MS` (OriginPool) | 30 s | One read from an origin. Sits above the connect timeout and equals the plain relay's, so the fallback path is exactly as patient as the MITM one. |
| Origin TLS handshake | `ORIGIN_HANDSHAKE_MS` (OriginPool) | 15 s | The whole handshake with an origin, one deadline on the raw socket (Watch.closeAfter, same pattern as the client handshake). A ServerHello dripped a byte at a time used to stay inside the 30 s per-read cap forever and hold a handler thread. |
| Plain relay read | `PLAIN_READ_TIMEOUT_MS` (PlainRelay) | 30 s | Same patience as the MITM path; on a hard cut the relay sends RST so the browser shows an error instead of a silent half-page. |
| Plain relay write to the client | `PLAIN_WRITE_STALL_MS` (PlainRelay) | 30 s | A browser that stopped reading a plain answer blocked the answer write forever (a Socket write has no timeout); the stall guard closes the client, the same pattern as tunnel and MITM writes. |
| Blind tunnel idle | `Tunnel.IDLE_MS` | 300 s | Idle blind tunnel (video segments, WebSocket frames, anything un-MITM-able). 5 min of silence ends it; media traffic never idles that long. |
| Origin pool idle TTL | `idleTtlMs` (OriginPool) | 30 s | A pooled keep-alive socket to an origin is dropped after 30 s idle and re-probed (a 1 ms read) before reuse, so a stale socket can't be handed out. |
| UDP flow idle | `YtVpnService.UDP_IDLE_MS` (UdpNat) | 30 s | Idle UDP flow in the NAT table. QUIC to YouTube is dropped outright, so this only covers other hosts' UDP. |
| Watchdog tick, healthy | `WatchdogInterval.RUNNING_MS` | 5 min, exact | A healthy running service needs only a slow tick: the process dying is the one case the watchdog covers. Exact, because an inexact alarm may be refused a foreground-service start after a process kill. |
| Watchdog tick, down or lockdown | `Watchdog.INTERVAL_MS` | 60 s, exact | A down service (or "Block connections without VPN", where the browser has no network while down) keeps the fast 60 s tick, with the back-off below when down. |
| Watchdog boot restart | `BOOT_RESTART_MS` | 20 s | After boot or an app update, restart the service once before the first 60 s tick would. The same 20 s is the retry after a failed boot, system (Always-on) or stale start; when the cause is a missing browser the retry is at least 60 s. |
| Watchdog back-off cap | `WatchdogBackoff.MAX_MS` | 10 min | Alarm-found-down retries double 1, 2, 4, 8 min then cap at 10. Lockdown bypasses the back-off (every 60 s tick). |

## Consistency

The test pins that no outer layer cuts a connection before the inner stage it
carries: head-total <= head-read, handshake <= head-read, connect <= read,
plain-read == origin-read, origin-handshake <= origin-read, plain-write-stall == origin-read, MITM idle > origin read, tunnel idle > MITM idle,
boot restart < down-tick (60 s), down-tick <= healthy tick (5 min), and down-tick <= back-off cap. No wrongful-cut
inversion exists today.

## Open: long-poll /youtubei vs the 30 s origin read

YouTube live chat is a long-polled POST (`/youtubei/v1/live_chat/get_live_chat`),
not a WebSocket. If YouTube holds a response open longer than 30 s, the origin
read timeout cuts it and the chat retries. Whether the read timeout should rise
to 60 s for this route is a measurement question: wait for the rig live-chat
job before touching `ORIGIN_READ_TIMEOUT_MS`.

## Every wait, poll, sleep and join (full inventory)

The map above is the per-stage budget and its ordering. Below, every join, wait, poll, sleep and socket timeout in `app/src/main/java/com/ytfocus/app/{proxy,vpn}`, with the mechanism, the bound and what happens when the bound is reached. Read from the code, NOT measured on a device.

## VPN (vpn)

| Spot | Mechanism | Bound | When reached |
|---|---|---|---|
| TcpBridge upload pump | `toUp.poll(500 ms)` in a loop on `!f.dead` | wakes 4x/s to see the flow died | flow ends: loop leaves, socket closed |
| TcpBridge DNS flow | `toUp.poll(200 ms)` + `dnsTcpIdleMs` 30 s idle | 30 s without a query | FIN+RST "dns-idle" |
| TcpBridge first flight | `toUp.poll(200 ms)` inside a 10 s deadline | 10 s to collect the ClientHello | flow goes on without SNI (direct route) |
| TcpBridge origin read | `soTimeout = 1000` per read, idle checked each wake | silent both ways: `idleKillMs` 300 s (YouTube), `idleKillOtherMs` 30 min (others) | FIN+RST "idle", flow slot freed |
| TcpBridge sendData | `f.lock.wait(200)`, woken by every client ACK, wall clock via ZeroWindow | `zeroWindowKillMs` 300 s of shut client window | FIN+RST "zero-window-limit" |
| TcpBridge close drain | `pumpUp.join(2000)` + `Thread.sleep(10)` loop under `until = now + 2 s` | 2 s for the client to ack our FIN | flow is killed regardless |
| YtVpnService DNS over UDP | `soTimeout = left` inside a per-query deadline | DnsUpstream: 1 s per server, 3 s total | null answer, next server, then system resolvers |
| YtVpnService DNS over TCP | connect and every read re-arm `soTimeout = left` | same 3 s total, a trickling server cannot stretch it | falls back to the UDP answer |
| UdpNat sweep | closes UDP flows idle `UDP_IDLE_MS` | 30 s idle, 64 flows max | flow closed, next packet opens a fresh one |
| tun loop (TunReader) | blocking tun fd read; `Thread.sleep(5)` only on a non-blocking empty read | none needed: closing the fd ends the read | exit CLOSED/ERROR triggers teardown and watchdog restart |
| net poll fallback | `Thread.sleep(NetPollPolicy.POLL_MS)` on a daemon thread | 60 s between link checks | none; ends on epoch change or stop |
| link / browser change rebuild | `Thread.sleep(RebuildGate.waitMs)` on a dedicated thread | 5 s debounce, at most 60 s rate limit | rebuilds the tun through the watchdog |
| tearDown | `tun.join(500)` | 500 ms | goes on without the thread |
| Watchdog | alarms, no thread waits | 60 s interval, back-off capped at 10 min, 5 min running tick, 20 s after boot | restarts the filter |

## Proxy (proxy)

| Spot | Mechanism | Bound | When reached |
|---|---|---|---|
| Accepted client socket | `soTimeout = CLIENT_HEAD_READ_MS` before the head is read | 30 s for one read | connection closed |
| Request head (CONNECT or plain) | `readRequestHead` checks `HEAD_TOTAL_MS` after every byte | 15 s total from the first byte, 16 KiB cap | SocketTimeoutException, connection closed |
| Buffered request/response body | `Deadline` / `DeadlineIn`, checked per byte | `BODY_TOTAL_MS` 120 s total | timeout ends the exchange |
| Streamed upload | `setReadTimeout(uploadIdleMs)`; `StallGuardOut` on the origin write | 60 s waiting for the next client byte or a blocked origin write | upload ends; the guard closes the raw socket |
| Response head of the origin | `Deadline(headMs)` | 15 s | timeout ends the exchange |
| Origin socket reads | `soTimeout = ORIGIN_READ_TIMEOUT_MS` (per read; a streaming answer may live longer) | 30 s silent | read fails, exchange ends |
| Origin connect / DNS | `ORIGIN_CONNECT_TIMEOUT_MS`, BoundedDns `DNS_TIMEOUT_MS` | 15 s connect, 5 s lookup, 4 lookups at once | connection refused, fresh socket next time |
| OriginPool warm-up claim | `CompletableFuture.get(warmWaitMs)` | 16 s | request connects on its own; the late socket is closed |
| OriginPool idle sockets | TTL sweep on giveBack and `sweepIdle()` | 30 s idle, 8 per host, 32 total | closed instead of reused |
| MITM client handshake | `soTimeout = handshakeMs` + `Watch.closeAfter(handshakeMs, client)` | 15 s for the whole handshake (a dribbled ClientHello cannot stretch it) | socket closed, connection refused |
| MITM keep-alive | `soTimeout = MITM_IDLE_MS` per read | 120 s silent | session ends, thread freed |
| MITM write to the browser | `StallGuardOut(out, MITM_WRITE_STALL_MS)`, Watch sweeps every 1 s | 120 s without write progress | raw socket closed, blocked write fails |
| Blind tunnel | both sockets `soTimeout` about 1 s, both-silent check; `StallGuardOut` both directions; `t.join(10_000)` at the end | 300 s silent both ways (`Tunnel.IDLE_MS`); 300 s blocked write; 10 s join | both sockets closed, threads freed |
| Plain-HTTP fallback | `u.soTimeout = PLAIN_READ_TIMEOUT_MS` per read | 30 s silent origin | no byte yet: a clean 504; mid-answer: reset so the browser shows an error |
| Body budget wait (BodyHold.takeOrAlone) | `Thread.sleep(50)` at most twice, then gives up | 100 ms on the handler thread | body streams unrewritten, skip counted |
| acceptLoop | blocking `accept()`; `Thread.sleep(retryDelayMs)` after a failed accept | 100 ms between retries | none by design: `close()` on the ServerSocket ends the loop; ending it would route every connection into a dead proxy |
| Watch | one daemon thread, `scheduleWithFixedDelay(1 s)` | sweeps stall guards every 1 s | stalled writes and handshakes are closed |

## Sleeps on request-serving threads

Only two, both bounded and deliberate:

1. `BodyHold.takeOrAlone`: at most 2 x 50 ms while waiting for body-budget room; then the body goes out unrewritten (counted as a skip). A long wait here would delay every filtered page.
2. TcpBridge close drain: 10 ms steps inside a 2 s budget on the flow worker, waiting for the client to ack our FIN.

Every other sleep is on a dedicated daemon thread (net poll, rebuild debounce) or on the accept thread (100 ms after a failed accept).

## Unbounded by design

- `ServerSocket.accept()` in acceptLoop: ends when the socket is closed. The only unbounded wait a dead proxy would turn into an outage if it ended, so it never ends on its own.
- The tun fd read: ends when the fd is closed (stop, teardown).

## Findings (both fixed)

1. Origin TLS handshake in OriginPool.connect had no total deadline: the TCP connect has 15 s and the socket carries `soTimeout = 30 s` per read, but a origin answering one byte every 29 s could hold a handler thread for minutes. Fixed with `ORIGIN_HANDSHAKE_MS` (15 s) through `Watch.closeAfter` on the raw socket, the same pattern the client handshake already had. Behavior test: a drip-fed ServerHello ends inside the deadline.
2. PlainRelay wrote the answer to the client with no stall guard (Tunnel and MitmSession have `StallGuardOut`): a browser that stops reading a plain-HTTP answer could hold the handler thread on a blocked write. Fixed with `PLAIN_WRITE_STALL_MS` (30 s) and a `StallGuardOut` on the client stream. Behavior test: a browser that never reads frees the relay thread.
