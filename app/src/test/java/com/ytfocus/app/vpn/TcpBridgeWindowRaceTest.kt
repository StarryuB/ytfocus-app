package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/**
 * Two threads send ACKs for one flow at once: the client handler (sendAck after it queued data) and the upstream writer (the reopen ack from took()).
 * The writer only ever drains, so the advertised window can only grow. Whatever order the two threads run in, the packets must reach the wire
 * with non-decreasing windows; a stale small window written after a newer larger one is the lost-reopen race.
 * Expected by reading the code (NOT RUN): RED on 7533a6b8 (window read before the output lock), GREEN on ad22a31.
 */
class TcpBridgeWindowRaceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Rec : OutputStream() {
        val wins = ArrayList<Int>()   /* only touched inside write(), which the bridge calls under its output lock */
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) { wins.add(((b[off + 34].toInt() and 0xFF) shl 8) or (b[off + 35].toInt() and 0xFF)) }
    }

    @Test fun windowsReachTheWireInNonDecreasingOrderWhileTheOriginOnlyDrains() {
        val rec = Rec()
        val bridge = TcpBridge({ }, rec, 1)
        val sendAck = TcpBridge::class.java.getDeclaredMethod("sendAck", TcpBridge.Flow::class.java).also { it.isAccessible = true }
        try {
            for (round in 0 until 2000) {
                rec.wins.clear()
                val f = bridge.Flow(round.toLong(), byteArrayOf(10, 0, 0, 2), byteArrayOf(127, 0, 0, 1), 40000, 80, 0L, 0L)
                f.queued.set(65535)   /* window shut */
                val go = CountDownLatch(1)
                val handler = thread(isDaemon = true) { go.await(); repeat(50) { sendAck.invoke(bridge, f) } }
                val writer = thread(isDaemon = true) { go.await(); repeat(50) { f.queued.addAndGet(-1000); sendAck.invoke(bridge, f) } }
                go.countDown()
                handler.join(20_000); writer.join(20_000)
                assertFalse("round $round: handler thread hung", handler.isAlive); assertFalse("round $round: writer thread hung", writer.isAlive)
                val w = rec.wins.toList()
                assertEquals("round $round: every ack was written", 100, w.size)
                for (i in 1 until w.size) assertTrue("round $round: window went down from ${w[i - 1]} to ${w[i]} at packet $i (a stale window was written after a newer one)", w[i] >= w[i - 1])
            }
        } finally { bridge.shutdown() }
    }
}
