package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.OutputStream
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread

/**
 * The handler thread advances rcvNxt and acks; the writer thread acks too. Ack numbers must reach the wire non-decreasing.
 * Expected by reading the code (NOT RUN): can be RED on d1c0c00 (rcvNxt read before the output lock), GREEN with this lane.
 */
class TcpBridgeAckOrderTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Rec : OutputStream() {
        val acks = ArrayList<Long>()   /* only touched inside write(), under the bridge's output lock */
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) {
            var v = 0L; for (i in 28..31) v = (v shl 8) or (b[off + i].toLong() and 0xFF); acks.add(v)
        }
    }
    private fun flat() = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/TcpBridge.kt") }.first { it.exists() }.readText().replace(Regex("\\s+"), "")

    @Test fun ackNumbersReachTheWireInOrder() {
        val rec = Rec(); val bridge = TcpBridge({ }, rec, 1)
        val sendAck = TcpBridge::class.java.getDeclaredMethod("sendAck", TcpBridge.Flow::class.java).also { it.isAccessible = true }
        try {
            for (round in 0 until 2000) {
                rec.acks.clear()
                val f = bridge.Flow(round.toLong(), byteArrayOf(10, 0, 0, 2), byteArrayOf(127, 0, 0, 1), 40000, 80, 0L, 1000L)
                val go = CountDownLatch(1)
                val handler = thread(isDaemon = true) { go.await(); repeat(50) { f.rcvNxt += 1400; sendAck.invoke(bridge, f) } }
                val writer = thread(isDaemon = true) { go.await(); repeat(50) { sendAck.invoke(bridge, f) } }
                go.countDown(); handler.join(20_000); writer.join(20_000)
                assertFalse("round $round: hung", handler.isAlive || writer.isAlive)
                val a = rec.acks.toList(); assertEquals(100, a.size)
                for (i in 1 until a.size) assertTrue("round $round: ack number went down ${a[i - 1]} -> ${a[i]} at $i", a[i] >= a[i - 1])
            }
        } finally { bridge.shutdown() }
    }

    @Test fun sendAckAndDataSegmentsReadSeqAndAckUnderTheLock() {
        val s = flat()
        assertTrue(s.contains("privatefunsendAck(f:Flow)=synchronized(output){sendSegBody(f,f.sndNxt,f.rcvNxt,F_ACK,EMPTY,0,0,false)}"))
        assertTrue(s.contains("synchronized(output){sendSegBody(f,segSeq,f.rcvNxt,F_ACK or F_PSH,buf,o,seg,false)}".replace(" ", "")))
    }
}
