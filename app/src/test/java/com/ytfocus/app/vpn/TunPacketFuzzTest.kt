package com.ytfocus.app.vpn

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.util.Random
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/* Seeded fuzz of TcpBridge at the tun packet layer, through PacketGuard.parse like the tun loop: cut packets, a false header length, odd options, wrong checksums,
   sequence wrap at 2^32, RST/SYN overlap, a false zero window, IPv4 fragments, IPv6 extension headers. SYNTHETIC packets, loopback only.
   Fixed seed (-Dytf.fuzz.seed), cases from FuzzSize. NOT COMPILED, NOT RUN. Each fault class has its own test, so a red names the fault. */
class TunPacketFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()
    private val M = 0xFFFFFFFFL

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
    private fun pkt(cPort: Int, dPort: Int, seq: Long, ack: Long, flags: Int, data: ByteArray = ByteArray(0), wnd: Int = 0xFFFF,
                    ipOpt: ByteArray = ByteArray(0), tcpOpt: ByteArray = ByteArray(0), frag: Int = 0x4000, dataOffWords: Int = -1, csum: Int = 0): ByteArray {
        val ihl = 20 + ipOpt.size; val th = 20 + tcpOpt.size; val total = ihl + th + data.size; val p = ByteArray(total)
        p[0] = (0x40 or (ihl / 4)).toByte(); p[2] = (total shr 8).toByte(); p[3] = total.toByte(); p[6] = (frag shr 8).toByte(); p[7] = frag.toByte(); p[8] = 64; p[9] = 6
        p[10] = (csum shr 8).toByte(); p[11] = csum.toByte()
        System.arraycopy(cIp, 0, p, 12, 4); System.arraycopy(sIp, 0, p, 16, 4); System.arraycopy(ipOpt, 0, p, 20, ipOpt.size)
        val t = ihl
        p[t] = (cPort shr 8).toByte(); p[t + 1] = cPort.toByte(); p[t + 2] = (dPort shr 8).toByte(); p[t + 3] = dPort.toByte()
        for (i in 0..3) { p[t + 4 + i] = (seq shr (24 - 8 * i)).toByte(); p[t + 8 + i] = (ack shr (24 - 8 * i)).toByte() }
        p[t + 12] = ((if (dataOffWords >= 0) dataOffWords else th / 4) shl 4).toByte(); p[t + 13] = flags.toByte(); p[t + 14] = (wnd shr 8).toByte(); p[t + 15] = wnd.toByte()
        p[t + 16] = (csum shr 8).toByte(); p[t + 17] = csum.toByte()
        System.arraycopy(tcpOpt, 0, p, t + 20, tcpOpt.size); System.arraycopy(data, 0, p, t + th, data.size); return p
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
    private fun isSynAck(p: ByteArray) = (p[33].toInt() and 0x12) == 0x12
    private fun origin(onConn: (java.net.Socket) -> Unit = { s -> try { while (s.getInputStream().read() >= 0) {} } catch (_: Exception) {} }): Int {
        val ss = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).also { servers.add(it) }
        thread(isDaemon = true) { try { while (true) { val c = ss.accept(); thread(isDaemon = true) { try { onConn(c) } catch (_: Exception) {} } } } catch (_: Exception) {} }
        return ss.localPort
    }
    /** SYN, SYN-ACK, ACK. Returns the next sequence number the server expects from the client... and the server's next seq (what we must ack). */
    private fun handshake(cp: Int, port: Int, isn: Long, wnd: Int = 0xFFFF): Long {
        feed(pkt(cp, port, isn, 0, 0x02, wnd = wnd))
        val sa = nextTo(cp) { isSynAck(it) }!!
        val rcv = (u32(sa, 24) + 1) and M
        feed(pkt(cp, port, (isn + 1) and M, rcv, 0x10, wnd = wnd)); return rcv
    }

    /* 1: every prefix of a SYN, a data segment and a FIN is dropped or handled, never an exception; the flow table stays small */
    @Test fun packetsCutAtAnyByteAreDropped() {
        val port = origin(); val cp = 43001
        val rcv = handshake(cp, port, 5000)
        val seeds = listOf(pkt(43002, port, 9, 0, 0x02, tcpOpt = byteArrayOf(2, 4, 5, 0xB4.toByte())), pkt(cp, port, 5001, rcv, 0x18, "hello".toByteArray()), pkt(cp, port, 5006, rcv, 0x11))
        for (s in seeds) for (n in 0..s.size) {
            try { feed(s.copyOf(n)) } catch (e: Throwable) { fail("cut at $n of ${s.size} threw $e") }
        }
        /* a cut that PacketGuard lets through (total field kept, n >= total is required) cannot exist: n < total is always dropped */
        for (s in seeds) for (n in 0 until s.size) assertNull("cut packet ($n of ${s.size}) must not parse", PacketGuard.parse(s.copyOf(32767), n))
        assertTrue(bridge.activeFlows <= 2)
    }

    /* 2: a data offset that does not fit (0..4 words, or past the segment) is dropped before any state changes; a fitting one is accepted */
    @Test fun aFalseTcpHeaderLengthChangesNothing() {
        val port = origin(); val r = Random(seed)
        repeat(cases) { c ->
            val words = r.nextInt(16); val cp = 44000 + (c % 2000); val payload = ByteArray(r.nextInt(24)).also { r.nextBytes(it) }
            val p = pkt(cp, port, 100, 0, 0x02, payload, dataOffWords = words)
            val segLen = 20 + payload.size; val fits = words * 4 in 20..segLen
            val before = bridge.activeFlows
            try { feed(p) } catch (e: Throwable) { fail("case $c words=$words threw $e") }
            if (!fits) assertEquals("case $c words=$words must change nothing", before, bridge.activeFlows)
        }
        assertTrue(bridge.activeFlows <= 512)
    }

    /* 3: random TCP options on a SYN: no exception; every data segment of the flow stays within the MSS the client named (never above 1460, never below its 128 floor) */
    @Test fun oddSynOptionsNeverBreakTheSegmentSize() {
        val r = Random(seed + 1)
        var sawData = 0   /* test-reliability3: count the cases that really produced a data segment */
        repeat(20) { c ->
            val wire2 = Wire(); val b = TcpBridge({ }, wire2, 1)
            try {
                val srv = origin { s -> val o = s.getOutputStream(); Thread.sleep(150); o.write(ByteArray(4000) { 7 }); o.flush(); Thread.sleep(1500) }
                val optLen = 4 * (1 + r.nextInt(10)); val opt = ByteArray(optLen).also { r.nextBytes(it) }
                val mss = if (r.nextBoolean()) 1 + r.nextInt(2000) else -1
                if (mss > 0) { opt[0] = 2; opt[1] = 4; opt[2] = (mss shr 8).toByte(); opt[3] = mss.toByte() }
                val cp = 45000 + c
                fun f2(raw: ByteArray) { val buf = raw.copyOf(32767); val ipi = PacketGuard.parse(buf, raw.size) ?: return; b.handle(buf.copyOf(ipi.total), ipi.total, ipi.ihl) }
                try { f2(pkt(cp, srv, 700, 0, 0x02, tcpOpt = opt)) } catch (e: Throwable) { fail("case $c opts=" + opt.joinToString("") { "%02x".format(it) } + " threw $e") }
                val sa = wire2.q.poll(2, TimeUnit.SECONDS)
                if (sa != null && isSynAck(sa)) {
                    val rcv = (u32(sa, 24) + 1) and M
                    f2(pkt(cp, srv, 701, rcv, 0x10)); f2(pkt(cp, srv, 701, rcv, 0x18, "x".toByteArray()))
                    /* wait for the origin's segment instead of measuring a fixed 900 ms window: on a loaded box the
                       segment can arrive later, and "no data" must mean the bridge forwarded nothing, not that the
                       machine was slow. The bound scales with the machine (Slow), and the drain ends 200 ms after the
                       last segment rather than at a fixed deadline. */
                    var max = 0; var quiet = 0
                    val end = System.currentTimeMillis() + com.ytfocus.app.Slow.ms(900)
                    while (System.currentTimeMillis() < end && quiet < 200) {
                        val p = wire2.q.poll(50, TimeUnit.MILLISECONDS)
                        if (p == null) quiet += 50 else { quiet = 0; max = maxOf(max, p.size - 40) }
                    }
                    if (max > 0) sawData++
                    assertTrue("case $c payload $max above 1460", max <= 1460)
                    if (mss in 1..1460 && max > 0) assertTrue("case $c mss=$mss but a segment carried $max", max <= maxOf(mss, 128))
                }
            } finally { b.shutdown() }
        }
        assertTrue("no case produced a data segment within the machine-scaled 900 ms window: the size checks ran on nothing (a broken origin, or a machine slower than the bound allows)", sawData >= 1)
    }

    /* 4: checksums are NOT verified (the tun may hand over packets with offloaded checksums): a wrong one is accepted exactly like a right one. Pins the current behaviour. */
    @Test fun aWrongChecksumIsAcceptedLikeAnyOther() {
        val port = origin(); val cp = 46001
        feed(pkt(cp, port, 800, 0, 0x02, csum = 0xDEAD))
        assertNotNull("SYN-ACK for a SYN with a bad checksum", nextTo(cp) { isSynAck(it) })
    }

    /* 5: sequence numbers wrap at 2^32: data across the wrap arrives in order, and the ACKs wrap with it */
    @Test fun sequenceWrapAt2Pow32() {
        val got = java.io.ByteArrayOutputStream(); val eof = java.util.concurrent.CountDownLatch(1)
        val port = origin { s -> val i = s.getInputStream(); val b = ByteArray(4096); while (true) { val n = i.read(b); if (n < 0) break; synchronized(got) { got.write(b, 0, n) } }; eof.countDown() }
        val cp = 47001; val isn = 0xFFFFFFF0L
        val rcv = handshake(cp, port, isn)
        var seq = (isn + 1) and M; val sent = java.io.ByteArrayOutputStream()
        repeat(5) { k -> val d = ByteArray(10) { (k * 10 + it).toByte() }; feed(pkt(cp, port, seq, rcv, 0x18, d)); sent.write(d); seq = (seq + 10) and M }
        assertTrue("seq crossed 2^32", seq < 0x100L)
        val a = nextTo(cp) { (it[33].toInt() and 0x10) != 0 && u32(it, 28) == seq }
        assertNotNull("an ACK with the wrapped number $seq", a)
        feed(pkt(cp, port, seq, rcv, 0x11))
        assertTrue(eof.await(5, TimeUnit.SECONDS))
        assertArrayEquals("bytes in order across the wrap", sent.toByteArray(), synchronized(got) { got.toByteArray() })
        val rst = pkt(cp, port, 0xFFFFFF00L, rcv, 0x04)   /* far from the window (more than 65535 behind): ignored */
        feed(rst)
    }

    /* 6: RST and SYN overlap: an RST outside the window does not kill the flow, one inside does; a repeated SYN answers the same SYN-ACK; a SYN with a new ISN replaces the flow */
    @Test fun rstAndSynOverlap() {
        val port = origin(); val cp = 48001
        feed(pkt(cp, port, 1000, 0, 0x02)); val sa1 = nextTo(cp) { isSynAck(it) }!!
        feed(pkt(cp, port, 1000, 0, 0x02)); val sa2 = nextTo(cp) { isSynAck(it) }!!
        assertEquals("a repeated SYN gets the same ISN", u32(sa1, 24), u32(sa2, 24)); assertEquals(1, bridge.activeFlows)
        val rcv = (u32(sa1, 24) + 1) and M
        feed(pkt(cp, port, 1001, rcv, 0x10))
        feed(pkt(cp, port, 1001 + 100_000, 0, 0x04)); assertEquals("an RST far outside the window is ignored", 1, bridge.activeFlows)
        feed(pkt(cp, port, 1001, 0, 0x06)); assertEquals("RST+SYN is an RST, not a connection", 0, bridge.activeFlows.also { Thread.sleep(0) })
        feed(pkt(cp, port, 2000, 0, 0x02)); feed(pkt(cp, port, 9000, 0, 0x02))
        val sa3 = nextTo(cp, 3000) { isSynAck(it) && u32(it, 28) == 9001L }
        assertNotNull("a SYN with a new ISN on the same ports is a new connection", sa3); assertEquals(1, bridge.activeFlows)
        feed(pkt(cp, port, 9001, 0, 0x03)); assertEquals("SYN+FIN does not touch the flow", 1, bridge.activeFlows)
    }

    /* 7: a client that advertises window 0 gets no data until it reopens it, then gets all of it */
    @Test fun aZeroWindowHoldsTheDataUntilItReopens() {
        val port = origin { s -> Thread.sleep(300); s.getOutputStream().apply { write(ByteArray(3000) { 5 }); flush() }; Thread.sleep(5000) }
        val cp = 49001
        val rcv = handshake(cp, port, 300, wnd = 0)
        feed(pkt(cp, port, 301, rcv, 0x18, "hello".toByteArray(), wnd = 0))   /* the origin is connected on the first bytes */
        assertNull("no data while the window is 0", nextTo(cp, 1200) { it.size > 40 })
        feed(pkt(cp, port, 306, rcv, 0x10, wnd = 0xFFFF))
        var got = 0; val end = System.currentTimeMillis() + 4000
        while (got < 3000 && System.currentTimeMillis() < end) { val p = nextTo(cp, 500) { it.size > 40 } ?: continue; got += p.size - 40 }
        assertEquals("all bytes after the window reopened", 3000, got)
    }

    /* 8: IPv4 fragments (MF set or an offset) are dropped before TcpBridge; DF is fine */
    @Test fun ipv4FragmentsAreDropped() {
        val port = origin(); var cp = 50000
        for (frag in listOf(0x2000, 0x0001, 0x2001, 0x1FFF, 0x3FFF)) { cp++
            feed(pkt(cp, port, 100, 0, 0x02, frag = frag)); assertNull("fragment field 0x%04x".format(frag), nextTo(cp, 150) { true }) }
        cp++; feed(pkt(cp, port, 100, 0, 0x02, frag = 0x4000)); assertNotNull("DF only is a whole packet", nextTo(cp) { isSynAck(it) })
        cp++; feed(pkt(cp, port, 100, 0, 0x02, ipOpt = ByteArray(8))); assertNotNull("IP options are skipped by the header length", nextTo(cp) { isSynAck(it) })
    }

    /* 9: IPv6: extension headers are not walked, so only a bare TCP/UDP packet gets an ICMPv6 error; nothing else is answered and nothing throws */
    @Test fun ipv6ExtensionHeadersAreNotAnswered() {
        fun v6(next: Int, payload: Int = 8, n: Int = 40 + payload): ByteArray { val p = ByteArray(maxOf(n, 40)); p[0] = 0x60; p[4] = (payload shr 8).toByte(); p[5] = payload.toByte(); p[6] = next.toByte()
            p[8] = 0x20; p[23] = 1; p[24] = 0x20; p[39] = 2; return p }
        for (next in listOf(0, 43, 44, 50, 51, 58, 60, 135, 139)) assertFalse("next header $next", PacketGuard.icmp6Allowed(v6(next), 48))
        assertTrue(PacketGuard.icmp6Allowed(v6(6), 48)); assertTrue(PacketGuard.icmp6Allowed(v6(17), 48))
        assertNull("payload length past what was read", PacketGuard.parse6(v6(6, payload = 100, n = 48), 48))
        assertNull(PacketGuard.parse6(v6(6).also { it[0] = 0x40 }, 48)); assertNull(PacketGuard.parse6(v6(6), 39))
        assertNull("an IPv6 packet is not an IPv4 one", PacketGuard.parse(v6(6), 48))
        val r = Random(seed + 2)
        repeat(cases) { c -> val b = ByteArray(r.nextInt(120)).also { r.nextBytes(it) }; if (b.size > 0 && r.nextBoolean()) b[0] = 0x60
            try { val n = r.nextInt(b.size + 1); PacketGuard.parse6(b, n); PacketGuard.icmp6Allowed(b, n); PacketGuard.parse(b, n) } catch (e: Throwable) { fail("case $c threw $e") } }
    }

    /* 10: random bytes and mutated real packets: no exception, flow table bounded (the same property as TcpBridgePacketFuzzTest, with this file's builder: options, offsets, wrap) */
    @Test fun mutatedPacketsKeepTheBridgeStanding() {
        val r = Random(seed + 3); val port = origin()
        val seeds = listOf(pkt(51000, port, 0xFFFFFFFEL, 0, 0x02, tcpOpt = byteArrayOf(2, 4, 5, 0xB4.toByte(), 1, 3, 3, 7)), pkt(51000, port, 1, 1, 0x18, ByteArray(40) { 1 }, ipOpt = ByteArray(4)), pkt(51000, port, 41, 1, 0x11), pkt(51000, 853, 3, 0, 0x02))
        repeat(cases) { c ->
            val s = seeds[r.nextInt(seeds.size)].copyOf(); repeat(1 + r.nextInt(4)) { s[r.nextInt(s.size)] = r.nextInt(256).toByte() }
            val q = if (r.nextInt(5) == 0) s.copyOf(r.nextInt(s.size + 1)) else s
            try { feed(q) } catch (e: Throwable) { fail("case $c threw $e for " + q.joinToString("") { "%02x".format(it) }) }
            assertTrue("case $c flow table", bridge.activeFlows <= 512)
        }
    }
}
