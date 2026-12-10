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
 * lane/fuzz-packets-r5. Corrupt and odd TCP segments into TcpBridge, driven through PacketGuard.parse like the tun loop.
 * SYNTHETIC packets, loopback only. Written, NOT yet run (gradle paused on rig-a).
 * RED by reading TcpBridge.handle: (1) a retransmitted data+FIN whose data was already received returns at the overlap
 * check, so the FIN is never consumed and the origin never sees EOF; (2) a duplicate FIN gets no ACK.
 */
class TcpBridgePacketFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Wire : OutputStream() {
        val q = LinkedBlockingQueue<ByteArray>()
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) { q.add(b.copyOfRange(off, off + len)) }
    }
    private val wire = Wire()
    private lateinit var bridge: TcpBridge
    private val servers = mutableListOf<ServerSocket>()
    private val cIp = byteArrayOf(10, 0, 0, 2); private val sIp = byteArrayOf(127, 0, 0, 1)
    @Before fun up() { bridge = TcpBridge({ }, wire, 1) }
    @After fun down() { bridge.shutdown(); servers.forEach { try { it.close() } catch (_: Exception) {} } }

    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int) = (u16(b, o).toLong() shl 16) or u16(b, o + 2).toLong()
    private fun pkt(cPort: Int, dPort: Int, seq: Long, ack: Long, flags: Int, data: ByteArray = ByteArray(0)): ByteArray {
        val total = 40 + data.size; val p = ByteArray(total)
        p[0] = 0x45; p[2] = (total shr 8).toByte(); p[3] = total.toByte(); p[8] = 64; p[9] = 6
        System.arraycopy(cIp, 0, p, 12, 4); System.arraycopy(sIp, 0, p, 16, 4)
        p[20] = (cPort shr 8).toByte(); p[21] = cPort.toByte(); p[22] = (dPort shr 8).toByte(); p[23] = dPort.toByte()
        for (i in 0..3) { p[24 + i] = (seq shr (24 - 8 * i)).toByte(); p[28 + i] = (ack shr (24 - 8 * i)).toByte() }
        p[32] = 0x50; p[33] = flags.toByte(); p[34] = 0xFF.toByte(); p[35] = 0xFF.toByte()
        System.arraycopy(data, 0, p, 40, data.size); return p
    }
    /** what the tun loop does before TcpBridge.handle */
    private fun feed(raw: ByteArray) {
        val buf = raw.copyOf(32767); val ipi = PacketGuard.parse(buf, raw.size) ?: return
        if (ipi.proto != 6) return
        bridge.handle(buf.copyOf(ipi.total), ipi.total, ipi.ihl)
    }
    private fun nextTo(cPort: Int, ms: Long = 3000, pred: (ByteArray) -> Boolean): ByteArray? {
        val end = System.currentTimeMillis() + ms
        while (true) { val left = end - System.currentTimeMillis(); if (left <= 0) return null
            val p = wire.q.poll(left, TimeUnit.MILLISECONDS) ?: return null
            if (u16(p, 22) == cPort && pred(p)) return p }
    }
    private fun origin(): Triple<Int, ByteArrayOutputStream, CountDownLatch> {
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { servers.add(it) }
        val got = ByteArrayOutputStream(); val eof = CountDownLatch(1)
        thread(isDaemon = true) { try { val c = ss.accept(); val b = ByteArray(4096); val i = c.getInputStream()
            while (true) { val r = i.read(b); if (r < 0) break; synchronized(got) { got.write(b, 0, r) } }; eof.countDown() } catch (_: Exception) {} }
        return Triple(ss.localPort, got, eof)
    }
    private fun handshake(cp: Int, port: Int, isn: Long): Long {
        feed(pkt(cp, port, isn, 0, 0x02))
        val sa = nextTo(cp) { (it[33].toInt() and 0x12) == 0x12 }!!
        val rcv = (u32(sa, 24) + 1) and 0xFFFFFFFFL
        feed(pkt(cp, port, isn + 1, rcv, 0x10)); return rcv
    }

    @Test fun retransmittedDataPlusFinAfterTheDataWasAlreadyReceivedStillClosesTheOrigin() {
        val (port, got, eof) = origin(); val cp = 41001
        val rcv = handshake(cp, port, 1000)
        val d = "hello".toByteArray()
        feed(pkt(cp, port, 1001, rcv, 0x18, d))                       // data arrives alone
        feed(pkt(cp, port, 1001, rcv, 0x19, d))                       // sender re-segments: same data now with FIN
        assertTrue("origin must see EOF: the FIN of the re-sent segment was lost", eof.await(3, TimeUnit.SECONDS))
        assertEquals("hello", String(synchronized(got) { got.toByteArray() }))
    }

    @Test fun duplicateFinIsAckedAgain() {
        val (port, _, eof) = origin(); val cp = 41002
        val rcv = handshake(cp, port, 2000)
        feed(pkt(cp, port, 2001, rcv, 0x18, "hi".toByteArray()))      /* the origin is connected only once the first bytes are in: a FIN alone would never reach it */
        feed(pkt(cp, port, 2003, rcv, 0x11))
        assertTrue(eof.await(5, TimeUnit.SECONDS))
        wire.q.clear()
        feed(pkt(cp, port, 2003, rcv, 0x11))                           // client did not see our ACK and resends the FIN
        val a = nextTo(cp, 1000) { (it[33].toInt() and 0x10) != 0 }
        assertNotNull("a repeated FIN must be acknowledged again", a)
        assertEquals("ack covers the FIN", 2004L, u32(a!!, 28))
    }

    @Test fun mutatedAndRandomTcpPacketsNeverThrowOrGrowPastTheCaps() {
        val rnd = java.util.Random(0xBAD5EEDL)
        val seeds = listOf(pkt(42000, 9, 5, 0, 0x02), pkt(42000, 9, 6, 1, 0x18, ByteArray(30) { 0x41 }), pkt(42000, 9, 7, 1, 0x11), pkt(42000, 853, 8, 0, 0x02))
        var fed = 0
        repeat(6000) { n ->
            val p = if (n % 3 == 0) ByteArray(rnd.nextInt(80)).also { rnd.nextBytes(it); if (it.size > 9) { it[0] = (0x45 + rnd.nextInt(3)).toByte(); it[9] = 6 } }
                    else seeds[rnd.nextInt(seeds.size)].copyOf().also { b -> repeat(1 + rnd.nextInt(4)) { b[rnd.nextInt(b.size)] = rnd.nextInt(256).toByte() }
                        if (rnd.nextInt(4) == 0) { b[0] = 0x45; b[9] = 6 } }
            val q = if (rnd.nextInt(5) == 0) p.copyOf(rnd.nextInt(p.size + 1)) else p
            try { feed(q); fed++ } catch (e: Throwable) { fail("packet #" + n + " " + q.joinToString("") { "%02x".format(it) } + " threw " + e) }
            assertTrue("flow table", bridge.activeFlows <= 512)
        }
        assertTrue(fed > 0)
        bridge.shutdown()
        val t0 = System.currentTimeMillis(); while (bridge.busyWorkers > 0 && System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(12000)) Thread.sleep(50)
        assertEquals("no worker left running after shutdown", 0, bridge.busyWorkers)
        assertEquals(0, bridge.activeFlows)
    }

    @Test fun hostileHeaderFieldsAreDroppedWithoutAReply() {
        val cp = 41003
        val base = pkt(cp, 9, 100, 0, 0x02)
        val dataOffs = listOf(0x00, 0x10, 0x40, 0x60, 0xF0)      // 0, 4, 16 (too short) and 24, 60 bytes (longer than the 20 B segment)
        for (d in dataOffs) { val p = base.copyOf(); p[32] = d.toByte(); feed(p) }
        val shortTotal = base.copyOf(); shortTotal[2] = 0; shortTotal[3] = 30; feed(shortTotal)
        val ihlOpt = base.copyOf(); ihlOpt[0] = 0x4F; feed(ihlOpt)
        assertEquals("none of these may open a flow", 0, bridge.activeFlows)
        assertNull("and none may be answered", nextTo(cp, 300) { true })
    }
}
