package com.ytfocus.app.proxy

import java.util.concurrent.atomic.AtomicInteger

/** Caps concurrent blind tunnels so a flood of CONNECTs cannot grow the thread pool without bound. */
internal class TunnelLimiter(private val max: Int) {
    private val n = AtomicInteger()
    val active: Int get() = n.get()
    fun tryAcquire(): Boolean {
        while (true) {
            val c = n.get()
            if (c >= max) return false
            if (n.compareAndSet(c, c + 1)) return true
        }
    }
    private val rej = AtomicInteger()
    val refused: Int get() = rej.get()
    /** Counts one refused tunnel; returns the running total. */
    fun noteRefused(): Int = rej.incrementAndGet()
    fun release() { n.updateAndGet { if (it > 0) it - 1 else 0 } }
}

/** Runs [block] under the cap. A refused tunnel closes the client here, so the browser sees the refusal at once. */
internal fun guardedTunnel(limiter: TunnelLimiter, client: java.net.Socket, block: () -> Unit): Boolean {
    if (!limiter.tryAcquire()) { runCatching { client.close() }; return false }
    try { block() } finally { limiter.release() }
    return true
}

/** Log the first few refusals and every 100th: a flood of CONNECTs must not flood logcat. */
internal fun shouldLogRefusal(n: Int): Boolean = n <= 5 || n % 100 == 0
