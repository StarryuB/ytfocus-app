# Relay chaos model

A discrete-event resource model of the TCP bridge
(`app/src/main/java/com/ytfocus/app/vpn/TcpBridge.kt`) and the origin pool
(`app/src/main/java/com/ytfocus/app/proxy/OriginPool.kt`).

Question answered: when the origin misbehaves, do file descriptors and threads
return to baseline, and do the peaks stay inside the coded caps? Virtual time:
the event queue jumps between events, so a 5 minute stall guard or a 30 minute
idle limit costs nothing to simulate. Every transition in the model names the
code branch it stands for; a branch that freed nothing would show up as a
nonzero final count.

## Run

```
node chaos-model.mjs
```

Exit code 1 = at least one scenario ended with a leak or over a cap. The
numbers of the last run are in `results.md`.

## Scenarios

| scenario | origin behavior | what is checked |
|---|---|---|
| rst-mid-body | answers, then resets mid-response | read throws -> sendFinAndRst -> kill: fd, worker, pump all freed |
| half-fin-client-still-open | closes only its send side; the client keeps writing | EOF -> FIN to the client, the linger is bounded at 2 s, the worker finally closes the socket; the pump sees dead within one poll |
| byte-drip-then-close | one byte per second for 60 s, then closes | a drip is activity: the flow is held by design (1 fd, 2 threads each) and freed when the origin finally closes |
| origin-close-while-client-writes | RST arrives while the client still uploads | the pump write fails, sendFinAndRst, both threads end |
| silent-origin-stall-guard | accepts, never reads, never closes | the upload write blocks; the stall guard closes the socket at 300 s and the flow unwinds |
| 10k-parallel-short | 10k short connections inside 600 ms | the flow table caps at 256 (heap >= 256 MiB), the rest get a RST at the door; peaks stay inside 256 fds / 512 threads; the table drains to zero |
| origin-pool-chaos | good host with idle-RSTs, a handshake that resets, a drip-fed handshake, a stuck resolver, warm-up races, a network change mid-run | idle sockets stay under 32 total / 8 per host; a drip-fed handshake is cut at 15 s by the handshake deadline; at most 4 resolver slots, freed at the OS ceiling; clear() on a network change drops every idle socket; the 10 s sweeper drains the rest |

## Caps taken from the code

flow table 256 (`flowLimit` on a heap of 256 MiB or more), first-flight
deadline 10 s, upstream read tick 1 s, idle kill 5 min (YouTube names) / 30 min
(anything else), upload stall guard 5 min, post-FIN linger 2 s, bridge direct
connect 10 s, origin connect 15 s, origin TLS handshake 15 s, name lookup 5 s
with at most 4 resolver threads, idle origin TTL 30 s swept every 10 s,
warm-up claim wait 16 s, idle pool caps 8 per host and 32 total.
