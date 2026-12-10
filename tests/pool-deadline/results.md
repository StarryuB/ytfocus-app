# Handshake deadline race

Model: `deadline-race.mjs` (run: `node deadline-race.mjs`, exit 0).

## The race

`Watch.closeAfter(ms, socket)` schedules a one-shot close on the shared watch
thread. The caller pattern (both the origin-pool connect and the MITM browser
handshake) is:

```
val hsKill = Watch.closeAfter(handshakeMs, socket)
try { s.startHandshake() } finally { hsKill.cancel(false) }
```

`ScheduledFuture.cancel(false)` only stops a task that is still queued. A task
the watch thread already picked up is RUNNING: `cancel(false)` returns false
and delivers no interrupt, and the task body runs to the end. So when the
handshake returns just before the deadline and the watch thread picks the task
up before the connect thread reaches the `finally`, the close fires on a
socket whose TLS handshake already completed. The connection is killed the
moment it became usable; the caller only finds out on the next read or write.

## Model output

```
PASS  prefix / caller-cancel-first: no live close  (cancel(false) -> true, task removed)
PASS  fixed / caller-cancel-first: no live close
PASS  prefix / executor-first: THE RACE - a live socket is closed (RED)
      (executor: task RUNNING | task: plain.close() | caller: cancel(false) -> false (already done, no interrupt))
PASS  fixed  / executor-first: the done flag prevents the close (GREEN)
      (executor: task RUNNING | task: done flag set, skip close | caller: cancel(false) -> false)
PASS  prefix / handshake overdue: the task still closes
PASS  fixed / handshake overdue: the task still closes
```

The unlucky interleaving is a legal schedule under ScheduledThreadPoolExecutor
semantics; nothing orders the watch thread behind the connect thread.

## The fix

`closeAfter` takes an optional guard checked inside the task body (the only
place a running task can still be stopped). Each caller sets a handshake-done
flag right after the handshake returns; an overdue handshake still gets its
socket closed exactly as before. The guard parameter is new and last, with a
default, so existing callers compile unchanged.
