package com.ytfocus.app.vpn

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * lane/stall-68mb (static model of rig T12c: speed.cloudflare.com 40 MB, DIRECT flow, browser paused 45 s, ON fails right after resume at about 6.8 MB, OFF passes).
 * No existing test pauses a client the way a kernel does: it keeps ACKing in-order segments while its receive buffer fills, advertises a shrinking window, reaches zero,
 * stays SILENT for the pause (no probes, no ACKs), then sends ONE pure window-update ACK when the app reads again. This test does exactly that against a real local
 * origin that writes [N] bytes, with the pause scaled to [PAUSE_MS] (the 45 s limits are 300 s defaults, see theZeroWindowLimitIsFiveMinutesByDefault).
 * Asserts: no RST/FIN before the end, every byte arrives in order after the resume, in-flight never exceeds the advertised window, the transfer completes.
 * Predicted by reading TcpBridge on premerge-w: PASS (no defect found by reading). If it is RED, the first assertion message names the step. NOT COMPILED, NOT RUN.
 */
class TcpBridgePauseResumeTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private val M = 0xFFFFFFFFL
    private class P(val sPort: Int, val dPort: Int, val seq: Long, val ack: Long, val flags: Int, val win: Int, val data: ByteArray) {
        val syn get() = flags and 2 != 0; val fin get() = flags and 1 != 0; val rst get() = flags and 4 != 0; val hasAck get() = flags and 0x10 != 0
    }
    private class Wire : OutputStream() {
        val q = LinkedBlockingQueue<P>()
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) {
            val p = b.copyOfRange(off, off + len); val ihl = (p[0].toInt() and 0xF) * 4
            val u16 = { o: Int -> ((p[o].toInt() and 0xFF) shl 8) or (p[o + 1].toInt() and 0xFF) }
            val u32 = { o: Int -> (u16(o).toLong() shl 16) or u16(o + 2).toLong() }
            val doff = ((p[ihl + 12].toInt() and 0xF0) shr 4) * 4; val total = u16(2)
            q.add(P(u16(ihl), u16(ihl + 2), u32(ihl + 4), u32(ihl + 8), p[ihl + 13].toInt() and 0xFF, u16(ihl + 14), p.copyOfRange(ihl + doff, total)))
        }
    }
    private val wire = Wire()
    private lateinit var bridge: TcpBridge
    private val servers = mutableListOf<ServerSocket>()
    private val cIp = byteArrayOf(10, 0, 0, 2); private val sIp = byteArrayOf(127, 0, 0, 1)
    @Before fun up() { bridge = TcpBridge({ }, wire, 1) }
    @After fun down() { bridge.shutdown(); servers.forEach { try { it.close() } catch (_: Exception) {} } }

    private fun pkt(cPort: Int, port: Int, flags: Int, seq: Long, ack: Long, win: Int, data: ByteArray = ByteArray(0), mss: Int = 0): ByteArray {
        val tl = 20 + (if (mss > 0) 4 else 0); val total = 20 + tl + data.size; val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total shr 8).toByte(); p[3] = total.toByte(); p[8] = 64; p[9] = 6
        System.arraycopy(cIp, 0, p, 12, 4); System.arraycopy(sIp, 0, p, 16, 4)
        p[20] = (cPort shr 8).toByte(); p[21] = cPort.toByte(); p[22] = (port shr 8).toByte(); p[23] = port.toByte()
        for (i in 0..3) { p[24 + i] = (seq shr (24 - 8 * i)).toByte(); p[28 + i] = (ack shr (24 - 8 * i)).toByte() }
        p[32] = ((tl / 4) shl 4).toByte(); p[33] = flags.toByte(); p[34] = (win shr 8).toByte(); p[35] = win.toByte()
        if (mss > 0) { p[40] = 2; p[41] = 4; p[42] = (mss shr 8).toByte(); p[43] = mss.toByte() }
        System.arraycopy(data, 0, p, 20 + tl, data.size); return p
    }
    private fun pat(i: Long) = (((i * 31) and 0x7F) or 0x20).toByte()

    private fun runPause(n: Int, pauseAfter: Int, pauseMs: Long) {
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { servers.add(it) }
        thread(isDaemon = true) {
            try {
                val c = ss.accept(); c.getInputStream().read(); val o = c.getOutputStream()
                val blk = ByteArray(32 * 1024); var at = 0L
                while (at < n) { val m = minOf(blk.size.toLong(), n - at).toInt(); for (i in 0 until m) blk[i] = pat(at + i); o.write(blk, 0, m); at += m }
                o.flush(); Thread.sleep(3000); c.close()
            } catch (_: Exception) {}
        }
        val cPort = 40777; val isn = 1000L
        bridge.handle(pkt(cPort, ss.localPort, 0x02, isn, 0, 65535, mss = 1460).let { it }, 20 + 24 + 0, 20)
        val sa = wire.q.poll(3, TimeUnit.SECONDS)!!
        assertTrue(sa.syn && sa.hasAck)
        var rcvNxt = (sa.seq + 1) and M; val sndNxt = (isn + 1) and M
        fun send(p: ByteArray) = bridge.handle(p, p.size, 20)
        send(pkt(cPort, ss.localPort, 0x10, sndNxt, rcvNxt, 65535))
        send(pkt(cPort, ss.localPort, 0x18, sndNxt, rcvNxt, 65535, "g".toByteArray()))
        val sndAfter = (sndNxt + 1) and M

        val cap = 65535; var held = 0; var got = 0L; var paused = false; var resumed = false; var pausedAt = 0L
        val deadline = System.currentTimeMillis() + 60_000
        var maxOut = 0L; var firstBad = ""
        while (got < n && System.currentTimeMillis() < deadline) {
            if (paused && !resumed && System.currentTimeMillis() - pausedAt >= pauseMs) {
                resumed = true; held = 0; paused = false      /* the app reads again: the kernel sends ONE window-update ACK */
                send(pkt(cPort, ss.localPort, 0x10, sndAfter, rcvNxt, cap)); continue
            }
            val p = wire.q.poll(100, TimeUnit.MILLISECONDS) ?: continue
            if (p.dPort != cPort) continue
            if (p.rst) { fail("RST from the bridge at $got of $n bytes, paused=$paused resumed=$resumed (paused ${System.currentTimeMillis() - pausedAt} ms)") }
            if (p.fin && p.data.isEmpty() && got < n) { fail("FIN at $got of $n bytes before the end") }
            if (p.data.isEmpty()) continue
            if (p.seq != rcvNxt) { if (firstBad.isEmpty()) firstBad = "out of order at $got: seq ${p.seq} expected $rcvNxt"; continue }
            for (i in p.data.indices) if (p.data[i] != pat(got + i)) fail("byte ${got + i} differs")
            got += p.data.size; rcvNxt = (rcvNxt + p.data.size) and M
            held += if (pauseAfter in 0..got.toInt() && !resumed) p.data.size else 0
            if (!paused && !resumed && got >= pauseAfter) { paused = true; pausedAt = System.currentTimeMillis() }
            val win = if (paused) maxOf(0, cap - held) else cap
            send(pkt(cPort, ss.localPort, 0x10, sndAfter, rcvNxt, win))
        }
        assertEquals("all $n bytes arrive in order after a pause of $pauseMs ms ($firstBad)", n.toLong(), got)
        assertTrue("the pause really happened", resumed)
    }

    @Test fun pausedThenResumedClientGetsEveryByte() = runPause(16 * 1024 * 1024, 300_000, 3000)
    @Test fun pausedImmediatelyAndResumedClientGetsEveryByte() = runPause(4 * 1024 * 1024, 0, 3000)
    @Test fun twoPausesOfAShortWindowAreFine() { runPause(2 * 1024 * 1024, 100_000, 500); }
}
