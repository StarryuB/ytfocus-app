package com.ytfocus.app.vpn

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * lane/fuzz-packets-r5, TCP lifecycle cases. SYNTHETIC packets, loopback only. Written, NOT yet run (gradle paused).
 * RED by reading TcpBridge: (1) every ACK-flagged packet calls notifyAll, and sendData counts 200 ms per wake-up, so a client that
 * keeps sending packets while its window is shut gets its flow reset long before zeroWindowKillMs; (2) a SYN for a 4-tuple that
 * still has a flow gets the OLD flow's SYN-ACK (old ISN, old ack), so the new connection is answered with a wrong ack and reset by the client.
 * (3) is a regression check (sequence wrap with overlapping retransmit), expected green.
 */
class TcpBridgeLifecycleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Wire : OutputStream() {
        val q = LinkedBlockingQueue<ByteArray>()
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) { q.add(b.copyOfRange(off, off + len)) }
    }
    private val M = 0xFFFFFFFFL
    private val wire = Wire()
    private lateinit var bridge: TcpBridge
    private val servers = mutableListOf<ServerSocket>()
    private val cIp = byteArrayOf(10, 0, 0, 2); private val sIp = byteArrayOf(127, 0, 0, 1)
    @Before fun up() { bridge = TcpBridge({ }, wire, 1) }
    @After fun down() { bridge.shutdown(); servers.forEach { try { it.close() } catch (_: Exception) {} } }

    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int) = (u16(b, o).toLong() shl 16) or u16(b, o + 2).toLong()
    private fun pkt(cPort: Int, dPort: Int, seq: Long, ack: Long, flags: Int, data: ByteArray = ByteArray(0), wnd: Int = 65535): ByteArray {
        val total = 40 + data.size; val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total shr 8).toByte(); p[3] = total.toByte(); p[8] = 64; p[9] = 6
        System.arraycopy(cIp, 0, p, 12, 4); System.arraycopy(sIp, 0, p, 16, 4)
        p[20] = (cPort shr 8).toByte(); p[21] = cPort.toByte(); p[22] = (dPort shr 8).toByte(); p[23] = dPort.toByte()
        for (i in 0..3) { p[24 + i] = (seq shr (24 - 8 * i)).toByte(); p[28 + i] = (ack shr (24 - 8 * i)).toByte() }
        p[32] = 0x50; p[33] = flags.toByte(); p[34] = (wnd shr 8).toByte(); p[35] = wnd.toByte()
        System.arraycopy(data, 0, p, 40, data.size); return p
    }
    private fun feed(p: ByteArray) = bridge.handle(p, p.size, 20)
    private fun nextTo(cPort: Int, ms: Long = 3000, pred: (ByteArray) -> Boolean): ByteArray? {
        val end = System.currentTimeMillis() + ms
        while (true) { val left = end - System.currentTimeMillis(); if (left <= 0) return null
            val p = wire.q.poll(left, TimeUnit.MILLISECONDS) ?: return null
            if (u16(p, 22) == cPort && pred(p)) return p }
    }
    private fun synAck(cp: Int, port: Int, isn: Long): ByteArray {
        feed(pkt(cp, port, isn, 0, 0x02)); return nextTo(cp) { (it[33].toInt() and 0x12) == 0x12 }!!
    }
    private fun serve(body: (java.net.Socket, ByteArrayOutputStream, CountDownLatch) -> Unit): Triple<Int, ByteArrayOutputStream, CountDownLatch> {
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { servers.add(it) }
        val got = ByteArrayOutputStream(); val eof = CountDownLatch(1)
        thread(isDaemon = true) { try { body(ss.accept(), got, eof) } catch (_: Exception) {} }
        return Triple(ss.localPort, got, eof)
    }

    @Test fun aClientThatKeepsSendingWhileItsWindowIsShutIsNotResetBeforeTheZeroWindowLimit() {
        bridge.zeroWindowKillMs = com.ytfocus.app.Slow.ms(2000).toInt()   /* the loop below runs Slow.ms(1200): limit and wait scale together */
        val (port, _, _) = serve { c, _, _ -> val o = c.getOutputStream(); o.write(ByteArray(3000) { 0x41 }); o.flush(); Thread.sleep(8000) }
        val cp = 43001
        val sa = synAck(cp, port, 1000); val rcv = (u32(sa, 24) + 1) and M
        feed(pkt(cp, port, 1001, rcv, 0x10, "hi".toByteArray(), wnd = 0))     // first bytes, and the client's window is shut
        Thread.sleep(300)                                                      // origin answers, sendData now waits on the shut window
        val t0 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(1200)) { feed(pkt(cp, port, 1003, rcv, 0x10, wnd = 0)); Thread.sleep(2) }   // ~600 ACKs, less than the 2 s limit
        assertNull("no RST: the window has been shut for 1.2 s, the limit is 2 s", nextTo(cp, 100) { (it[33].toInt() and 0x04) != 0 })
        assertEquals(1, bridge.activeFlows)
    }

    @Test fun aNewSynOnAnOldFourTupleStartsANewConnection() {
        val (port, _, _) = serve { c, g, _ -> Thread.sleep(8000) }
        val cp = 43002
        val sa1 = synAck(cp, port, 1000)
        assertEquals(1001L, u32(sa1, 28))
        wire.q.clear()
        feed(pkt(cp, port, 900000, 0, 0x02))                                   // client reuses the port with a new ISN while the old flow still exists
        val sa2 = nextTo(cp) { (it[33].toInt() and 0x12) == 0x12 }
        assertNotNull(sa2)
        assertEquals("SYN-ACK must acknowledge the NEW ISN", 900001L, u32(sa2!!, 28))
    }

    @Test fun overlappingRetransmitAcrossTheSequenceWrapIsDeliveredOnceInOrder() {
        val (port, got, _) = serve { c, g, e -> val b = ByteArray(4096); val i = c.getInputStream(); while (true) { val r = i.read(b); if (r < 0) break; synchronized(g) { g.write(b, 0, r) } }; e.countDown() }
        val cp = 43003; val isn = M - 3                                         // data crosses 2^32
        val sa = synAck(cp, port, isn); val rcv = (u32(sa, 24) + 1) and M
        val s0 = (isn + 1) and M
        feed(pkt(cp, port, s0, rcv, 0x18, "abcdef".toByteArray()))              // seq M-2 .. wraps after 3 bytes
        feed(pkt(cp, port, (s0 + 3) and M, rcv, 0x18, "defghi".toByteArray()))  // overlaps "def", starts before the wrap point
        feed(pkt(cp, port, s0, rcv, 0x18, "abcdefghijk".toByteArray()))         // full retransmit with 2 new bytes
        com.ytfocus.app.Eventually.waitUntil(5_000) { synchronized(got) { got.size() >= 11 } }   /* the bridge writes to the origin on its own thread */
        Thread.sleep(com.ytfocus.app.Slow.ms(100))   /* a 12th byte, if the overlap were delivered twice, would land here */
        assertEquals("abcdefghijk", String(synchronized(got) { got.toByteArray() }))
    }
}
