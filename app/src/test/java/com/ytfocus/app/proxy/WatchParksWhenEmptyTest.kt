package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/* lane battery-wakeups: the stall sweep used to be a fixed 1 s task for the life of the process, an empty guard set and the time after Stop included (one thread wake a second the app did not need). It parks now when the set is empty and [Watch.add] starts it again; this pins that a guard added after the sweep parked still fires, which is the reschedule race. */
class WatchParksWhenEmptyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule(30)

    private class Blocking : OutputStream() {
        private val gate = CountDownLatch(1)
        @Volatile var writes = 0
        fun release() = gate.countDown()
        override fun write(b: Int) { writes++; gate.await() }
        override fun write(b: ByteArray, off: Int, len: Int) { writes++; gate.await() }
    }

    private fun blockedWrite(g: StallGuardOut): Thread = thread(isDaemon = true) { try { g.write(ByteArray(1), 0, 1) } catch (_: Throwable) {} }

    @Test fun aGuardAddedAfterTheSweepParkedStillFires() {
        val fired1 = AtomicInteger(); val out1 = Blocking()
        val g1 = StallGuardOut(out1, 100) { fired1.incrementAndGet(); out1.release() }
        Watch.add(g1)
        try {
            val t1 = blockedWrite(g1)
            assertTrue("a guard with a blocked write fires within a sweep", com.ytfocus.app.Eventually.waitUntil(com.ytfocus.app.Slow.ms(10_000)) { fired1.get() == 1 })
            t1.join(com.ytfocus.app.Slow.ms(5_000))
        } finally { Watch.remove(g1); out1.release() }

        Thread.sleep(com.ytfocus.app.Slow.ms(2_000))   /* the guard set is empty: the sweep parks here */

        val fired2 = AtomicInteger(); val out2 = Blocking()
        val g2 = StallGuardOut(out2, 100) { fired2.incrementAndGet(); out2.release() }
        Watch.add(g2)
        try {
            val t2 = blockedWrite(g2)
            assertTrue("a guard added after the sweep parked still fires", com.ytfocus.app.Eventually.waitUntil(com.ytfocus.app.Slow.ms(10_000)) { fired2.get() == 1 })
            t2.join(com.ytfocus.app.Slow.ms(5_000))
        } finally { Watch.remove(g2); out2.release() }
    }
}
