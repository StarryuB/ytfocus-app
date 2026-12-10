package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * The bad order, built on purpose: thread H reads the window (or the ack number) for a packet and is held there; thread W then changes the state and
 * sends its own ack; H is released last. Without one lock around read and write, W's packet reaches the wire first and H's older value second.
 * With the lock, W cannot send while H holds it: H's wait times out (2 s), H writes first, W writes second, in order. Both outcomes are fixed by the code, not by chance.
 * Expected by reading the code (NOT RUN): RED if sendSeg/sendAck read outside the output lock (as in 7533a6b8 and d1c0c00), GREEN now. Takes about 2 s per case when GREEN.
 */
class TcpBridgeWindowSeamTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Rec : OutputStream() {
        val win = ArrayList<Int>(); val ack = ArrayList<Long>()
        override fun write(b: Int) = throw UnsupportedOperationException()
        @Synchronized override fun write(b: ByteArray, off: Int, len: Int) {
            var a = 0L; for (i in 28..31) a = (a shl 8) or (b[off + i].toLong() and 0xFF)
            ack.add(a); win.add(((b[off + 34].toInt() and 0xFF) shl 8) or (b[off + 35].toInt() and 0xFF))
        }
    }

    private fun scenario(change: (TcpBridge.Flow) -> Unit, initial: (TcpBridge.Flow) -> Unit): Rec {
        val rec = Rec(); val bridge = TcpBridge({ }, rec, 1)
        val sendAck = TcpBridge::class.java.getDeclaredMethod("sendAck", TcpBridge.Flow::class.java).also { it.isAccessible = true }
        try {
            val f = bridge.Flow(1L, byteArrayOf(10, 0, 0, 2), byteArrayOf(127, 0, 0, 1), 40000, 80, 0L, 1000L)
            initial(f)
            val held = CountDownLatch(1); val release = CountDownLatch(1); val hRef = AtomicReference<Thread>()
            bridge.testHookAfterWindowRead = {
                if (Thread.currentThread() === hRef.get()) { bridge.testHookAfterWindowRead = null; held.countDown(); release.await(2, TimeUnit.SECONDS) }
            }
            val h = Thread { sendAck.invoke(bridge, f) }; hRef.set(h); h.start()
            assertTrue("H never reached the seam", held.await(5, TimeUnit.SECONDS))
            change(f)
            val w = Thread { sendAck.invoke(bridge, f); release.countDown() }; w.start()
            w.join(10_000); h.join(10_000)
            assertFalse("a thread hung", w.isAlive || h.isAlive)
        } finally { bridge.testHookAfterWindowRead = null; bridge.shutdown() }
        return rec
    }

    @Test fun anOlderWindowNeverFollowsANewerOne() {
        val rec = scenario(change = { it.queued.set(55535) }, initial = { it.queued.set(65535) })   /* H read window 0, W will send 10000 */
        assertEquals(2, rec.win.size)
        assertTrue("window went ${rec.win[0]} -> ${rec.win[1]} on the wire", rec.win[1] >= rec.win[0])
    }

    @Test fun anOlderAckNumberNeverFollowsANewerOne() {
        val rec = scenario(change = { it.rcvNxt = 2400L }, initial = { it.queued.set(0) })   /* H read ack 1000, W will send 2400 */
        assertEquals(2, rec.ack.size)
        assertTrue("ack went ${rec.ack[0]} -> ${rec.ack[1]} on the wire", rec.ack[1] >= rec.ack[0])
    }

    @Test fun theSeamIsOffByDefault() {
        val bridge = TcpBridge({ }, Rec(), 1)
        try { assertNull(bridge.testHookAfterWindowRead) } finally { bridge.shutdown() }
    }
}
