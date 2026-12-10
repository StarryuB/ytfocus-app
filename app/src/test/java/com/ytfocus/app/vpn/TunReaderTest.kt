package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

/* lane/proxy-tcp4: how the tun read loop ends. A closed or failing tun while the filter is meant to run must be reported (the service then restarts),
   never a silent end of the thread (the tun fd stays open and nobody reads it: every packet of the phone is black-holed) and never a busy loop. */
class TunReaderTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun reader(vararg steps: Any, running: () -> Boolean = { true }, sleeps: MutableList<Long> = ArrayList()): Pair<TunReader, MutableList<Long>> {
        val it = steps.iterator()
        val r = TunReader({ _ -> when (val s = if (it.hasNext()) it.next() else -1) { is Int -> s; is Throwable -> throw s; else -> -1 } }, running) { ms -> sleeps.add(ms); true }
        return r to sleeps
    }
    @Test fun aPacketIsReturnedWithItsLength() { val (r, _) = reader(40); assertEquals(40, r.next(ByteArray(100))); assertNull(r.exit) }
    @Test fun endOfFileWhileRunningIsAClosedExit() { val (r, _) = reader(-1); assertTrue(r.next(ByteArray(10)) < 0); assertEquals(TunExit.CLOSED, r.exit) }
    @Test fun anIoErrorWhileRunningIsAnErrorExit() { val (r, _) = reader(IOException("EIO")); assertTrue(r.next(ByteArray(10)) < 0); assertEquals(TunExit.ERROR, r.exit) }
    @Test fun aFailureAfterStopWasRequestedIsJustStopped() {
        var run = true; val (r, _) = reader(IOException("EBADF"), running = { run }); run = false
        assertTrue(r.next(ByteArray(10)) < 0); assertEquals(TunExit.STOPPED, r.exit)
    }
    @Test fun endOfFileAfterStopWasRequestedIsStopped() { var run = false; val (r, _) = reader(-1, running = { run }); assertTrue(r.next(ByteArray(10)) < 0); assertEquals(TunExit.STOPPED, r.exit) }
    @Test fun emptyReadsSleepAndRetryNeverSpin() {
        val (r, sl) = reader(0, 0, 0, 25)
        assertEquals(25, nextPacket(r, ByteArray(100)))   /* next() returns 0 after each sleep: the loop calls it again */
        assertEquals("one sleep per empty read", 3, sl.size); assertTrue("each at least 1 ms: ${sl}", sl.all { it >= 1 })
    }
    @Test fun anInterruptedSleepEndsTheLoopAsStopped() {
        val r = TunReader({ 0 }, { true }) { false }
        assertTrue(r.next(ByteArray(10)) < 0); assertEquals(TunExit.STOPPED, r.exit)
    }
    @Test fun aThousandEmptyReadsStillOnlySleep() { val steps: Array<Any> = Array<Any>(1001) { if (it < 1000) 0 else 7 }; val (r, sl) = reader(*steps); assertEquals(7, nextPacket(r, ByteArray(10))); assertEquals(1000, sl.size) }
    private fun nextPacket(r: TunReader, buf: ByteArray): Int { var n: Int; do { n = r.next(buf) } while (n == 0); return n }
    @Test fun recoveryIsNeededOnlyForAnUnrequestedExit() {
        assertTrue(TunReader.needsRecovery(TunExit.CLOSED)); assertTrue(TunReader.needsRecovery(TunExit.ERROR)); assertFalse(TunReader.needsRecovery(TunExit.STOPPED)); assertFalse(TunReader.needsRecovery(null))
    }
}
