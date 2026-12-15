package com.ytfocus.app.proxy

import com.ytfocus.app.Slow
import org.junit.Assert.*
import org.junit.Test
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** StallGuardOut: a write that makes no progress for stallMs calls onStall once (the callback closes the sockets); idle guards stay quiet. NOT COMPILED, NOT RUN. */
class StallGuardOutTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /** A write blocks until [close] is called, then throws like a closed socket does. */
    private class Blocking : OutputStream() {
        private val gate = CountDownLatch(1)
        @Volatile var closed = false
        @Volatile var writes = 0
        fun close2() { closed = true; gate.countDown() }
        override fun write(b: Int) { writes++; gate.await(); throw java.io.IOException("socket closed") }
        override fun write(b: ByteArray, off: Int, len: Int) { writes++; gate.await(); throw java.io.IOException("socket closed") }
        override fun flush() { gate.await(); throw java.io.IOException("socket closed") }
    }

    /* The guard reads its stall clock through the injected [clock], so `since` and every checkStalled deadline come from the same
       fake source: no wall clock, no Watch sweep (a real 1 s task), no sleep. Three marks around the boundary: one nanosecond
       short of stallMs stays quiet, exactly stallMs fires once, and a much later check stays at one. The callback is what frees
       the blocked writer; the test never calls onStall or close2() to make that happen. */
    @Test fun aBlockedWriteIsEndedByTheCallbackAfterAboutStallMsAndItFiresOnce() {
        val out = Blocking(); val fired = AtomicInteger()
        val clock = java.util.concurrent.atomic.AtomicLong(1_000_000_000L)
        val g = StallGuardOut(out, 300, { clock.get() }) { fired.incrementAndGet(); out.close2() }
        var err: Throwable? = null
        val th = thread { try { g.write(ByteArray(10), 0, 10) } catch (e: Throwable) { err = e } }
        try {
            assertTrue("the write entered the guard", com.ytfocus.app.Eventually.waitUntil(10_000) { out.writes > 0 })
            val armed = clock.get()                       /* the guard armed `since` from this same clock */
            g.checkStalled(armed + 300_000_000L - 1)
            assertEquals("one nanosecond before stallMs: quiet", 0, fired.get())
            assertTrue("the writer is still blocked before the window closes", th.isAlive)
            g.checkStalled(armed + 300_000_000L)
            assertEquals("at stallMs: the callback ran once", 1, fired.get())
            th.join(Slow.ms(10_000))
            assertFalse("the callback ended the blocked write", th.isAlive)
            assertTrue("the write failed like a closed socket: $err", err is java.io.IOException)
            g.checkStalled(armed + 60_000_000_000L)
            assertEquals("long past stallMs: still exactly once", 1, fired.get())
        } finally { if (th.isAlive) out.close2(); th.join(Slow.ms(5_000)) }
    }

    @Test fun aWriterThatProgressesIsNeverReported() {
        val sink = object : OutputStream() { override fun write(b: Int) {} }
        val fired = AtomicInteger()
        val g = StallGuardOut(sink, 200) { fired.incrementAndGet() }
        Watch.add(g)
        try {
            val end = System.nanoTime() + 1_500_000_000L
            while (System.nanoTime() < end) { g.write(1); Thread.sleep(20) }   /* each write ends at once: busy is false between them */
            Thread.sleep(1_200)
            assertEquals(0, fired.get())
        } finally { Watch.remove(g) }
    }

    @Test fun aZeroByteWriteAndFlushNeverCountAsAStall() {
        /* a 0-byte write (or a flush on a quiet stream) returns at once: it must not arm the stall clock, and a later sweep stays quiet */
        val sink = object : OutputStream() { override fun write(b: Int) {} }
        val fired = AtomicInteger()
        val g = StallGuardOut(sink, 1000) { fired.incrementAndGet() }
        g.write(ByteArray(0), 0, 0)
        g.flush()
        g.checkStalled(System.nanoTime() + 60_000_000_000L)
        assertEquals("0-byte writes and flushes never stall", 0, fired.get())
    }

    @Test fun checkStalledIsPureOnTheClockAndFiresOnlyWhileBusy() {
        val out = Blocking(); val fired = AtomicInteger()
        val g = StallGuardOut(out, 1000) { fired.incrementAndGet() }
        g.checkStalled(System.nanoTime() + 10_000_000_000L)
        assertEquals("idle guard stays quiet however late the clock is", 0, fired.get())
        val started = CountDownLatch(1)
        val th = thread(isDaemon = true) { started.countDown(); try { g.write(ByteArray(1), 0, 1) } catch (_: Throwable) {} }
        started.await(); while (out.writes == 0) Thread.sleep(5)
        val now = System.nanoTime()
        g.checkStalled(now + 500_000_000L); assertEquals("before stallMs: quiet", 0, fired.get())
        g.checkStalled(now + 2_000_000_000L); assertEquals("after stallMs: once", 1, fired.get())
        g.checkStalled(now + 3_000_000_000L); assertEquals("never twice", 1, fired.get())
        out.close2(); th.join(5_000)
    }
}
