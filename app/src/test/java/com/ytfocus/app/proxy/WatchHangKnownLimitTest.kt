package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/**
 * lane/watch-close-block, model of docs/THREAD_LIMITS.md row 4. Watch runs the stall sweep, closeAfter and every() tasks (origins.sweepIdle closes SSLSockets) on ONE thread.
 * If one task or callback never returns, no other guard fires until it does. This pins that as a KNOWN LIMIT (characterization, not a wish): it is GREEN by reading.
 * No code path was found that makes such a close hang: the callbacks close raw Sockets (Http1 closes pool.raw(sock) first), and sweepIdle closes idle SSLSockets whose send buffer is empty.
 * UNVERIFIED whether Conscrypt's SSLSocket.close() can block on a dead peer. If a real hang is ever seen on ytf-watch, this test turns the fix (close on a separate thread, or raw close first) into a deliberate change.
 * NOT COMPILED, NOT RUN.
 */
class WatchHangKnownLimitTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private class Blocking : OutputStream() {
        private val gate = CountDownLatch(1)
        @Volatile var writes = 0
        fun release() = gate.countDown()
        override fun write(b: Int) { writes++; gate.await(); throw java.io.IOException("closed") }
        override fun write(b: ByteArray, off: Int, len: Int) { writes++; gate.await(); throw java.io.IOException("closed") }
    }

    @Test fun aWatchTaskThatNeverReturnsHoldsBackEveryStallGuardUntilItReturns() {
        val hang = CountDownLatch(1); val entered = CountDownLatch(1)
        val task = Watch.every(50) { entered.countDown(); try { hang.await() } catch (_: InterruptedException) {} }
        val out = Blocking(); val fired = AtomicInteger()
        val g = StallGuardOut(out, 200) { fired.incrementAndGet(); out.release() }
        Watch.add(g)
        var th: Thread? = null
        try {
            assertTrue("the hanging task started on the watch thread", entered.await(5, TimeUnit.SECONDS))
            th = thread(isDaemon = true) { try { g.write(ByteArray(1), 0, 1) } catch (_: Throwable) {} }
            while (out.writes == 0) Thread.sleep(5)
            Thread.sleep(com.ytfocus.app.Slow.ms(3_000))   /* stallMs 200 ms + two 1 s sweeps would be enough if the thread were free */
            assertEquals("known limit: the stall callback cannot run while the watch thread is held", 0, fired.get())
            hang.countDown()
            th.join(com.ytfocus.app.Slow.ms(5_000))
            assertEquals("once the task returns the guard fires again", 1, fired.get())
            assertFalse("and the blocked writer is freed", th.isAlive)
        } finally { hang.countDown(); task.cancel(false); Watch.remove(g); out.release() }
    }
}
