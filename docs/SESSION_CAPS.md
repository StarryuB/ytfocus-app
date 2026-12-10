# Concurrency caps: sessions, threads, origin sockets, and what a newcomer sees at the ceiling

Every cap in the proxy, what happens when it is reached, and what frees the slot. Nothing queues: a refusal is always an immediate close, so the browser learns at once and retries instead of waiting behind a line it cannot see.

| Cap | Value | At the ceiling the newcomer gets | Slot freed by | Pinned by |
| --- | --- | --- | --- | --- |
| MITM sessions (MAX_MITM_SESSIONS, SlowGuards.kt:17) | 64 | closed at once at the door, counted and logged (first 5 refusals, then every 100th, so a flood does not flood logcat) (ProxyServer.kt:203-205) | the session's finally releases it (TunnelLimiter guardedTunnel); a vanished client ends its exchange by EOF or a deadline, never holds a slot | ytf-TunnelLimiterTest, ytf-TunnelRefusalTest |
| blind tunnels (MAX_TUNNELS, SlowGuards.kt:23) | 128 | same: closed at the door | same | ytf-TunnelLimiterTest, ytf-TunnelRefusalTest |
| handler threads (MAX_HANDLER_THREADS = tunnels + sessions + 64 margin, ProxyServer.kt:123) | 256 | SynchronousQueue: no queueing; a task with no thread is refused and only that connection closes (submitOrClose), the accept loop keeps listening; a pthread_create OutOfMemoryError refuses one connection, never ends the proxy | thread idle 60 s, or the exchange ending | ThreadFdCeilingTest (988-thread / 1008-FD ceilings, idle pooled origins and warm connects counted, heap OOM not swallowed), AcceptLoopTest |
| origin idle pool per host (OriginPool.MAX_IDLE_PER_HOST :234) | 8 | not a refusal: extra sockets are just dropped | TTL + staleness probe before reuse | OriginPoolStaleTest |
| origin warm connects (OriginPool.MAX_WARMING :237) | 4 | best effort stops; the borrower connects on its own | the connect finishing | ThreadFdCeilingTest.theFdCeilingCountsIdlePooledOriginsAndWarmConnects |
| active origin connections | no own cap | one per session/tunnel, so bounded by the session and tunnel caps and the FD ceiling | the exchange ending | ThreadFdCeilingTest |
| body/heap budgets (BodyBudget, TailBudget) | see HeapCap | not a refusal: the body streams unrewritten | the body ending | BodyBudgetBoundaryTest, ChunkedChargeTest |

## Fairness between clients

There is no per-client fairness, on purpose: the proxy serves one device, every client is a local app, and the filtered set is a handful of browser packages. One app opening many YouTube tabs CAN hold all 64 MITM slots at once; the protection is that no session can drip past its total deadline (SlowGuards.kt:14-16: a byte inside each per-read timeout used to hold a slot for ever, 64 drips refused every new MITM connection), so the starvation ends in seconds, and the refused newcomer is closed at once so it retries into a freed slot. A fairness counter per client would add state without a real adversary: the "attacker" would be the user's own browser.

## Spots to watch

- Refusal is a bare close, not a 503 with Retry-After: deliberate (the client is a browser on localhost; it retries), but it means a saturated proxy looks like dropped connections, not a clean error page.
- A single app can still take the whole MITM cap for up to one total deadline; acceptable on one device, worth revisiting only if the proxy ever serves more than one user.
- The thread margin (64) also covers connections still reading their CONNECT head; a slow-loris on many fresh connections is bounded by the head total deadline, not by the margin.
