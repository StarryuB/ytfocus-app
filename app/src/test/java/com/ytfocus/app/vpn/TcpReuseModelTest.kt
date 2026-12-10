package com.ytfocus.app.vpn

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * lane/udpnat-tcpbridge-model. Seeded model of TcpBridge 4-tuple handling: SYN retransmit (same ISN), SYN reuse (new ISN),
 * RST in and out of the receive window, SYN on a free port. Oracle: a map port -> client ISN. After every step the live
 * flow count must equal the model size, and must stay equal after a settle delay (a late worker of a killed flow must not
 * unlink the replacement). Loopback only. Written, NOT yet run (no gradle on the host).
 */
class TcpReuseModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private class Wire : OutputStream() {
        val q = LinkedBlockingQueue<ByteArray>()
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) { q.add(b.copyOfRange(off, off + len)) }
    }
    private val wire = Wire()
    private lateinit var bridge: TcpBridge
    private lateinit var ss: ServerSocket
    private val accepted = java.util.Collections.synchronizedList(mutableListOf<Socket>())
    private val cIp = byteArrayOf(10, 0, 0, 2); private val sIp = byteArrayOf(127, 0, 0, 1)

    @Before fun up() {
        bridge = TcpBridge({ }, wire, 1)
        ss = ServerSocket(0, 100, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) { try { while (true) accepted.add(ss.accept()) } catch (_: Exception) {} }
    }
    @After fun down() {
        bridge.shutdown(); try { ss.close() } catch (_: Exception) {}
        synchronized(accepted) { accepted.forEach { try { it.close() } catch (_: Exception) {} } }
    }

    private fun u16(b: ByteArray, o: Int) = ((b[o].toInt() and 0xFF) shl 8) or (b[o + 1].toInt() and 0xFF)
    private fun u32(b: ByteArray, o: Int) = (u16(b, o).toLong() shl 16) or u16(b, o + 2).toLong()
    private fun pkt(cPort: Int, dPort: Int, seq: Long, ack: Long, flags: Int): ByteArray {
        val p = ByteArray(40)
        p[0] = 0x45; p[2] = 0; p[3] = 40; p[8] = 64; p[9] = 6
        System.arraycopy(cIp, 0, p, 12, 4); System.arraycopy(sIp, 0, p, 16, 4)
        p[20] = (cPort shr 8).toByte(); p[21] = cPort.toByte(); p[22] = (dPort shr 8).toByte(); p[23] = dPort.toByte()
        for (i in 0..3) { p[24 + i] = (seq shr (24 - 8 * i)).toByte(); p[28 + i] = (ack shr (24 - 8 * i)).toByte() }
        p[32] = 0x50; p[33] = flags.toByte(); p[34] = 0xFF.toByte(); p[35] = 0xFF.toByte()
        return p
    }
    private fun feed(raw: ByteArray) {
        val buf = raw.copyOf(32767); val ipi = PacketGuard.parse(buf, raw.size) ?: return
        if (ipi.proto != 6) return
        bridge.handle(buf.copyOf(ipi.total), ipi.total, ipi.ihl)
    }
    private fun synAckFor(cPort: Int, ms: Long = 3000): ByteArray? {
        val end = System.currentTimeMillis() + ms
        while (true) { val left = end - System.currentTimeMillis(); if (left <= 0) return null
            val p = wire.q.poll(left, TimeUnit.MILLISECONDS) ?: return null
            if (u16(p, 22) == cPort && (p[33].toInt() and 0x12) == 0x12) return p }
    }
    private fun settle(expected: Int, what: String) {
        val end = System.currentTimeMillis() + 3000
        while (bridge.activeFlows != expected && System.currentTimeMillis() < end) Thread.sleep(10)
        assertEquals(what, expected, bridge.activeFlows)
    }

    @Test fun synReuseSynRetransmitAndRstMatchAPortToIsnModel() {

        for (seed in 1L..6L) {
            val rnd = java.util.Random(seed); val model = HashMap<Int, Long>(); val sa = HashMap<Int, Long>()
            bridge.shutdown(); bridge = TcpBridge({ }, wire, 1); wire.q.clear(); settle(0, "seed $seed start")
            val ports = IntArray(5) { 44000 + 10 * seed.toInt() + it }
            val log = StringBuilder()
            for (step in 0 until 60) {
                val cp = ports[rnd.nextInt(ports.size)]
                val isn = model[cp]
                val op = rnd.nextInt(5)
                log.append("[$step $cp op$op]")
                wire.q.clear()
                when {
                    isn == null -> {
                        val n = (rnd.nextInt() .toLong() and 0xFFFFFFFFL)
                        feed(pkt(cp, ss.localPort, n, 0, 0x02))
                        val r = synAckFor(cp) ; assertNotNull("SYN on a free port must be answered $log", r)
                        assertEquals("ack = ISN+1 $log", (n + 1) and 0xFFFFFFFFL, u32(r!!, 28))
                        val rcv = (u32(r, 24) + 1) and 0xFFFFFFFFL
                        feed(pkt(cp, ss.localPort, (n + 1) and 0xFFFFFFFFL, rcv, 0x10))
                        model[cp] = n; sa[cp] = u32(r, 24)
                    }
                    op == 0 -> { // SYN retransmit, same ISN
                        feed(pkt(cp, ss.localPort, isn, 0, 0x02))
                        val r = synAckFor(cp); assertNotNull("retransmitted SYN must re-send the SYN-ACK $log", r)
                        assertEquals("ack $log", (isn + 1) and 0xFFFFFFFFL, u32(r!!, 28))
                        assertEquals("same server ISN $log", sa[cp]!!, u32(r, 24))
                    }
                    op == 1 -> { // reuse with a new ISN
                        var n = (rnd.nextInt().toLong() and 0xFFFFFFFFL); if (n == isn) n = (n + 7) and 0xFFFFFFFFL
                        feed(pkt(cp, ss.localPort, n, 0, 0x02))
                        val r = synAckFor(cp); assertNotNull("reused port SYN must be answered $log", r)
                        assertEquals("SYN-ACK acks the NEW ISN $log", (n + 1) and 0xFFFFFFFFL, u32(r!!, 28))
                        val rcv = (u32(r, 24) + 1) and 0xFFFFFFFFL
                        feed(pkt(cp, ss.localPort, (n + 1) and 0xFFFFFFFFL, rcv, 0x10))
                        model[cp] = n; sa[cp] = u32(r, 24)
                    }
                    op == 2 -> { // RST inside the window kills the flow
                        feed(pkt(cp, ss.localPort, (isn + 1) and 0xFFFFFFFFL, 0, 0x04))
                        model.remove(cp); sa.remove(cp)
                    }
                    else -> { // RST far outside the window (stale connection): ignored
                        feed(pkt(cp, ss.localPort, (isn + 1 + 1_000_000L) and 0xFFFFFFFFL, 0, 0x04))
                    }
                }
                settle(model.size, "seed $seed live flows == model after step $log")
            }
            Thread.sleep(com.ytfocus.app.Slow.ms(300))
            assertEquals("seed $seed: a late worker unlinked a live flow", model.size, bridge.activeFlows)
        }
    }
}
