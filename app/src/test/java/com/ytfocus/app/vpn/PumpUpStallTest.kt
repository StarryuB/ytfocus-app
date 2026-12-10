package com.ytfocus.app.vpn

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * lane/pumpup-stallguard. TcpBridge's upload pump (ytf-tcp-up) writes to the origin with no write timeout and, unlike Tunnel, MitmSession, Http1 and PlainRelay,
 * with no StallGuardOut. An origin that accepts the connection and then never reads fills the kernel buffers; the pump blocks in write(); the client's window
 * closes. Only the idle kill ends the flow (300 s for YouTube names, 30 min for others) and only while the origin sends nothing.
 * Origin here: accepts, receive buffer 4 KiB, never reads. Client: sends in-order segments while the bridge's advertised window allows, until it stays shut.
 * Expect: the bridge resets the flow (RST to the client) within upStallMs (scaled to 400 ms here) + two Watch sweeps (1 s each) + slack.
 * Not covered: a pump stuck while the origin keeps sending (the same guard ends it, not tested separately).
 * RED on the commit that only adds the upStallMs knob (no guard wired), GREEN once pumpUp wraps its output in StallGuardOut. NOT COMPILED, NOT RUN.
 */
class PumpUpStallTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    private val M = 0xFFFFFFFFL
    private class P(val dPort: Int, val seq: Long, val flags: Int, val win: Int) { val rst get() = flags and 4 != 0; val syn get() = flags and 2 != 0 }
    private class Wire : OutputStream() {
        val q = LinkedBlockingQueue<P>()
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) {
            val p = b.copyOfRange(off, off + len); val ihl = (p[0].toInt() and 0xF) * 4
            val u16 = { o: Int -> ((p[o].toInt() and 0xFF) shl 8) or (p[o + 1].toInt() and 0xFF) }
            val u32 = { o: Int -> (u16(o).toLong() shl 16) or u16(o + 2).toLong() }
            q.add(P(u16(ihl + 2), u32(ihl + 4), p[ihl + 13].toInt() and 0xFF, u16(ihl + 14)))
        }
    }
    private val wire = Wire()
    private lateinit var bridge: TcpBridge
    private var server: ServerSocket? = null
    private val cIp = byteArrayOf(10, 0, 0, 2); private val sIp = byteArrayOf(127, 0, 0, 1)
    @Before fun up() { bridge = TcpBridge({ }, wire, 1) }
    @After fun down() { bridge.shutdown(); try { server?.close() } catch (_: Exception) {} }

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

    @Test fun anOriginThatNeverReadsEndsTheFlowWithinTheStallLimit() {
        val stallMs = com.ytfocus.app.Slow.ms(400)
        bridge.upStallMs = stallMs
        val ss = ServerSocket().also { it.receiveBufferSize = 4096; it.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0)) }.also { server = it }
        val held = mutableListOf<java.net.Socket>()
        val acceptor = Thread { try { held.add(ss.accept()) } catch (_: Exception) {} }.apply { isDaemon = true; start() }   /* accepted, never read */
        val cPort = 40888; val isn = 1000L
        val syn = pkt(cPort, ss.localPort, 0x02, isn, 0, 65535, mss = 1460)
        bridge.handle(syn, syn.size, 20)
        val sa = wire.q.poll(3, TimeUnit.SECONDS)!!
        assertTrue(sa.syn)
        val rcvNxtOf = { (sa.seq + 1) and M }
        var seq = (isn + 1) and M
        fun send(p: ByteArray) = bridge.handle(p, p.size, 20)
        send(pkt(cPort, ss.localPort, 0x10, seq, rcvNxtOf(), 65535))
        send(pkt(cPort, ss.localPort, 0x18, seq, rcvNxtOf(), 65535, "g".toByteArray())); seq = (seq + 1) and M   /* not TLS: relayed blind, no SNI wait */

        val seg = ByteArray(1400) { 'x'.code.toByte() }
        var win = 65535; var sent = 0L; var shutSince = 0L
        val fillDeadline = System.currentTimeMillis() + 60_000
        var rstAt = 0L
        while (System.currentTimeMillis() < fillDeadline && sent < 256L * 1024 * 1024) {
            while (true) { val p = wire.q.poll() ?: break; if (p.dPort != cPort) continue; if (p.rst) rstAt = System.currentTimeMillis(); win = p.win }
            if (rstAt != 0L) break
            if (win >= seg.size) {
                send(pkt(cPort, ss.localPort, 0x18, seq, rcvNxtOf(), 65535, seg)); seq = (seq + seg.size) and M; sent += seg.size; win -= seg.size; shutSince = 0L
            } else {
                if (shutSince == 0L) shutSince = System.currentTimeMillis()
                if (System.currentTimeMillis() - shutSince > com.ytfocus.app.Slow.ms(2_000)) break   /* the window stayed shut: the pump is blocked in write() */
                val p = wire.q.poll(100, TimeUnit.MILLISECONDS); if (p != null && p.dPort == cPort) { if (p.rst) rstAt = System.currentTimeMillis(); win = p.win }
            }
        }
        assertTrue("the pump never blocked after $sent bytes: the kernel buffers swallowed the upload, the test cannot fill them (inconclusive, not a pass)", rstAt != 0L || shutSince != 0L)
        val shutAt = System.currentTimeMillis()
        val limit = stallMs + 2 * 1000 + com.ytfocus.app.Slow.ms(3_000)
        val end = shutAt + limit
        while (rstAt == 0L && System.currentTimeMillis() < end) {
            val p = wire.q.poll(100, TimeUnit.MILLISECONDS) ?: continue
            if (p.dPort == cPort && p.rst) rstAt = System.currentTimeMillis()
        }
        held.forEach { try { it.close() } catch (_: Exception) {} }
        assertTrue("no RST within ${limit} ms of the window shutting after $sent bytes: the upload pump is stuck in write() (no StallGuardOut), only the 300 s idle kill would end it", rstAt != 0L)
    }
}
