# Relay chaos model results

`node chaos-model.mjs`, exit 0. Virtual time; counts are modelled file
descriptors and threads. "end" is after every event has run: anything nonzero
there is a leaked resource.

| scenario | peak while running | end (flows / fds / threads) | verdict |
|---|---|---|---|
| rst-mid-body | 50 flows | 0 / 0 / 0 | PASS |
| half-fin-client-still-open | 30 flows | 0 / 0 / 0 | PASS |
| byte-drip-then-close | 10 flows, 10 fds, 20 threads (held while the drip is active, by design) | 0 / 0 / 0 | PASS |
| origin-close-while-client-writes | 40 flows | 0 / 0 / 0 | PASS |
| silent-origin-stall-guard | 10 flows, 10 fds, 20 threads until the 300 s guard fires | 0 / 0 / 0 | PASS |
| 10k-parallel-short | 256 flows (cap 256), 255 fds, 426 threads; 9744 refused with a RST at the door | 0 / 0 / 0 | PASS |
| origin-pool-chaos | idle 3 (cap 32), 1 warm-up thread, 4 resolver slots (cap 4) | idle 0, warming 0, fds 0, threads 0 | PASS |

## Close-branch inventory

Every branch that ends a flow or frees a socket, and the model transition that
covers it. Read on the sources this model was built against.

### TcpBridge.kt

| code branch | frees | model transition |
|---|---|---|
| handle(): RST inside the receive window -> kill() | flow slot, upstream fd, both threads | client RST step |
| handle(): a SYN with a new ISN on a live 4-tuple -> kill() of the old flow | the old flow | covered by the kill() transition |
| handle(): data after the client FIN -> sendRst + kill() | the flow | client data step after FIN |
| handle(): SYN over the flow limit -> RST at the door | nothing held (no flow created) | refused counter in 10k-parallel-short |
| handle(): pool.execute failure -> flows.remove + RST | the slot, no thread ever started | admission path |
| handle(): client FIN -> EMPTY into toUp | ends the pump thread | onClientFin |
| kill(): dead, flows.remove, up.close(), EMPTY, notifyAll | fd + wakes both threads | BridgeFlow.kill |
| worker(): first-flight deadline 10 s | the worker thread | first-flight timer |
| worker(): dead or clientClosed with an empty first flight -> return | worker thread, no socket yet | connect() entry checks |
| worker(): kill() raced the connect -> s.close() + return | the fresh fd | connect callback on dead |
| worker(): proxy CONNECT refused -> sendFinAndRst | fd, threads | origin 'refuse' |
| worker(): upstream EOF -> FIN to the client, linger <= 2 s (the pump join counts inside it), finally | fd, both threads | eofPath |
| worker(): read throws (origin RST) -> sendFinAndRst, finally | fd, both threads | origin rst callback |
| worker(): idle past IdlePolicy (5 min YouTube, 30 min other) -> sendFinAndRst | fd, both threads | read-loop tick |
| worker(): sendData sees dead (e.g. the zero-window kill) -> return, finally | fd, both threads | tick on dead |
| worker() finally: up.close(), dead, flows.remove | the backstop every path lands in | endWorker |
| pump(): EMPTY -> shutdownOutput -> break | pump thread | onClientFin |
| pump(): write to a dead origin -> sendFinAndRst or kill, close | fd, pump thread | write-fail path |
| pump(): a write blocked 300 s -> the stall guard closes the socket, the write fails | fd, both threads | silent-origin-stall-guard |
| pump() finally: Watch.remove | the guard set entry | folded into endPump |
| dnsFlow(): idle 30 s / bad framing -> sendFinAndRst; EOF -> FIN + linger | the DNS flow (no socket) | branch read, same transitions as eofPath/finAndRst |
| resetFlows() / shutdown() | every flow, then the pool | not scenario-driven; same kill() transition |

### OriginPool.kt

| code branch | frees | model transition |
|---|---|---|
| borrow(): an idle socket that is closed, past the TTL, has unsolicited bytes, or fails the 1 ms probe read -> close | the fd | usable() check on reuse |
| borrow(fresh = true): every idle sibling of the host -> close | the fds | fresh borrow |
| borrow(): a warm-up claim that times out or failed -> the late socket is closed by whenComplete | the fd | WARM_WAIT timeout path |
| warm(): connect failure -> nothing to free; unclaimed success -> giveBack; claimed -> the future | the warm thread ends in all three | warm() completion |
| giveBack(): TTL sweep of every host, then dead / dirty / old-generation / over-cap sockets -> close, outside the lock | fds | giveBack drops |
| clear(): generation++, every idle socket -> close | all idle fds | network-change step |
| sweepIdle(): past-TTL or dead idle sockets -> close (driven every 10 s) | fds | sweeper |
| connect(): openOrClose on setup failure; a failed handshake closes the plain socket | the plain fd | rst / blackhole behaviors |
| connect(): a drip-fed handshake is closed by Watch.closeAfter at 15 s | the plain fd and the connect thread | drip handshake behavior |
| BoundedDns: at most 4 resolver threads, a lookup past 5 s is cancelled; a resolver that ignores the interrupt still ends at the OS ceiling | threads bounded at 4 | stuck-DNS behavior |

## Conclusion

No leaked file descriptor or thread in any scenario: every count returns to
baseline and every peak stays inside the coded caps. Two bounded-by-design
holdings are visible in the numbers, not leaks: a dripping origin holds its
flow (1 fd, 2 threads) because every byte resets the idle clock, and a silent
origin holds the flow until the 300 s stall guard fires. No code change came
out of this run.
