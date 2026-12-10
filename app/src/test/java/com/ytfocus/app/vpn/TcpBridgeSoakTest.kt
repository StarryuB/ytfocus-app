package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * 200k random steps through the real TcpBridge.handle() and took() on one flow, single thread, no sockets (the flow is put in the table by hand,
 * so no upstream worker exists and the origin is simulated by taking chunks off f.toUp). Invariants are checked after every step.
 * Written to run, NOT RUN. It cannot show a thread race: one thread, so there is no interleaving inside sendSeg; the two-thread race tests do that.
 */
class TcpBridgeSoakTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Pk(val ack: Long, val win: Int)
    private class Rec : OutputStream() {
        val pk = ArrayList<Pk>()
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) {
            var a = 0L; for (i in 28..31) a = (a shl 8) or (b[off + i].toLong() and 0xFF)
            pk.add(Pk(a, ((b[off + 34].toInt() and 0xFF) shl 8) or (b[off + 35].toInt() and 0xFF)))
        }
    }

    private fun seg(seq: Long, len: Int): ByteArray {
        val p = ByteArray(40 + len)
        p[0] = 0x45; p[2] = ((40 + len) shr 8).toByte(); p[3] = (40 + len).toByte(); p[9] = 6
        p[12] = 10; p[15] = 2; p[16] = 127; p[19] = 1
        p[20] = (40000 shr 8).toByte(); p[21] = (40000 and 0xFF).toByte(); p[22] = 0; p[23] = 80
        for (i in 0..3) { p[24 + i] = (seq shr (24 - 8 * i)).toByte() }
        p[31] = 1   /* ack 1 = server isn + 1 */
        p[32] = 0x50; p[33] = 0x10; p[34] = 0xFF.toByte(); p[35] = 0xFF.toByte()
        for (i in 0 until len) p[40 + i] = (i * 31).toByte()
        return p
    }

    @Test fun twoHundredThousandRandomStepsKeepTheWindowAndAckInvariants() {
        val rec = Rec(); val bridge = TcpBridge({ }, rec, 1)
        try {
            val keyFn = TcpBridge::class.java.getDeclaredMethod("key", Int::class.java, Int::class.java, Int::class.java).also { it.isAccessible = true }
            val took = TcpBridge::class.java.getDeclaredMethod("took", TcpBridge.Flow::class.java, ByteArray::class.java).also { it.isAccessible = true }
            val tbl = TcpBridge::class.java.getDeclaredField("flows").also { it.isAccessible = true }.get(bridge) as ConcurrentHashMap<Long, Any>
            val f = bridge.Flow(0L, byteArrayOf(10, 0, 0, 2), byteArrayOf(127, 0, 0, 1), 40000, 80, 0L, 1000L)
            val k = keyFn.invoke(bridge, 40000, 0x7F000001, 80) as Long
            tbl[k] = f
            val rnd = Random(20261207)
            var cNxt = 1000L; var model = 0; var lastWin = 65535; var lastAck = 0L
            fun check(step: Int, what: String, from: Int) {
                assertTrue("step $step $what: queued ${f.queued.get()} outside 0..65535", f.queued.get() in 0..65535)
                assertEquals("step $step $what: queued counter drifted", model, f.queued.get())
                for (i in from until rec.pk.size) {
                    val p = rec.pk[i]
                    assertTrue("step $step $what: ack went back $lastAck -> ${p.ack}", p.ack >= lastAck); lastAck = p.ack
                }
                if (rec.pk.size > from) lastWin = rec.pk.last().win
                if (f.queued.get() == 0) assertTrue("step $step $what: buffer empty but the window on the wire is only $lastWin", lastWin >= 2 * 1400)
            }
            for (step in 0 until 200_000) {
                val from = rec.pk.size
                val r = rnd.nextInt(100)
                if (r < 45) {
                    val obey = rnd.nextInt(10) < 7
                    val len = if (obey) minOf(1 + rnd.nextInt(1400), lastWin) else 1 + rnd.nextInt(1400)
                    if (len < 1) { check(step, "idle", from); continue }
                    val fits = model + len <= 65535
                    if (obey) assertTrue("step $step: obedient client (window $lastWin, queued $model, len $len) would be dropped", fits)
                    bridge.handle(seg(cNxt, len), 40 + len, 20)
                    if (fits) { cNxt += len; model += len }
                    assertEquals("step $step: rcvNxt after a segment that ${if (fits) "fits" else "does not fit"}", cNxt, f.rcvNxt)
                    assertTrue("step $step: no ack for a data segment", rec.pk.size > from)
                    assertEquals("step $step: the ack of a data segment carries the window left", 65535 - model, rec.pk.last().win)
                    check(step, "data", from)
                } else if (r < 50 && cNxt > 1000) {
                    bridge.handle(seg(cNxt - 100, 100), 140, 20)
                    assertEquals("step $step: retransmit moved rcvNxt", cNxt, f.rcvNxt)
                    check(step, "retransmit", from)
                } else if (r < 53) {
                    bridge.handle(seg(cNxt + 100, 50), 90, 20)
                    assertEquals("step $step: gap moved rcvNxt", cNxt, f.rcvNxt)
                    check(step, "gap", from)
                } else if (r < 95) {
                    val c = f.toUp.poll()
                    if (c != null) {
                        val before = f.advWindow()
                        took.invoke(bridge, f, c); model -= c.size
                        val after = f.advWindow()
                        val crossed = before < 2 * 1400 && after >= 2 * 1400
                        assertEquals("step $step: acks after a take (before $before after $after)", if (crossed) 1 else 0, rec.pk.size - from)
                        if (crossed) assertEquals("step $step: reopen ack carries the new window", after, rec.pk.last().win)
                        assertTrue("step $step: window shrank while only draining", after >= before)
                    }
                    check(step, "take", from)
                } else check(step, "idle", from)
            }
        } finally { bridge.shutdown() }
    }

    @Test fun nothingInsideTheOutputLockTakesTheFlowLock() {
        val s = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/TcpBridge.kt") }.first { it.exists() }.readText().replace(Regex("\\s+"), "")
        val a = s.indexOf("privatefunsendAck("); val b = s.indexOf("privatefunput16(")
        assertTrue(a > 0 && b > a)
        val body = s.substring(a, b)
        assertFalse("sendAck/sendSeg/sendSegBody must not take f.lock (lock order is f.lock then output)", body.contains("f.lock"))
    }
}
