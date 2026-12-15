package com.ytfocus.app.proxy

import java.io.OutputStream
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.ScheduledThreadPoolExecutor
import java.util.concurrent.TimeUnit

/** Total time a buffered request or response body may take, however many bytes trickle in (soTimeout alone is per read). */
internal const val BODY_TOTAL_MS = 120_000L
/** Total time one streamed (unrewritten) response body may take, however many bytes trickle in: subresources (scripts, css, images), chunked and close-delimited streams. Long video goes through a blind tunnel and never takes this path; a full page over the rewrite cap already lives with this same bound (BODY_TOTAL_MS). Without it a byte inside each per-read timeout (ORIGIN_READ_TIMEOUT_MS) holds one of MAX_MITM_SESSIONS sessions for ever: 64 drips refuse every new MITM connection. */
internal const val STREAM_TOTAL_MS = 120_000L
/** Most MITM sessions at once. The 65th is closed at once and logged (TunnelLimiter caps blind tunnels at 128 (MAX_TUNNELS); MITM sessions had no cap). */
internal const val MAX_MITM_SESSIONS = 64
/** A write to the browser that makes no progress this long ends the session (a Socket write has no timeout). */
internal const val MITM_WRITE_STALL_MS = 120_000L
/** Threads the handler pool may hold: every tunnel, every MITM session and a margin for connections still reading their CONNECT head. */
/** Blind tunnels at once (each: a handler thread + a tunnel-up thread). The next one is closed at the door. */
internal const val MAX_TUNNELS = 128
internal const val MAX_HANDLER_THREADS = MAX_TUNNELS + MAX_MITM_SESSIONS + 64

/** pthread_create failed (no address space or thread slots left). ART reports it as an OutOfMemoryError; it must refuse ONE connection, not end the proxy or the tun loop. A heap OutOfMemoryError is not this and is rethrown. */
internal fun isThreadStartFailure(t: Throwable): Boolean = t is OutOfMemoryError && (t.message.orEmpty().let { it.contains("pthread_create") || it.contains("native thread") })

/** One shared daemon thread that closes sockets whose write or handshake overran. */
internal object Watch {
    private val guards = ConcurrentHashMap.newKeySet<StallGuardOut>()
    private val ex: ScheduledThreadPoolExecutor by lazy {
        ScheduledThreadPoolExecutor(1) { r -> Thread(r, "ytf-watch").apply { isDaemon = true } }.also { e ->
            e.removeOnCancelPolicy = true
        }
    }
    /** A sweep is queued or running (at most one). With no guard there is nothing to check, so the sweep parks: it used to be a fixed 1 s task for the life of the process, empty set and after Stop included (one thread wake a second the app did not need). [add] starts it again. */
    private val sweeping = java.util.concurrent.atomic.AtomicBoolean(false)
    fun add(g: StallGuardOut) { guards.add(g); ensureSweep() }
    fun remove(g: StallGuardOut) { guards.remove(g) }
    private fun ensureSweep() {
        if (!sweeping.compareAndSet(false, true)) return
        try { ex.schedule({ sweepOnce() }, 1, TimeUnit.SECONDS) } catch (_: Throwable) { sweeping.set(false) }
    }
    private fun sweepOnce() {
        try { sweep() } finally {
            if (guards.isEmpty()) {
                sweeping.set(false)
                if (guards.isNotEmpty()) ensureSweep()   /* a guard added between the sweep and the flag clear must not wait for the next add */
            } else try { ex.schedule({ sweepOnce() }, 1, TimeUnit.SECONDS) } catch (_: Throwable) { sweeping.set(false) }
        }
    }
    private fun sweep() { val now = System.nanoTime(); for (g in guards) try { g.checkStalled(now) } catch (_: Throwable) {} }
    /** Runs [task] every [periodMs] on the watch thread (it must be short). */
    fun every(periodMs: Long, task: Runnable): ScheduledFuture<*> = ex.scheduleWithFixedDelay({ try { task.run() } catch (e: Throwable) { ProxyLog.w("watch task failed, kept: ${e.message}") } }, periodMs, periodMs, TimeUnit.MILLISECONDS)   /* an exception would end this task for good (the future keeps it, nobody reads it) */
    /** Closes [s] after [ms] unless the returned future is cancelled first (the TLS handshake as a whole, not per read).
     A task that already started running ignores cancel(false) (no interrupt): [unless] is checked inside the task body,
     so a caller whose guarded work finished just before the deadline still never sees its live socket closed. */
    fun closeAfter(ms: Long, s: Socket, unless: () -> Boolean = { false }): ScheduledFuture<*> = ex.schedule({ if (!unless()) try { s.close() } catch (_: Exception) {} }, ms, TimeUnit.MILLISECONDS)
}

/** Reports a write that has been blocked for [stallMs] (see [Watch]); the callback closes the sockets, which fails the blocked write.
 [clock] is the stall clock: the one source for arming [since] and for the [checkStalled] deadline, so a test can hand the guard its
 own clock and the stallMs boundary stays exact instead of depending on how loaded the machine is. Production keeps System.nanoTime. */
internal class StallGuardOut(private val out: OutputStream, private val stallMs: Long, private val clock: () -> Long = System::nanoTime, private val onStall: () -> Unit) : OutputStream() {
    @Volatile private var busy = false
    @Volatile private var since = 0L
    @Volatile private var fired = false
    private inline fun <T> guarded(block: () -> T): T { since = clock(); busy = true; try { return block() } finally { busy = false } }
    override fun write(b: Int) = guarded { out.write(b) }
    override fun write(b: ByteArray, off: Int, len: Int) = guarded { out.write(b, off, len) }
    override fun flush() = guarded { out.flush() }
    override fun close() = out.close()
    fun checkStalled(now: Long) { if (busy && !fired && (now - since) / 1_000_000 >= stallMs) { fired = true; onStall() } }
}

/** Runs [task] on [pool]. A pool at its ceiling cannot take it: the connection is closed and false returned, so the accept loop keeps going. */
internal fun submitOrClose(pool: Executor, c: Socket, task: Runnable): Boolean =
    try { pool.execute(task); true } catch (e: RejectedExecutionException) { try { c.close() } catch (_: Exception) {}; false }
    catch (e: OutOfMemoryError) { if (!isThreadStartFailure(e)) throw e; try { c.close() } catch (_: Exception) {}; false }
